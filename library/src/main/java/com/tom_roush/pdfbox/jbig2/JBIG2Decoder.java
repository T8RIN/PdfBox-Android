package com.tom_roush.pdfbox.jbig2;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import com.tom_roush.harmony.javax.imageio.stream.ImageInputStreamImpl;
import com.tom_roush.pdfbox.io.RandomAccessReadBuffer;
import com.tom_roush.pdfbox.jbig2.err.JBIG2Exception;

/** Decodes the first page of an embedded JBIG2 stream into packed PDF samples. */
public final class JBIG2Decoder
{
    private JBIG2Decoder()
    {
    }

    public static void decode(InputStream encoded, InputStream globals, OutputStream output)
        throws IOException
    {
        try (Source data = new Source(encoded);
             Source globalData = globals == null ? null : new Source(globals))
        {
            JBIG2Globals shared = globalData == null ? null :
                new JBIG2Document(globalData).getGlobalSegments();
            JBIG2Page page = new JBIG2Document(data, shared).getPage(1);
            if (page == null || page.getPageInformationSegment() == null)
            {
                throw new IOException("Missing JBIG2 page information");
            }
            Bitmap bitmap = page.getBitmap();
            byte[] samples = bitmap.getByteArray();
            // JBIG2 encodes black as 1. The PDF decoder must return black as 0.
            for (int i = 0; i < samples.length; i++)
            {
                samples[i] = (byte) ~samples[i];
            }
            output.write(samples);
        }
        catch (JBIG2Exception | RuntimeException ex)
        {
            throw new IOException("Cannot decode JBIG2 image", ex);
        }
    }

    private static final class Source extends ImageInputStreamImpl
    {
        private final RandomAccessReadBuffer data;
        private final long size;

        Source(InputStream encoded) throws IOException
        {
            data = new RandomAccessReadBuffer(encoded);
            size = data.length();
        }

        @Override
        public long length()
        {
            return size;
        }

        @Override
        public int read() throws IOException
        {
            if (streamPos >= size)
            {
                return -1;
            }
            data.seek(streamPos);
            int value = data.read();
            if (value != -1)
            {
                streamPos++;
            }
            return value;
        }

        @Override
        public int read(byte[] bytes, int offset, int count) throws IOException
        {
            if (streamPos >= size)
            {
                return -1;
            }
            data.seek(streamPos);
            int read = data.read(bytes, offset, count);
            if (read > 0)
            {
                streamPos += read;
            }
            return read;
        }

        @Override
        public void close() throws IOException
        {
            data.close();
            super.close();
        }
    }
}
