package com.tom_roush.pdfbox.rendering;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;

import java.io.IOException;

import com.tom_roush.harmony.awt.geom.AffineTransform;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColorSpace;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.MeshShading;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShading;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShadingType1;
import com.tom_roush.pdfbox.util.GraphicsUtil;
import com.tom_roush.pdfbox.util.Matrix;

/** A shading in device pixels, restricted to the visible part of the page. */
final class ShadingRaster
{
    private ShadingRaster()
    {
    }

    static Shader create(PDShading shading, Matrix matrix, Canvas canvas, boolean pattern,
        float[] circles, int[] colors) throws IOException
    {
        PDColorSpace space = shading.getColorSpace();
        if (space == null || space instanceof PDPattern)
        {
            throw new IOException("Invalid shading color space");
        }
        android.graphics.Matrix device = canvas.getMatrix();
        RectF bounds = new RectF(canvas.getClipBounds());
        device.mapRect(bounds);
        if (!bounds.intersect(0, 0, canvas.getWidth(), canvas.getHeight()))
        {
            return null;
        }
        PDRectangle box = shading.getBBox();
        if (box != null)
        {
            RectF area = new RectF();
            box.transform(matrix).computeBounds(area, true);
            device.mapRect(area);
            if (!bounds.intersect(area))
            {
                return null;
            }
        }

        // Limit temporary memory even at high zoom. Leave a transparent border for CLAMP.
        double limit = Math.min(8L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 32);
        float scale = (float) Math.min(1, Math.sqrt(limit / (bounds.width() * bounds.height())));
        int width = (int) Math.ceil(bounds.width() * scale) + 2;
        int height = (int) Math.ceil(bounds.height() * scale) + 2;
        GraphicsUtil.checkBitmapDimensions(width, height);
        device.postTranslate(-bounds.left, -bounds.top);
        device.postScale(scale, scale);
        device.postTranslate(1, 1);
        android.graphics.Matrix local = new android.graphics.Matrix();
        if (!device.invert(local))
        {
            return null;
        }
        Matrix toPixels = Matrix.concatenate(new Matrix(new AffineTransform(device)), matrix);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        COSArray background = pattern ? shading.getBackground() : null;
        int base = background == null ? Color.TRANSPARENT : color(space, background.toFloatArray());
        if (shading instanceof PDShadingType1 || circles != null)
        {
            sample(bitmap, shading, toPixels, space, base, circles, colors);
        }
        else
        {
            bitmap.eraseColor(base);
            MeshShading.render(shading, toPixels, bitmap);
        }

        // The pattern may be used to stroke a path or fill text outside its bounding box.
        if (box != null && pattern)
        {
            Path outside = box.transform(toPixels);
            outside.toggleInverseFillType();
            Paint clear = new Paint();
            clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            new Canvas(bitmap).drawPath(outside, clear);
        }
        if (box != null)
        {
            int[] empty = new int[Math.max(width, height)];
            bitmap.setPixels(empty, 0, width, 0, 0, width, 1);
            bitmap.setPixels(empty, 0, width, 0, height - 1, width, 1);
            bitmap.setPixels(empty, 0, 1, 0, 0, 1, height);
            bitmap.setPixels(empty, 0, 1, width - 1, 0, 1, height);
        }
        BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setLocalMatrix(local);
        return shader;
    }

    private static int color(PDColorSpace space, float[] components) throws IOException
    {
        if (components.length < space.getNumberOfComponents())
        {
            throw new IOException("Missing shading color components");
        }
        float[] rgb = space.toRGB(components);
        return Color.rgb(Math.round(rgb[0] * 255), Math.round(rgb[1] * 255), Math.round(rgb[2] * 255));
    }

    private static void sample(Bitmap bitmap, PDShading shading, Matrix toPixels, PDColorSpace space,
        int background, float[] circles, int[] colors) throws IOException
    {
        float[] domain = { 0, 1, 0, 1 };
        if (shading instanceof PDShadingType1)
        {
            PDShadingType1 function = (PDShadingType1) shading;
            toPixels = Matrix.concatenate(toPixels, function.getMatrix());
            if (function.getDomain() != null)
            {
                domain = function.getDomain().toFloatArray();
                if (domain.length != 4)
                {
                    throw new IOException("Invalid function shading domain");
                }
            }
        }

        android.graphics.Matrix inverse = new android.graphics.Matrix();
        if (!toPixels.createAffineTransform().toMatrix().invert(inverse))
        {
            return;
        }
        float[] m = new float[9];
        inverse.getValues(m);
        float[] point = new float[2];
        int[] row = new int[bitmap.getWidth()];
        for (int y = 0; y < bitmap.getHeight(); y++)
        {
            float tx = m[1] * (y + 0.5f) + m[2];
            float ty = m[4] * (y + 0.5f) + m[5];
            for (int x = 0; x < row.length; x++)
            {
                point[0] = m[0] * (x + 0.5f) + tx;
                point[1] = m[3] * (x + 0.5f) + ty;
                if (circles != null)
                {
                    int value = radialColor(point[0], point[1], circles, colors);
                    row[x] = value == Color.TRANSPARENT ? background : value;
                }
                else if (point[0] >= domain[0] && point[0] <= domain[1] &&
                    point[1] >= domain[2] && point[1] <= domain[3])
                {
                    row[x] = color(space, shading.evalFunction(point));
                }
                else
                {
                    row[x] = background;
                }
            }
            bitmap.setPixels(row, 0, row.length, 0, y, row.length, 1);
        }
    }

    // Before API 31 Android only supports concentric radial gradients.
    private static int radialColor(float x, float y, float[] c, int[] colors)
    {
        double dx = c[3] - c[0];
        double dy = c[4] - c[1];
        double dr = c[5] - c[2];
        x -= c[0];
        y -= c[1];
        // Solve |p - t * deltaCenter| = r0 + t * deltaRadius for the last visible circle.
        double a = dx * dx + dy * dy - dr * dr;
        double b = x * dx + y * dy + c[2] * dr;
        double d = x * x + y * y - c[2] * c[2];
        double discriminant = b * b - a * d;
        if (discriminant < 0 || a == 0 && b == 0)
        {
            return Color.TRANSPARENT;
        }
        double root = Math.sqrt(discriminant);
        double t = a == 0 ? d / (2 * b) : (b + Math.copySign(root, a)) / a;
        if (a != 0 && (c[2] + dr * t < 0 || t > 1 && colors[257] == Color.TRANSPARENT))
        {
            t = (b - Math.copySign(root, a)) / a;
        }
        if (c[2] + dr * t < 0)
        {
            return Color.TRANSPARENT;
        }
        return colors[t < 0 ? 0 : t > 1 ? 257 : 1 + (int) Math.round(t * 255)];
    }
}
