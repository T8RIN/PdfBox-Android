package com.tom_roush.pdfbox.rendering;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.IOException;
import java.util.List;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.common.function.PDFunction;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColorSpace;
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDTransparencyGroup;
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDSoftMask;
import com.tom_roush.pdfbox.util.GraphicsUtil;

/** An ExtGState mask in device pixels, reusable across glyphs and paths in the same clip. */
final class SoftMask
{
    private final PDSoftMask mask;
    private final List<?> clip;
    private final int clipSize;
    private final Matrix device;
    private final Rect bounds;
    private final Matrix toCanvas = new Matrix();
    private final Bitmap bitmap;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

    SoftMask(PDSoftMask mask, List<?> clip, Canvas canvas, PDTransparencyGroup group,
        PageDrawer drawer) throws IOException
    {
        this.mask = mask;
        this.clip = clip;
        clipSize = clip.size();
        bounds = canvas.getClipBounds();
        device = canvas.getMatrix();
        RectF area = new RectF(bounds);
        device.mapRect(area);
        if (!area.intersect(0, 0, canvas.getWidth(), canvas.getHeight()))
        {
            throw new IOException("Empty soft mask clip");
        }
        // Bound temporary storage at high zoom and keep the inverse for compositing.
        double limit = Math.min(8L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 32);
        float scale = (float) Math.min(1, Math.sqrt(limit / (area.width() * area.height())));
        int width = (int) Math.ceil(area.width() * scale);
        int height = (int) Math.ceil(area.height() * scale);
        GraphicsUtil.checkBitmapDimensions(width, height);
        Matrix toMask = new Matrix(device);
        toMask.postTranslate(-area.left, -area.top);
        toMask.postScale(scale, scale);
        if (!toMask.invert(toCanvas))
        {
            throw new IOException("Non-invertible soft mask matrix");
        }

        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        boolean luminosity = COSName.LUMINOSITY.equals(mask.getSubType());
        if (luminosity)
        {
            bitmap.eraseColor(backdrop(group, mask.getBackdropColor()));
        }
        Canvas target = new Canvas(bitmap);
        target.setMatrix(toMask);
        drawer.drawGroup(group, target, true);
        PDFunction transfer = mask.getTransferFunction();
        if (luminosity || transfer != null)
        {
            convertToAlpha(luminosity, transfer);
        }
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    boolean matches(PDSoftMask current, List<?> currentClip, Canvas canvas)
    {
        return mask == current && clip == currentClip && clipSize == clip.size()
            && bounds.equals(canvas.getClipBounds())
            && device.equals(canvas.getMatrix());
    }

    void apply(Canvas canvas)
    {
        canvas.drawBitmap(bitmap, toCanvas, paint);
    }

    private static int backdrop(PDTransparencyGroup group, COSArray backdrop) throws IOException
    {
        if (backdrop == null || group.getGroup() == null)
        {
            return Color.BLACK;
        }
        PDColorSpace space = group.getGroup().getColorSpace(group.getResources());
        if (space == null || backdrop.size() < space.getNumberOfComponents())
        {
            return Color.BLACK;
        }
        float[] rgb = space.toRGB(backdrop.toFloatArray());
        return Color.rgb(channel(rgb[0]), channel(rgb[1]), channel(rgb[2]));
    }

    private static int channel(float value)
    {
        return Math.min(255, Math.max(0, Math.round(value * 255)));
    }

    private void convertToAlpha(boolean luminosity, PDFunction transfer) throws IOException
    {
        int[] alpha = new int[256];
        for (int i = 0; i < alpha.length; i++)
        {
            alpha[i] = i;
            if (transfer != null)
            {
                float[] result = transfer.eval(new float[] { i / 255f });
                if (result.length != 1)
                {
                    throw new IOException("Expected a single soft mask transfer value");
                }
                alpha[i] = channel(result[0]);
            }
        }
        int width = bitmap.getWidth();
        int[] row = new int[width];
        for (int y = 0; y < bitmap.getHeight(); y++)
        {
            bitmap.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++)
            {
                int c = row[x];
                int value = luminosity ? (30 * Color.red(c) + 59 * Color.green(c)
                    + 11 * Color.blue(c) + 50) / 100 : Color.alpha(c);
                row[x] = alpha[value] << 24;
            }
            bitmap.setPixels(row, 0, width, 0, y, width, 1);
        }
    }
}
