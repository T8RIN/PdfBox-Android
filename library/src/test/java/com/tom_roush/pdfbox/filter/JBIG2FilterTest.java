package com.tom_roush.pdfbox.filter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;

public class JBIG2FilterTest
{
    @Test
    public void genericMmrRegionIsConvertedToPdfBlackAndWhiteSamples() throws IOException
    {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(data);
        writePage(output, 16, 2);

        ByteArrayOutputStream mmr = new ByteArrayOutputStream();
        try (CCITTFaxEncoderStream encoder = new CCITTFaxEncoderStream(mmr, 16, 2, 1))
        {
            encoder.write(new byte[] { -1, 0, 0, -1 });
        }
        segment(output, 2, 38, 18 + mmr.size());
        output.writeInt(16);
        output.writeInt(2);
        output.writeLong(0);
        output.writeByte(0);
        output.writeByte(1);
        mmr.writeTo(output);
        assertArrayEquals(new byte[] { 0, -1, -1, 0 }, decode(data));
    }

    @Test(expected = IOException.class)
    public void rejectsInvalidPageSizeBeforeAllocation() throws IOException
    {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        writePage(new DataOutputStream(data), Integer.MAX_VALUE, 2);
        decode(data);
    }

    @Test(expected = IOException.class)
    public void rejectsTruncatedSegment() throws IOException
    {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        segment(new DataOutputStream(data), 1, 48, 19);
        decode(data);
    }

    private static byte[] decode(ByteArrayOutputStream data) throws IOException
    {
        COSDictionary parameters = new COSDictionary();
        parameters.setItem(COSName.FILTER, COSName.JBIG2_DECODE);
        parameters.setInt(COSName.BITS_PER_COMPONENT, 1);
        ByteArrayOutputStream samples = new ByteArrayOutputStream();
        new JBIG2Filter().decode(new ByteArrayInputStream(data.toByteArray()), samples, parameters, 0);
        return samples.toByteArray();
    }

    private static void writePage(DataOutputStream data, int width, int height) throws IOException
    {
        segment(data, 1, 48, 19);
        data.writeInt(width);
        data.writeInt(height);
        data.writeLong(0);
        data.writeByte(0);
        data.writeShort(0);
    }

    private static void segment(DataOutputStream data, int number, int type, int size) throws IOException
    {
        data.writeInt(number);
        data.writeByte(type);
        data.writeByte(0);
        data.writeByte(1);
        data.writeInt(size);
    }
}
