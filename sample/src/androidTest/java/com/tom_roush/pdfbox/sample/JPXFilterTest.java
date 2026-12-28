package com.tom_roush.pdfbox.sample;

import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.filter.DecodeResult;
import com.tom_roush.pdfbox.filter.JPXFilter;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDCalGray;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceCMYK;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class JPXFilterTest
{
    @Test
    public void roundTripWithOptionalCodec() throws IOException
    {
        Bitmap source = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888);
        source.setHasAlpha(false);
        source.eraseColor(Color.CYAN);
        source.setPixel(31, 15, Color.RED);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, png));

        JPXFilter filter = new JPXFilter();
        ByteArrayOutputStream jpx = new ByteArrayOutputStream();
        filter.encode(new ByteArrayInputStream(png.toByteArray()), jpx, new COSDictionary(), 0);
        byte[] encoded = jpx.toByteArray();

        ByteArrayOutputStream rgb = new ByteArrayOutputStream();
        DecodeResult result = filter.decode(new ByteArrayInputStream(encoded), rgb, new COSDictionary(), 0);
        assertEquals(32, result.getParameters().getInt(COSName.WIDTH));
        assertEquals(16, result.getParameters().getInt(COSName.HEIGHT));
        assertEquals(8, result.getParameters().getInt(COSName.BITS_PER_COMPONENT));
        assertEquals(32 * 16 * 3, rgb.size());

        try (PDDocument document = new PDDocument())
        {
            PDImageXObject image = new PDImageXObject(document, new ByteArrayInputStream(encoded),
                COSName.JPX_DECODE, 1, 1, 16, null);
            assertEquals(32, image.getWidth());
            assertEquals(16, image.getHeight());
            assertEquals(8, image.getBitsPerComponent());
            assertEquals(3, image.getColorSpace().getNumberOfComponents());
            Bitmap decoded = image.getImage();
            assertEquals(Color.CYAN, decoded.getPixel(0, 0));
            assertEquals(Color.RED, decoded.getPixel(31, 15));
        }
    }

    @Test
    public void singleComponentJpxKeepsRowBoundaries() throws IOException
    {
        try (PDDocument document = new PDDocument();
             InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                 .getAssets().open("gray.jp2"))
        {
            PDImageXObject image = new PDImageXObject(document, input, COSName.JPX_DECODE,
                2, 2, 8, new PDCalGray());
            assertArrayEquals(new byte[] { 0, 127, -1, (byte) 171 }, image.getRawRaster().getData());
        }
    }

    @Test
    public void cmykJpxIsConvertedOnlyOnce() throws IOException
    {
        // Lossless 2x2 JP2, one full-strength C, Y, M or K sample per pixel.
        try (PDDocument document = new PDDocument();
             InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                 .getAssets().open("cmyk.jp2"))
        {
            PDImageXObject image = new PDImageXObject(document, input, COSName.JPX_DECODE,
                2, 2, 8, PDDeviceCMYK.INSTANCE);
            Bitmap bitmap = image.getImage();
            assertEquals(Color.CYAN, bitmap.getPixel(0, 0));
            assertEquals(Color.YELLOW, bitmap.getPixel(1, 0));
            assertEquals(Color.MAGENTA, bitmap.getPixel(0, 1));
            assertEquals(Color.BLACK, bitmap.getPixel(1, 1));
        }
    }

    @Test(expected = IOException.class)
    public void invalidJpxReturnsIOException() throws IOException
    {
        new JPXFilter().decode(new ByteArrayInputStream(new byte[16]),
            new ByteArrayOutputStream(), new COSDictionary(), 0);
    }
}
