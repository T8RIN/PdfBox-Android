/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/* $Id$ */

package com.tom_roush.pdfbox.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermissions;

import com.tom_roush.pdfbox.android.PDFBoxLog;

import org.junit.Test;

/**
 * This is a unit test for {@link IOUtils}.
 */
public class TestIOUtils
{

    /**
     * Tests {@link IOUtils#populateBuffer(java.io.InputStream, byte[]).
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testPopulateBuffer() throws IOException
    {
        byte[] data = "Hello World!".getBytes();
        byte[] buffer = new byte[data.length];
        long count = IOUtils.populateBuffer(new ByteArrayInputStream(data), buffer);
        assertEquals(12, count);

        buffer = new byte[data.length - 2]; //Buffer too small
        InputStream in = new ByteArrayInputStream(data);
        count = IOUtils.populateBuffer(in, buffer);
        assertEquals(10, count);
        byte[] leftOver = IOUtils.toByteArray(in);
        assertEquals(2, leftOver.length);

        buffer = new byte[data.length + 2]; //Buffer too big
        in = new ByteArrayInputStream(data);
        count = IOUtils.populateBuffer(in, buffer);
        assertEquals(12, count);
        assertEquals(-1, in.read()); //EOD reached
    }

        /**
     * Tests {@link IOUtils#populateBuffer(java.io.InputStream, byte[])} with empty stream.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testPopulateBufferEmpty() throws IOException
    {
        byte[] buffer = new byte[10];
        InputStream in = new ByteArrayInputStream(new byte[0]);
        long count = IOUtils.populateBuffer(in, buffer);
        assertEquals(0, count);
    }

    /**
     * Tests {@link IOUtils#toByteArray(InputStream)}.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testToByteArray() throws IOException
    {
        byte[] data = "Test Data".getBytes();
        byte[] result = IOUtils.toByteArray(new ByteArrayInputStream(data));
        assertEquals(data.length, result.length);
        assertEquals(new String(data), new String(result));
    }

    /**
     * Tests {@link IOUtils#toByteArray(InputStream)} with empty stream.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testToByteArrayEmpty() throws IOException
    {
        byte[] result = IOUtils.toByteArray(new ByteArrayInputStream(new byte[0]));
        assertEquals(0, result.length);
    }

    /**
     * Tests {@link IOUtils#toByteArray(InputStream)} with large data.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testToByteArrayLarge() throws IOException
    {
        byte[] data = new byte[10000];
        for (int i = 0; i < data.length; i++)
        {
            data[i] = (byte)(i % 256);
        }
        byte[] result = IOUtils.toByteArray(new ByteArrayInputStream(data));
        assertEquals(data.length, result.length);
    }

    /**
     * Tests {@link IOUtils#copy(InputStream, OutputStream)}.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testCopy() throws IOException
    {
        byte[] data = "Copy Test Content".getBytes();
        InputStream input = new ByteArrayInputStream(data);
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        long copied = IOUtils.copy(input, output);

        assertEquals(data.length, copied);
        assertEquals(new String(data), output.toString());
    }

    /**
     * Tests {@link IOUtils#copy(InputStream, OutputStream)} with empty stream.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testCopyEmpty() throws IOException
    {
        InputStream input = new ByteArrayInputStream(new byte[0]);
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        long copied = IOUtils.copy(input, output);

        assertEquals(0, copied);
        assertEquals(0, output.size());
    }

    /**
     * Tests {@link IOUtils#copy(InputStream, OutputStream)} with large data.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testCopyLarge() throws IOException
    {
        byte[] data = new byte[50000];
        for (int i = 0; i < data.length; i++)
        {
            data[i] = (byte)(i % 256);
        }
        InputStream input = new ByteArrayInputStream(data);
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        long copied = IOUtils.copy(input, output);

        assertEquals(data.length, copied);
        assertEquals(data.length, output.size());
    }

    /**
     * Tests {@link IOUtils#closeQuietly(Closeable)} with null closeable.
     */
    @Test
    public void testCloseQuietlyNull()
    {
        // Should not throw exception
        IOUtils.closeQuietly(null);
    }

    /**
     * Tests {@link IOUtils#closeQuietly(Closeable)} with valid closeable.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testCloseQuietly() throws IOException
    {
        ByteArrayInputStream stream = new ByteArrayInputStream(new byte[10]);
        IOUtils.closeQuietly(stream);
    }

    /**
     * Tests {@link IOUtils#closeQuietly(Closeable)} suppresses exceptions.
     */
    @Test
    public void testCloseQuietlySuppressesException()
    {
        // Should not throw exception even if close() throws
        Closeable failingCloseable = () -> {
            throw new IOException("Test IOException");
        };
        IOUtils.closeQuietly(failingCloseable);
    }

    /**
     * Tests {@link IOUtils#closeAndLogException(Closeable, PDFBoxLog, String, IOException)}
     * with successful close and no initial exception.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testCloseAndLogExceptionSuccess() throws IOException
    {
        PDFBoxLog logger = PDFBoxLog.getLog(TestIOUtils.class);
        ByteArrayInputStream stream = new ByteArrayInputStream(new byte[10]);

        IOException result = IOUtils.closeAndLogException(stream, logger, "testResource", null);

        assertNull(result);
    }

    /**
     * Tests {@link IOUtils#closeAndLogException(Closeable, PDFBoxLog, String, IOException)}
     * with close exception and no initial exception.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testCloseAndLogExceptionCloseThrows() throws IOException
    {
        PDFBoxLog logger = PDFBoxLog.getLog(TestIOUtils.class);
        IOException closeException = new IOException("Close error");

        Closeable failingCloseable = () -> {
            throw closeException;
        };

        IOException result = IOUtils.closeAndLogException(failingCloseable, logger, "testResource", null);

        assertEquals(closeException, result);
    }

    /**
     * Tests {@link IOUtils#closeAndLogException(Closeable, PDFBoxLog, String, IOException)}
     * preserves initial exception even if close also throws.
     * @throws IOException if an I/O error occurs
     */
    @Test
    public void testCloseAndLogExceptionPreservesInitialException() throws IOException
    {
        PDFBoxLog logger = PDFBoxLog.getLog(TestIOUtils.class);
        IOException initialException = new IOException("Initial error");

        Closeable failingCloseable = () -> {
            throw new IOException("Close error");
        };

        IOException result = IOUtils.closeAndLogException(failingCloseable, logger, "testResource", initialException);

        assertEquals(initialException, result);
    }

    /**
     * Tests {@link IOUtils#createMemoryOnlyStreamCache()} returns non-null function.
     */
    @Test
    public void testCreateMemoryOnlyStreamCache()
    {
        RandomAccessStreamCache.StreamCacheCreateFunction function = IOUtils.createMemoryOnlyStreamCache();
        assertNotNull(function);
    }

    /**
     * Tests {@link IOUtils#createTempFileOnlyStreamCache()} returns non-null function.
     */
    @Test
    public void testCreateTempFileOnlyStreamCache()
    {
        RandomAccessStreamCache.StreamCacheCreateFunction function = IOUtils.createTempFileOnlyStreamCache();
        assertNotNull(function);
    }

    @Test
    public void testProtectedTempFile() throws IOException
    {
        File file = IOUtils.createProtectedTempFile(null, "pdfbox", ".tmp");
        try
        {
            assertTrue(file.isFile());
            assertTrue(file.canRead());
            assertTrue(file.canWrite());
            assertEquals(PosixFilePermissions.fromString("rw-------"),
                    Files.getPosixFilePermissions(file.toPath()));
        }
        finally
        {
            Files.delete(file.toPath());
        }
    }
}
