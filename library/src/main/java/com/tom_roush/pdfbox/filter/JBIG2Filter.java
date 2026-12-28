package com.tom_roush.pdfbox.filter;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSBase;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.jbig2.JBIG2Decoder;

final class JBIG2Filter extends Filter
{
    @Override
    public DecodeResult decode(InputStream encoded, OutputStream decoded, COSDictionary parameters,
        int index) throws IOException
    {
        COSDictionary params = getDecodeParams(parameters, index);
        COSStream globals = params.getCOSStream(COSName.JBIG2_GLOBALS);
        if (globals != null)
        {
            // Globals contain segment data, never another JBIG2 page.
            COSBase filters = globals.getFilters();
            if (globals == parameters || COSName.JBIG2_DECODE.equals(filters) ||
                filters instanceof COSArray && ((COSArray) filters).indexOf(COSName.JBIG2_DECODE) >= 0)
            {
                throw new IOException("Recursive JBIG2 globals");
            }
        }
        try (InputStream input = globals == null ? null : globals.createInputStream())
        {
            JBIG2Decoder.decode(encoded, input, decoded);
        }
        return new DecodeResult(parameters);
    }

    @Override
    protected void encode(InputStream input, OutputStream encoded, COSDictionary parameters)
    {
        throw new UnsupportedOperationException("JBIG2 encoding not implemented");
    }
}
