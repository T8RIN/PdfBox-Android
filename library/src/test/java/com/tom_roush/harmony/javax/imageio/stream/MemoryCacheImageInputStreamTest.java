package com.tom_roush.harmony.javax.imageio.stream;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MemoryCacheImageInputStreamTest
{
    @Test
    public void shortReadAcrossBlocksStopsAtActualEnd() throws IOException
    {
        byte[] data = new byte[513];
        data[512] = 42;
        MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data));
        byte[] buffer = new byte[1024];
        int count = 0;
        int read;
        while ((read = input.read(buffer, count, buffer.length - count)) > 0)
        {
            count += read;
        }
        assertEquals(data.length, count);
        assertEquals(42, buffer[count - 1]);
        assertEquals(-1, input.read());
        assertEquals(-1, input.read(new byte[8]));
        input.seek(512);
        assertEquals(42, input.read());
        assertEquals(-1, input.read());
    }

    @Test(expected = EOFException.class)
    public void truncatedSampleIsNotPaddedWithZeroBits() throws IOException
    {
        MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(
            new ByteArrayInputStream(new byte[] { 1 }));
        input.readBits(9);
    }
}
