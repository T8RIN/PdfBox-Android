package com.tom_roush.pdfbox.rendering;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;

import java.io.IOException;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSBoolean;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColorSpace;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShading;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShadingType2;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShadingType3;
import com.tom_roush.pdfbox.util.Matrix;

/** Use Android gradients where possible and rasterize the other PDF shadings. */
final class ShadingShader
{
    private ShadingShader()
    {
    }

    static Shader create(PDShading shading, Matrix matrix, Canvas canvas, boolean pattern)
        throws IOException
    {
        if (shading == null)
        {
            throw new IOException("Missing shading dictionary");
        }
        if (!(shading instanceof PDShadingType2))
        {
            return ShadingRaster.create(shading, matrix, canvas, pattern, null, null);
        }
        PDShadingType2 gradient = (PDShadingType2) shading;
        boolean radial = gradient instanceof PDShadingType3;
        COSArray coords = gradient.getCoords();
        if (coords == null || coords.size() != (radial ? 6 : 4))
        {
            throw new IOException("Invalid shading coordinates");
        }
        float[] c = coords.toFloatArray();
        COSArray domain = gradient.getDomain();
        float[] range = domain == null ? new float[] { 0, 1 } : domain.toFloatArray();
        PDColorSpace space = gradient.getColorSpace();
        if (range.length != 2 || space == null || space instanceof PDPattern)
        {
            throw new IOException("Invalid shading domain or color space");
        }
        COSArray extend = gradient.getExtend();
        boolean extendStart = extend != null && extend.size() >= 2 && COSBoolean.TRUE.equals(extend.getObject(0));
        boolean extendEnd = extend != null && extend.size() >= 2 && COSBoolean.TRUE.equals(extend.getObject(1));

        // Sample the PDF function, including non-linear and stitched functions.
        // A duplicate stop at either edge keeps unextended areas transparent.
        int[] colors = new int[258];
        float[] positions = new float[colors.length];
        for (int i = 0; i < 256; i++)
        {
            float t = i / 255f;
            float[] components = gradient.evalFunction(range[0] + t * (range[1] - range[0]));
            if (components.length < space.getNumberOfComponents())
            {
                throw new IOException("Missing shading color components");
            }
            float[] rgb = space.toRGB(components);
            colors[i + 1] = Color.rgb(Math.round(rgb[0] * 255), Math.round(rgb[1] * 255),
                Math.round(rgb[2] * 255));
            positions[i + 1] = t;
        }
        colors[0] = extendStart ? colors[1] : Color.TRANSPARENT;
        colors[257] = extendEnd ? colors[256] : Color.TRANSPARENT;
        positions[257] = 1;

        Shader shader;
        if (!radial)
        {
            shader = new LinearGradient(c[0], c[1], c[2], c[3], colors, positions, Shader.TileMode.CLAMP);
        }
        else
        {
            if (c[2] < 0 || c[5] < 0 || c[2] == 0 && c[5] == 0)
            {
                throw new IOException("Invalid radial shading radii");
            }
            if (c[2] > c[5])
            {
                for (int i = 0; i < 3; i++)
                {
                    float temp = c[i];
                    c[i] = c[i + 3];
                    c[i + 3] = temp;
                }
                for (int i = 0; i < colors.length / 2; i++)
                {
                    int temp = colors[i];
                    colors[i] = colors[colors.length - 1 - i];
                    colors[colors.length - 1 - i] = temp;
                }
            }
            if (c[0] == c[3] && c[1] == c[4])
            {
                float start = c[2] / c[5];
                for (int i = 1; i < positions.length; i++)
                {
                    positions[i] = start + positions[i] * (1 - start);
                }
                if (start > 0)
                {
                    positions[0] = start;
                }
                shader = new RadialGradient(c[3], c[4], c[5], colors, positions, Shader.TileMode.CLAMP);
            }
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            {
                long[] packed = new long[colors.length];
                for (int i = 0; i < colors.length; i++)
                {
                    packed[i] = Color.pack(colors[i]);
                }
                shader = new RadialGradient(c[0], c[1], c[2], c[3], c[4], c[5],
                    packed, positions, Shader.TileMode.CLAMP);
            }
            else
            {
                return ShadingRaster.create(shading, matrix, canvas, pattern, c, colors);
            }
        }
        shader.setLocalMatrix(matrix.createAffineTransform().toMatrix());
        return shader;
    }
}
