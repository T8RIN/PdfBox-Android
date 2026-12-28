package com.tom_roush.pdfbox.pdmodel.graphics.color;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.io.IOUtils;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class CieColorSpaceTest
{
    @Test
    public void labD50NeutralAxis()
    {
        PDLab lab = new PDLab();
        lab.setWhitePoint(new PDTristimulus(new float[] { 0.9642f, 1, 0.8249f }));
        assertArrayEquals(new float[] { 1, 1, 1 }, lab.toRGB(new float[] { 100, 0, 0 }), 0.001f);
        assertArrayEquals(new float[] { 0.466f, 0.466f, 0.466f },
            lab.toRGB(new float[] { 50, 0, 0 }), 0.001f);
        assertArrayEquals(new float[] { 0, 0, 0 }, lab.toRGB(new float[] { 0, 0, 0 }), 0.001f);
    }

    @Test
    public void calibratedGrayIsNeutralAndUsesItsGamma()
    {
        PDCalGray gray = new PDCalGray();
        gray.setWhitePoint(new PDTristimulus(new float[] { 0.95047f, 1, 1.08883f }));
        float[] half = { 0.5f };
        assertArrayEquals(new float[] { 0.73536f, 0.73536f, 0.73536f }, gray.toRGB(half), 0.0001f);
        gray.setGamma(2);
        assertArrayEquals(new float[] { 0.53710f, 0.53710f, 0.53710f }, gray.toRGB(half), 0.0001f);
    }

    @Test
    public void matrixProfileUsesItsColorants() throws IOException
    {
        byte[] data;
        try (InputStream in = getClass().getResourceAsStream(
            "/pdfbox/com/tom_roush/pdfbox/pdmodel/sRGB.icc"))
        {
            data = IOUtils.toByteArray(in);
        }
        // Swap the red and blue colorants, keeping the original table-based transfer curves.
        ByteBuffer buffer = ByteBuffer.wrap(data);
        for (int i = 0; i < buffer.getInt(128); i++)
        {
            int offset = 132 + i * 12;
            String tag = new String(data, offset, 4, StandardCharsets.US_ASCII);
            if (tag.equals("rXYZ") || tag.equals("bXYZ"))
            {
                data[offset] = (byte) (tag.equals("rXYZ") ? 'b' : 'r');
            }
        }
        PDICCBased space = profile(data, 3);
        assertEquals(3, space.getNumberOfComponents());
        assertArrayEquals(new float[] { 0, 0, 0.5f }, space.toRGB(new float[] { 0.5f, 0, 0 }), 0.01f);
    }

    @Test
    public void grayParametricCurveAndInvalidOffset() throws IOException
    {
        ByteBuffer profile = ByteBuffer.allocate(160);
        profile.putInt(profile.capacity());
        profile.position(16);
        profile.put("GRAYXYZ ".getBytes(StandardCharsets.US_ASCII));
        profile.position(36);
        profile.put("acsp".getBytes(StandardCharsets.US_ASCII));
        profile.position(128);
        profile.putInt(1);
        profile.put("kTRC".getBytes(StandardCharsets.US_ASCII));
        profile.putInt(144).putInt(16);
        profile.put("para".getBytes(StandardCharsets.US_ASCII));
        profile.putInt(156, 1 << 16); // linear gray
        float[] input = { 0.5f };
        assertArrayEquals(new float[] { 0.73536f, 0.73536f, 0.73536f },
            profile(profile.array(), 1).toRGB(input), 0.0001f);
        profile.putInt(136, Integer.MAX_VALUE);
        assertArrayEquals(PDDeviceGray.INSTANCE.toRGB(input),
            profile(profile.array(), 1).toRGB(input), 0);
    }

    private static PDICCBased profile(byte[] data, int components) throws IOException
    {
        try (COSStream stream = new COSStream())
        {
            stream.setInt(COSName.N, components);
            try (OutputStream output = stream.createOutputStream())
            {
                output.write(data);
            }
            COSArray array = new COSArray();
            array.add(COSName.ICCBASED);
            array.add(stream);
            return PDICCBased.create(array, null);
        }
    }
}
