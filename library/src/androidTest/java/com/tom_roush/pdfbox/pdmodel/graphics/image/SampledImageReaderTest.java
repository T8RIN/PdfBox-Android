package com.tom_roush.pdfbox.pdmodel.graphics.image;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;
import java.util.zip.DeflaterOutputStream;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSInteger;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.cos.COSString;
import com.tom_roush.pdfbox.filter.JPXFilter;
import com.tom_roush.pdfbox.filter.MissingImageReaderException;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.common.PDStream;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceCMYK;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDIndexed;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SampledImageReaderTest
{
    @Test
    public void indexedRowsHaveIndependentPadding() throws IOException
    {
        COSArray palette = new COSArray();
        palette.add(COSName.I);
        palette.add(COSName.RGB);
        palette.add(COSInteger.get(3));
        palette.add(new COSString(new byte[] { 0, 0, 0, -1, 0, 0, 0, -1, 0, 0, 0, -1 }));
        COSDictionary params = new COSDictionary();
        params.setItem(COSName.CS, palette);
        params.setInt(COSName.BPC, 2);
        params.setInt(COSName.W, 3);
        params.setInt(COSName.H, 2);
        PDInlineImage image = new PDInlineImage(params, new byte[] { 0x1b, (byte) 0xe4 }, null);
        RawImageRaster raster = image.getRawRaster();
        assertEquals(2, raster.getBitsPerComponent());
        assertEquals(1, raster.getRowBytes());
        assertEquals(2, raster.getSample(2, 0, 0));
        assertEquals(3, raster.getSample(0, 1, 0));
        assertNull(image.getRawImage());
        Bitmap bitmap = image.getImage();
        assertEquals(Color.BLACK, bitmap.getPixel(0, 0));
        assertEquals(Color.RED, bitmap.getPixel(1, 0));
        assertEquals(Color.GREEN, bitmap.getPixel(2, 0));
        assertEquals(Color.BLUE, bitmap.getPixel(0, 1));
        assertEquals(Color.RED, bitmap.getPixel(2, 1));
    }

    @Test
    public void rawRasterPreservesAllCmykBandsBeforeDecode() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            byte[] data = { 0x12, 0x34, 0, 0, -1, -1, (byte) 0x80, 0x01 };
            PDImageXObject image = new PDImageXObject(doc, new ByteArrayInputStream(data),
                null, 1, 1, 16, PDDeviceCMYK.INSTANCE);
            COSArray inverse = new COSArray();
            inverse.setFloatArray(new float[] { 1, 0, 1, 0, 1, 0, 1, 0 });
            image.setDecode(inverse);
            RawImageRaster raster = image.getRawRaster();
            assertEquals(4, raster.getNumBands());
            assertEquals(16, raster.getBitsPerComponent());
            assertEquals(8, raster.getRowBytes());
            assertEquals(0x1234, raster.getSample(0, 0, 0));
            assertEquals(65535, raster.getSample(0, 0, 2));
            assertEquals(0x8001, raster.getSample(0, 0, 3));
            assertArrayEquals(data, raster.getData());
            assertNull(image.getRawImage());
        }
    }

    @Test
    public void grayIsOpaqueAnd16BitRowsKeepTheirHeight() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            byte[] data = { 0, 0, -1, -1, -128, 0, 0, 0 };
            PDImageXObject image = new PDImageXObject(doc, new ByteArrayInputStream(data),
                null, 2, 2, 16, PDDeviceGray.INSTANCE);
            Bitmap bitmap = image.getImage();
            assertEquals(2, bitmap.getHeight());
            assertEquals(Color.BLACK, bitmap.getPixel(0, 0));
            assertEquals(Color.WHITE, bitmap.getPixel(1, 0));
            assertEquals(Color.rgb(128, 128, 128), bitmap.getPixel(0, 1));
        }
    }

    @Test
    public void sixteenBitRgbRoundsLowBytesBeforeConversionAndHonorsDecode() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            byte[] samples = {
                0, -128, 0, -127, 127, -1,
                -1, 126, -1, 127, -128, 0
            };
            PDImageXObject image = new PDImageXObject(doc, new ByteArrayInputStream(samples),
                null, 2, 1, 16, PDDeviceRGB.INSTANCE);
            Bitmap bitmap = image.getImage();
            assertEquals(Color.rgb(0, 1, 127), bitmap.getPixel(0, 0));
            assertEquals(Color.rgb(254, 255, 128), bitmap.getPixel(1, 0));
            COSArray inverse = new COSArray();
            inverse.setFloatArray(new float[] { 1, 0, 1, 0, 1, 0 });
            image.setDecode(inverse);
            assertEquals(Color.rgb(1, 0, 127), image.getImage().getPixel(1, 0));
        }
    }

    @Test
    public void plainFlateCropDoesNotReadPastTheRequestedRows() throws IOException
    {
        byte[] samples = new byte[128 * 128];
        new Random(17).nextBytes(samples);
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(encoded))
        {
            deflater.write(samples);
        }
        ByteArrayInputStream input = new ByteArrayInputStream(encoded.toByteArray());
        try (COSStream stream = new COSStream()
        {
            @Override
            public InputStream createRawInputStream()
            {
                return input;
            }
        })
        {
            stream.setItem(COSName.FILTER, COSName.FLATE_DECODE);
            stream.setInt(COSName.LENGTH, encoded.size());
            PDImageXObject image = new PDImageXObject(new PDStream(stream), null);
            image.setWidth(128);
            image.setHeight(128);
            image.setBitsPerComponent(8);
            image.setColorSpace(PDDeviceGray.INSTANCE);
            Bitmap cropped = image.getImage(new Rect(15, 2, 32, 4), 1);
            assertEquals(samples[3 * 128 + 15] & 255, Color.red(cropped.getPixel(0, 1)));
            assertTrue(input.available() > 0);
        }
    }

    @Test
    public void regionAndSubsamplingApplyToBothImageAndSoftMask() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            Bitmap source = Bitmap.createBitmap(5, 3, Bitmap.Config.ARGB_8888);
            source.eraseColor(Color.BLUE);
            source.setPixel(1, 1, Color.TRANSPARENT);
            source.setPixel(3, 1, 0x80ff0000);
            PDImageXObject image = LosslessFactory.createFromImage(doc, source);
            Bitmap bitmap = image.getImage(new Rect(1, 1, 4, 4), 2);
            assertEquals(2, bitmap.getWidth());
            assertEquals(1, bitmap.getHeight());
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0));
            assertEquals(0x80ff0000, bitmap.getPixel(1, 0));
        }
    }

    @Test
    public void cropCoordinatesAreMappedToTheMasksResolution() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            PDImageXObject image = new PDImageXObject(doc, new ByteArrayInputStream(new byte[32]),
                null, 8, 4, 8, PDDeviceGray.INSTANCE);
            PDImageXObject mask = new PDImageXObject(doc,
                new ByteArrayInputStream(new byte[] { 0, 0, 0, 0, 0, 0, -1, 0 }),
                null, 4, 2, 8, PDDeviceGray.INSTANCE);
            image.getCOSObject().setItem(COSName.SMASK, mask);
            Rect region = new Rect(4, 2, 12, 9);
            Bitmap cropped = image.getImage(region, 1);
            assertEquals(new Rect(4, 2, 12, 9), region);
            assertEquals(4, cropped.getWidth());
            assertEquals(2, cropped.getHeight());
            assertEquals(Color.BLACK, cropped.getPixel(0, 0));
            assertEquals(Color.TRANSPARENT, cropped.getPixel(3, 1));
        }
    }

    @Test
    public void largerSoftMaskPreservesDetailOverSolidIndexedImage() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            COSArray palette = new COSArray();
            palette.add(COSName.INDEXED);
            palette.add(COSName.DEVICERGB);
            palette.add(COSInteger.ONE);
            palette.add(new COSString(new byte[] { 0, 0, 0, -1, -1, -1 }));
            PDImageXObject image = new PDImageXObject(doc, new ByteArrayInputStream(new byte[2]),
                null, 2, 2, 1, new PDIndexed(palette));
            byte[] rows = { 0x20, (byte) 0xf8, 0x20 };
            PDImageXObject mask = new PDImageXObject(doc, new ByteArrayInputStream(rows),
                null, 5, 3, 1, PDDeviceGray.INSTANCE);
            mask.setInterpolate(true);
            image.getCOSObject().setItem(COSName.SMASK, mask);

            Bitmap bitmap = image.getImage();
            assertEquals(5, bitmap.getWidth());
            assertEquals(3, bitmap.getHeight());
            for (int y = 0; y < 3; y++)
            {
                for (int x = 0; x < 5; x++)
                {
                    assertEquals(x == 2 || y == 1 ? Color.BLACK : Color.TRANSPARENT,
                        bitmap.getPixel(x, y));
                }
            }
        }
    }

    @Test
    public void cmykCombinesBlackWithEachChannel() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            byte[] data = { 0, 85, -1, 102, 0, 0, 0, -1 };
            PDImageXObject image = new PDImageXObject(doc, new ByteArrayInputStream(data),
                null, 2, 1, 8, PDDeviceCMYK.INSTANCE);
            Bitmap bitmap = image.getImage();
            assertEquals(0xffa67604, bitmap.getPixel(0, 0));
            assertEquals(0xff231f20, bitmap.getPixel(1, 0));
        }
    }

    @Test
    public void cmykAndColorKeyUseOriginalSamples() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            byte[] data = { 0, 0, 0, 0, -1, 0, 0, 0 };
            PDImageXObject image = new PDImageXObject(doc, new ByteArrayInputStream(data),
                null, 2, 1, 8, PDDeviceCMYK.INSTANCE);
            COSArray mask = new COSArray();
            mask.setFloatArray(new float[] { 0, 0, 0, 0, 0, 0, 0, 0 });
            image.getCOSObject().setItem(COSName.MASK, mask);
            Bitmap bitmap = image.getImage();
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0));
            assertEquals(0xff00aeef, bitmap.getPixel(1, 0));
        }
    }

    @Test
    public void jpegAlphaMaskPreservesEachRowLosslessly() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            Bitmap source = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888);
            source.setPixels(new int[] {
                Color.TRANSPARENT, 0x01ffffff, 0x40ffffff,
                0x80ffffff, 0xfeffffff, Color.WHITE
            }, 0, 3, 0, 0, 3, 2);
            PDImageXObject image = JPEGFactory.createFromImage(doc, source);
            PDImageXObject mask = image.getSoftMask();
            assertEquals(COSName.FLATE_DECODE, mask.getCOSObject().getItem(COSName.FILTER));
            assertArrayEquals(new byte[] { 0, 1, 64, -128, -2, -1 }, mask.getRawRaster().getData());
        }
    }

    @Test
    public void jpegReadsClippedRegionsAndSubsampledThumbnails() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            Bitmap source = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888);
            source.setHasAlpha(false);
            source.eraseColor(Color.WHITE);
            PDImageXObject image = JPEGFactory.createFromImage(doc, source);
            image.getCOSObject().setItem(COSName.FILTER, COSName.DCT_DECODE_ABBREVIATION);
            Bitmap thumbnail = image.getImage(null, 4);
            assertEquals(8, thumbnail.getWidth());
            assertEquals(4, thumbnail.getHeight());
            Bitmap region = image.getImage(new Rect(23, 10, 33, 16), 2);
            assertEquals(5, region.getWidth());
            assertEquals(3, region.getHeight());
            assertEquals(Color.WHITE, region.getPixel(4, 2));
        }
    }

    @Test
    public void jpegAppliesDecodeAfterCheckingTheColorKey() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            Bitmap source = Bitmap.createBitmap(16, 8, Bitmap.Config.ARGB_8888);
            source.setHasAlpha(false);
            source.eraseColor(Color.WHITE);
            PDImageXObject image = JPEGFactory.createFromImage(doc, source);
            COSArray inverse = new COSArray();
            inverse.setFloatArray(new float[] { 1, 0, 1, 0, 1, 0 });
            image.setDecode(inverse);
            assertEquals(Color.BLACK, image.getImage(new Rect(0, 0, 4, 4), 1).getPixel(0, 0));

            COSArray white = new COSArray();
            white.setFloatArray(new float[] { 255, 255, 255, 255, 255, 255 });
            image.getCOSObject().setItem(COSName.MASK, white);
            assertEquals(Color.TRANSPARENT, image.getImage().getPixel(0, 0));
        }
    }

    @Test
    public void recycledBitmapIsNotReturnedFromCache() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            PDImageXObject image = new PDImageXObject(doc,
                new ByteArrayInputStream(new byte[] { 0, 0, -1 }), null, 1, 1, 8, PDDeviceRGB.INSTANCE);
            image.getImage().recycle();
            assertEquals(Color.BLUE, image.getImage().getPixel(0, 0));
        }
    }

    @Test(expected = IOException.class)
    public void invalidDimensionsDoNotReachBitmapAllocation() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            PDImageXObject image = new PDImageXObject(doc, new ByteArrayInputStream(new byte[1]),
                null, Integer.MAX_VALUE, 2, 8, PDDeviceGray.INSTANCE);
            image.getImage();
        }
    }

    @Test(expected = MissingImageReaderException.class)
    public void missingJpxCodecReturnsReaderException() throws IOException
    {
        new JPXFilter().decode(new ByteArrayInputStream(new byte[0]),
            new ByteArrayOutputStream(), new COSDictionary(), 0);
    }
}
