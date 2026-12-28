package com.tom_roush.pdfbox.pdmodel.graphics.color;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** ICC matrix/TRC profiles with XYZ D50 and v2 CMYK lookup tables with Lab D50. */
final class ICCProfile
{
    private final float[][] curves;
    private final float[] matrix;
    private final boolean srgb;
    private final CmykLut cmyk;

    static ICCProfile read(InputStream input, int components) throws IOException
    {
        DataInputStream data = new DataInputStream(input);
        int size = data.readInt();
        // Larger printer/LUT profiles are rendered through the PDF's alternate color space.
        if (size < 132 || size > 4 * 1024 * 1024)
        {
            throw new IOException("Unsupported ICC profile length");
        }
        byte[] bytes = new byte[size];
        data.readFully(bytes, 4, size - 4);
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        String space = components == 1 ? "GRAY" : components == 4 ? "CMYK" : "RGB ";
        if (!signature(buffer, 36).equals("acsp") || !signature(buffer, 16).equals(space) ||
            !signature(buffer, 20).equals(components == 4 ? "Lab " : "XYZ "))
        {
            throw new IOException("Unsupported ICC color space");
        }
        return new ICCProfile(buffer, components);
    }

    private ICCProfile(ByteBuffer data, int components) throws IOException
    {
        int count = data.getInt(128);
        if (count < 1 || count > (data.limit() - 132) / 12)
        {
            throw new IOException("Invalid ICC tag count");
        }
        if (components == 4)
        {
            if (data.get(8) != 2)
            {
                throw new IOException("Unsupported CMYK profile version");
            }
            cmyk = new CmykLut(tag(data, "A2B0"));
            matrix = null;
            curves = null;
            srgb = false;
            return;
        }
        cmyk = null;
        curves = new float[components][];
        if (components == 1)
        {
            curves[0] = curve(tag(data, "kTRC"));
            matrix = null;
            srgb = false;
        }
        else
        {
            matrix = new float[9];
            for (int i = 0; i < 3; i++)
            {
                char channel = "rgb".charAt(i);
                curves[i] = curve(tag(data, channel + "TRC"));
                ByteBuffer xyz = tag(data, channel + "XYZ");
                if (xyz.limit() < 20 || !signature(xyz, 0).equals("XYZ "))
                {
                    throw new IOException("Invalid ICC matrix column");
                }
                for (int j = 0; j < 3; j++)
                {
                    matrix[3 * i + j] = xyz.getInt(8 + j * 4) / 65536f;
                }
            }
            srgb = signature(data, 52).equals("sRGB");
        }
    }

    private static String signature(ByteBuffer data, int offset)
    {
        return new String(data.array(), data.arrayOffset() + offset, 4, StandardCharsets.US_ASCII);
    }

    private static ByteBuffer tag(ByteBuffer data, String tag) throws IOException
    {
        int count = data.getInt(128);
        for (int i = 0; i < count; i++)
        {
            int pos = 132 + 12 * i;
            if (signature(data, pos).equals(tag))
            {
                int offset = data.getInt(pos + 4);
                int size = data.getInt(pos + 8);
                if (offset < 132 + 12 * count || size < 12 || offset > data.limit() - size)
                {
                    throw new IOException("Invalid ICC tag " + tag);
                }
                return ByteBuffer.wrap(data.array(), offset, size).slice();
            }
        }
        throw new IOException("Missing ICC tag " + tag);
    }

    private static float[] curve(ByteBuffer tag) throws IOException
    {
        String type = signature(tag, 0);
        if (type.equals("curv"))
        {
            int count = tag.getInt(8);
            if (count < 0 || count > (tag.limit() - 12) / 2 || count > 65536)
            {
                throw new IOException("Invalid ICC tone curve length");
            }
            if (count == 0)
            {
                return new float[] { 0, 1 };
            }
            if (count == 1)
            {
                return parametricCurve(0, new float[] { (tag.getShort(12) & 65535) / 256f });
            }
            float[] curve = new float[count];
            for (int i = 0; i < count; i++)
            {
                curve[i] = (tag.getShort(12 + i * 2) & 65535) / 65535f;
            }
            return curve;
        }
        if (type.equals("para"))
        {
            int function = tag.getShort(8);
            int[] counts = { 1, 3, 4, 5, 7 };
            if (function < 0 || function >= counts.length || tag.limit() < 12 + counts[function] * 4)
            {
                throw new IOException("Invalid ICC parametric curve");
            }
            float[] params = new float[counts[function]];
            for (int i = 0; i < params.length; i++)
            {
                params[i] = tag.getInt(12 + i * 4) / 65536f;
            }
            return parametricCurve(function, params);
        }
        throw new IOException("Unsupported ICC curve " + type);
    }

    // Sample the parametric function once per profile, not once per pixel.
    private static float[] parametricCurve(int function, float[] p) throws IOException
    {
        float gamma = p[0];
        float a = function > 0 ? p[1] : 1;
        float b = function > 0 ? p[2] : 0;
        if (gamma <= 0 || a == 0)
        {
            throw new IOException("Invalid ICC curve coefficients");
        }
        float threshold = function >= 3 ? p[4] : -b / a;
        float offset = function == 4 ? p[5] : function == 2 ? p[3] : 0;
        float slope = function >= 3 ? p[3] : 0;
        float intercept = function == 4 ? p[6] : function == 2 ? p[3] : 0;
        float[] lut = new float[1025];
        for (int i = 0; i < lut.length; i++)
        {
            float x = (float) i / (lut.length - 1);
            lut[i] = x < threshold ? slope * x + intercept :
                (float) Math.pow(Math.max(0, a * x + b), gamma) + offset;
            if (!Float.isFinite(lut[i]))
            {
                throw new IOException("Invalid ICC tone curve");
            }
        }
        return lut;
    }

    static float linear(float[] curve, float input)
    {
        float index = Math.max(0, Math.min(1, input)) * (curve.length - 1);
        int start = Math.min((int) index, curve.length - 2);
        return curve[start] + (index - start) * (curve[start + 1] - curve[start]);
    }

    boolean isSRGB()
    {
        return srgb;
    }

    float[] toRGB(float[] values)
    {
        if (cmyk != null)
        {
            return cmyk.toRGB(values);
        }
        if (srgb)
        {
            return values;
        }
        float r = linear(curves[0], values[0]);
        if (matrix == null)
        {
            float gray = PDCIEDictionaryBasedColorSpace.srgb(r);
            return new float[] { gray, gray, gray };
        }
        float g = linear(curves[1], values[1]);
        float b = linear(curves[2], values[2]);
        return PDCIEDictionaryBasedColorSpace.d50ToRGB(
            matrix[0] * r + matrix[3] * g + matrix[6] * b,
            matrix[1] * r + matrix[4] * g + matrix[7] * b,
            matrix[2] * r + matrix[5] * g + matrix[8] * b);
    }
}
