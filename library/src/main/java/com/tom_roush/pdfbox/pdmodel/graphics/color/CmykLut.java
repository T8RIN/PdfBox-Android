package com.tom_roush.pdfbox.pdmodel.graphics.color;

import java.io.IOException;
import java.nio.ByteBuffer;

/** ICC v2 lut16Type, four input inks and a Lab profile connection space. */
final class CmykLut
{
    private final float[][] input;
    private final float[][] output;
    private final float[] table;
    private final int grid;
    private final int cyanStride;

    CmykLut(ByteBuffer tag) throws IOException
    {
        if (tag.limit() < 52 || tag.getInt(0) != 0x6d667432 || // mft2
            tag.get(8) != 4 || tag.get(9) != 3)
        {
            throw new IOException("Unsupported ICC CMYK lookup table");
        }
        grid = tag.get(10) & 255;
        int in = tag.getShort(48) & 65535;
        int out = tag.getShort(50) & 65535;
        long entries = 3L * grid * grid * grid * grid;
        if (grid < 2 || in < 2 || out < 2 || 52 + 2 * (entries + in * 4 + out * 3) > tag.limit())
        {
            throw new IOException("Invalid ICC CMYK table dimensions");
        }
        cyanStride = 3 * grid * grid * grid;
        tag.position(52);
        input = curves(tag, 4, in);
        table = new float[(int) entries];
        for (int i = 0; i < table.length; i++)
        {
            table[i] = (tag.getShort() & 65535) / 65535f;
        }
        output = curves(tag, 3, out);
    }

    private static float[][] curves(ByteBuffer tag, int channels, int count)
    {
        float[][] curves = new float[channels][count];
        for (float[] curve : curves)
        {
            for (int i = 0; i < count; i++)
            {
                curve[i] = (tag.getShort() & 65535) / 65535f;
            }
        }
        return curves;
    }

    float[] toRGB(float[] values)
    {
        float c = ICCProfile.linear(input[0], values[0]) * (grid - 1);
        float m = ICCProfile.linear(input[1], values[1]) * (grid - 1);
        float y = ICCProfile.linear(input[2], values[2]) * (grid - 1);
        float k = ICCProfile.linear(input[3], values[3]) * (grid - 1);
        int ci = Math.min((int) c, grid - 2);
        int mi = Math.min((int) m, grid - 2);
        int yi = Math.min((int) y, grid - 2);
        int ki = Math.min((int) k, grid - 2);
        int index = ci * cyanStride + ((mi * grid + yi) * grid + ki) * 3;
        c -= ci;
        m -= mi;
        y -= yi;
        k -= ki;

        // Interpolate a tetrahedron in each of the two neighbouring cyan slices.
        // Sort the three fractional coordinates and their strides together.
        int first = grid * grid * 3;
        int second = grid * 3;
        int third = 3;
        if (m < y)
        {
            float t = m; m = y; y = t;
            int s = first; first = second; second = s;
        }
        if (y < k)
        {
            float t = y; y = k; k = t;
            int s = second; second = third; third = s;
        }
        if (m < y)
        {
            float t = m; m = y; y = t;
            int s = first; first = second; second = s;
        }

        float[] lab = new float[3];
        for (int i = 0; i < 3; i++)
        {
            int a = index + i;
            int b = a + first;
            int d = b + second;
            int e = d + third;
            float lower = (1 - m) * table[a] + (m - y) * table[b] + (y - k) * table[d] + k * table[e];
            float upper = (1 - m) * table[a + cyanStride] + (m - y) * table[b + cyanStride] +
                (y - k) * table[d + cyanStride] + k * table[e + cyanStride];
            lab[i] = ICCProfile.linear(output[i], lower + c * (upper - lower));
        }

        // ICC v2 encodes L*=100 at 0xff00 and neutral a*, b* at 0x8000.
        float fy = (lab[0] * (100 * 65535f / 65280) + 16) / 116;
        float fx = fy + (lab[1] * (65535f / 256) - 128) / 500;
        float fz = fy - (lab[2] * (65535f / 256) - 128) / 200;
        return PDCIEDictionaryBasedColorSpace.d50ToRGB(
            0.9642f * PDLab.inverse(fx), PDLab.inverse(fy), 0.8249f * PDLab.inverse(fz));
    }
}
