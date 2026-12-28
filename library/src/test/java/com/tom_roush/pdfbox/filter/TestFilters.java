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
package com.tom_roush.pdfbox.filter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.DeflaterOutputStream;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.io.IOUtils;
import com.tom_roush.pdfbox.pdmodel.PDDocument;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

/**
 * This will test all of the filters in the PDFBox system.
 */
public class TestFilters
{
    @Test
    public void flateReadsShortInputChunksAndReportsEndOfStream() throws IOException
    {
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        byte[] samples = { 50, 100, -1, 0, 0, 32 };
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(encoded))
        {
            deflater.write(samples);
        }
        ByteArrayInputStream input = new ByteArrayInputStream(encoded.toByteArray())
        {
            @Override
            public int read(byte[] bytes, int offset, int length)
            {
                return super.read(bytes, offset, Math.min(1, length));
            }
        };
        try (FlateFilterDecoderStream decoder = new FlateFilterDecoderStream(input))
        {
            for (byte sample : samples)
            {
                assertEquals(sample & 255, decoder.read());
            }
            assertEquals(-1, decoder.read(new byte[1]));
            assertEquals(-1, decoder.read());
            assertEquals(0, decoder.read(new byte[0]));
        }
    }

    /**
     * This will test all of the filters in the system. There will be COUNT
     * of deterministic tests and COUNT of non-deterministic tests, see also
     * the discussion in PDFBOX-1977.
     *
     * @throws IOException If there is an exception while encoding.
     */
    @Test
    public void testFilters() throws IOException
    {
        final int COUNT = 10;
        Random rd = new Random(123456);
        for (int iter = 0; iter < COUNT * 2; iter++)
        {
            long seed;
            if (iter < COUNT)
            {
                // deterministic seed
                seed = rd.nextLong();
            }
            else
            {
                // non-deterministic seed
                seed = new Random().nextLong();
            }
            boolean success = false;
            try
            {
                final Random random = new Random(seed);
                final int numBytes = 10000 + random.nextInt(20000);
                byte[] original = new byte[numBytes];

                int upto = 0;
                while(upto < numBytes)
                {
                    final int left = numBytes - upto;
                    if (random.nextBoolean() || left < 2)
                    {
                        // Fill w/ pseudo-random bytes:
                        final int end = upto + Math.min(left, 10+random.nextInt(100));
                        while(upto < end)
                        {
                            original[upto++] = (byte) random.nextInt();
                        }
                    }
                    else
                    {
                        // Fill w/ very predictable bytes:
                        final int end = upto + Math.min(left, 2+random.nextInt(10));
                        final byte value = (byte) random.nextInt(4);
                        while(upto < end)
                        {
                            original[upto++] = value;
                        }
                    }
                }

                for( Filter filter : FilterFactory.INSTANCE.getAllFilters() )
                {
                    // Skip filters that don't currently support roundtripping
                    if( filter instanceof DCTFilter ||
                        filter instanceof JBIG2Filter ||
                        filter instanceof CCITTFaxFilter ||
                        filter instanceof JPXFilter )
                    {
                        continue;
                    }

                    checkEncodeDecode(filter, original);
                }
                success = true;
            }
            finally
            {
                if (!success)
                {
                    System.err.println("NOTE: test failed with seed=" + seed);
                }
            }
        }
    }

    /**
     * This will test the use of identity filter to decode stream and string.
     * This test threw an IOException before the correction.
     *
     * @throws IOException
     */
    @Test
    public void testPDFBOX4517() throws IOException
    {
        File inputPdf = new File("target/pdfs/PDFBOX-4517-cryptfilter.pdf");
        assumeTrue(inputPdf.exists());
        Loader.loadPDF(inputPdf,
            "userpassword1234");
    }

    /**
     * This will test the LZW filter with the sequence that failed in PDFBOX-1977.
     * To check that the test itself is legit, revert LZWFilter.java to rev 1571801,
     * which should fail this test.
     *
     * @throws IOException
     */
    @Test
    public void testPDFBOX1977() throws IOException
    {
        Filter lzwFilter = FilterFactory.INSTANCE.getFilter(COSName.LZW_DECODE);
        byte[] byteArray = IOUtils.toByteArray(this.getClass().getResourceAsStream("/pdfbox/com/tom_roush/pdfbox/filter/PDFBOX-1977.bin"));
        checkEncodeDecode(lzwFilter, byteArray);
    }

    @Test
    public void testRunLengthBoundaries() throws IOException
    {
        Filter filter = FilterFactory.INSTANCE.getFilter(COSName.RUN_LENGTH_DECODE);
        for (int length : new int[] { 0, 1, 2, 127, 128, 129, 256 })
        {
            byte[] input = new byte[length];
            checkEncodeDecode(filter, input);
            for (int i = 0; i < length; i++)
            {
                input[i] = (byte) i;
            }
            checkEncodeDecode(filter, input);
        }
    }

    @Test
    public void testCCITTBufferLimit() throws IOException
    {
        String key = Filter.SYSPROP_CCITTFAX_MAXBYTES;
        String previous = System.getProperty(key);
        try
        {
            System.setProperty(key, "4096");
            COSDictionary parameters = new COSDictionary();
            COSDictionary decode = new COSDictionary();
            parameters.setItem(COSName.DECODE_PARMS, decode);
            parameters.setItem(COSName.FILTER, COSName.CCITTFAX_DECODE);
            decode.setInt(COSName.ROWS, 1);
            decode.setInt(COSName.COLUMNS, 1024);

            // A single scan line fits, but the decoder's two change lists exceed the limit.
            IOException error = assertThrows(IOException.class, () -> new CCITTFaxFilter().decode(
                new ByteArrayInputStream(new byte[0]), new ByteArrayOutputStream(), parameters, 0));
            assertTrue(error.getMessage().contains(key));
        }
        finally
        {
            if (previous == null)
            {
                System.clearProperty(key);
            }
            else
            {
                System.setProperty(key, previous);
            }
        }
    }

    private void checkEncodeDecode(Filter filter, byte[] original) throws IOException
    {
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        filter.encode(new ByteArrayInputStream(original), encoded, new COSDictionary());
        ByteArrayOutputStream decoded = new ByteArrayOutputStream();
        filter.decode(new ByteArrayInputStream(encoded.toByteArray()),
            decoded, new COSDictionary(), 0);

        assertTrue(
            "Data that is encoded and then decoded through "
                + filter.getClass() + " does not match the original data",
            Arrays.equals(original, decoded.toByteArray()));
    }
}
