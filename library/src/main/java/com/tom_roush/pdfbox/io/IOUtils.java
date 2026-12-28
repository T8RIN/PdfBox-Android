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

import android.system.ErrnoException;
import android.system.Os;
import android.system.StructStat;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import com.tom_roush.pdfbox.android.PDFBoxLog;
import com.tom_roush.pdfbox.io.RandomAccessStreamCache.StreamCacheCreateFunction;

/**
 * This class contains various I/O-related methods.
 */
public final class IOUtils
{
    /**
     * Log instance.
     */
    private static final PDFBoxLog LOG = PDFBoxLog.getLog(IOUtils.class);

    private static final StreamCacheCreateFunction streamCache = RandomAccessStreamCacheImpl::new;

    private IOUtils()
    {
        //Utility class. Don't instantiate.
    }

    static boolean isSameFile(File source, FileDescriptor descriptor, File target) throws IOException
    {
        if (!target.exists())
        {
            return false;
        }
        if (source.equals(target) || source.getCanonicalFile().equals(target.getCanonicalFile()))
        {
            return true;
        }
        // Paths alone do not catch hard links or a renamed open file.
        try
        {
            StructStat input = descriptor == null ? Os.stat(source.getPath()) : Os.fstat(descriptor);
            StructStat output = Os.stat(target.getPath());
            return input != null && output != null
                    && input.st_dev == output.st_dev && input.st_ino == output.st_ino;
        }
        catch (ErrnoException e)
        {
            throw new IOException("Cannot compare source and destination files", e);
        }
    }

    /**
     * Reads the input stream and returns its contents as a byte array.
     * @param in the input stream to read from.
     * @return the byte array
     * @throws IOException if an I/O error occurs
     */
    public static byte[] toByteArray(InputStream in) throws IOException
    {
        ByteArrayOutputStream baout = new ByteArrayOutputStream();
        copy(in, baout);
        return baout.toByteArray();
    }

    /**
     * Copies all the contents from the given input stream to the given output stream.
     * @param input the input stream
     * @param output the output stream
     * @return the number of bytes that have been copied
     * @throws IOException if an I/O error occurs
     */
    public static long copy(InputStream input, OutputStream output) throws IOException
    {
        byte[] buffer = new byte[4096];
        long count = 0;
        int n = 0;
        while (-1 != (n = input.read(buffer)))
        {
            output.write(buffer, 0, n);
            count += n;
        }
        return count;
    }

    /**
     * Populates the given buffer with data read from the input stream. If the data doesn't
     * fit the buffer, only the data that fits in the buffer is read. If the data is less than
     * fits in the buffer, the buffer is not completely filled.
     * @param in the input stream to read from
     * @param buffer the buffer to fill
     * @return the number of bytes written to the buffer
     * @throws IOException if an I/O error occurs
     */
    public static long populateBuffer(InputStream in, byte[] buffer) throws IOException
    {
        int remaining = buffer.length;
        while (remaining > 0)
        {
            int bufferWritePos = buffer.length - remaining;
            int bytesRead = in.read(buffer, bufferWritePos, remaining);
            if (bytesRead < 0)
            {
                break; //EOD
            }
            remaining -= bytesRead;
        }
        return (long) buffer.length - remaining;
    }

    /**
     * Null safe close of the given {@link Closeable} suppressing any exception.
     *
     * @param closeable to be closed
     */
    public static void closeQuietly(Closeable closeable)
    {
        try
        {
            if (closeable != null)
            {
                closeable.close();
            }
        }
        catch (IOException ioe)
        {
            LOG.debug("An exception occurred while trying to close - ignoring", ioe);
            // ignore
        }
    }

    /**
     * Try to close an IO resource and log and return if there was an exception.
     *
     * <p>An exception is only returned if the IOException passed in is null.
     *
     * @param closeable to be closed
     * @param logger the logger to be used so that logging appears under that log instance
     * @param resourceName the name to appear in the log output
     * @param initialException if set, this exception will be returned even where there is another
     * exception while closing the IO resource
     * @return the IOException is there was any but only if initialException is null
     */
    public static IOException closeAndLogException(Closeable closeable, PDFBoxLog logger, String resourceName, IOException initialException)
    {
        try
        {
            closeable.close();
        }
        catch (IOException ioe)
        {
            logger.warn("Error closing " + resourceName, ioe);
            if (initialException == null)
            {
                return ioe;
            }
        }
        return initialException;
    }

    /**
     * Copies a non-seekable stream to a random-access buffer backed by the requested cache.
     * Closing the returned reader closes the buffer and its cache. The caller owns the input.
     */
    public static RandomAccessRead createBuffer(InputStream input, StreamCacheCreateFunction factory)
            throws IOException
    {
        RandomAccessStreamCache cache = factory.create();
        try
        {
            RandomAccess buffer = cache.createBuffer();
            copy(input, new RandomAccessOutputStream(buffer));
            buffer.seek(0);
            // The parser and lazy page streams must keep independent read positions.
            return new RandomAccessReadView(buffer, 0, buffer.length(), true)
            {
                @Override
                public RandomAccessReadView createView(long startPosition, long streamLength)
                        throws IOException
                {
                    if (isClosed())
                    {
                        throw new IOException("Buffer already closed");
                    }
                    return new RandomAccessReadView(buffer, startPosition, streamLength);
                }

                @Override
                public void close() throws IOException
                {
                    if (!isClosed())
                    {
                        try
                        {
                            super.close();
                        }
                        finally
                        {
                            cache.close();
                        }
                    }
                }
            };
        }
        catch (IOException | RuntimeException | Error e)
        {
            closeQuietly(cache);
            throw e;
        }
    }

    /**
     * Provides a function to create an instance of a memory only StreamCache using unrestricted main memory.
     * RandomAccessReadWriteBuffer is used as current default implementation.
     *
     * @return a function to create an instance of a memory only StreamCache using unrestricted main memory
     */
    public static StreamCacheCreateFunction createMemoryOnlyStreamCache()
    {
        return streamCache;
    }

    /**
     * Provides a function to create an instance of a temp file only StreamCache using unrestricted size. ScratchFile is
     * used as current default implementation.
     *
     * @return a function to create an instance of a temp file only StreamCache using unrestricted size
     */
    public static StreamCacheCreateFunction createTempFileOnlyStreamCache()
    {
        return MemoryUsageSetting.setupTempFileOnly().streamCache;
    }

    /**
     * Creates a scratch file readable and writable only by its owner.
     * The caller is responsible for deleting it.
     */
    public static File createProtectedTempFile(File directory, String prefix, String suffix)
            throws IOException
    {
        File file = File.createTempFile(prefix, suffix, directory);
        if (!file.setReadable(false, false) || !file.setWritable(false, false)
                || !file.setReadable(true, true) || !file.setWritable(true, true))
        {
            if (!file.delete())
            {
                LOG.warn("Error deleting scratch file: " + file);
            }
            throw new IOException("Cannot restrict access to scratch file");
        }
        return file;
    }
}
