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
package com.tom_roush.pdfbox.pdmodel.graphics.image;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSBase;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSNumber;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.filter.DecodeOptions;
import com.tom_roush.pdfbox.filter.FlateFilterDecoderStream;
import com.tom_roush.pdfbox.io.IOUtils;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColorSpace;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDICCBased;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDJPXColorSpace;
import com.tom_roush.pdfbox.util.GraphicsUtil;

/**
 * Reads a sampled image from a PDF file.
 * @author John Hewson
 */
final class SampledImageReader
{
    private static final List<String> DCT_FILTERS = Arrays.asList(
        COSName.DCT_DECODE.getName(), COSName.DCT_DECODE_ABBREVIATION.getName());

    private SampledImageReader()
    {
    }

    private static InputStream openSamples(PDImage image, DecodeOptions options) throws IOException
    {
        // A plain Flate image can be inflated one row at a time. The general filter chain
        // materializes all decoded samples, even when only a small region is requested.
        if (image instanceof PDImageXObject)
        {
            COSStream stream = ((PDImageXObject) image).getCOSObject();
            COSBase filter = stream.getFilters();
            if ((COSName.FLATE_DECODE.equals(filter) || COSName.FLATE_DECODE_ABBREVIATION.equals(filter)) &&
                !stream.containsKey(COSName.DECODE_PARMS) && !stream.containsKey(COSName.DP))
            {
                return new FlateFilterDecoderStream(stream.createRawInputStream());
            }
        }
        return image.createInputStream(options);
    }

    /**
     * Returns an ARGB image filled with the given paint and using the given image as a mask.
     * @param paint the paint to fill the visible portions of the image with
     * @return a masked image filled with the given paint
     * @throws IOException if the image cannot be read
     * @throws IllegalStateException if the image is not a stencil.
     */
    public static Bitmap getStencilImage(PDImage pdImage, Paint paint) throws IOException
    {
        int width = pdImage.getWidth();
        int height = pdImage.getHeight();

        GraphicsUtil.checkBitmapDimensions(width, height);
        Bitmap masked = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        new Canvas(masked).drawRect(0, 0, width, height, paint);

        // Stencil masks are always one bit per sample, padded to whole rows.
        float[] decode = getDecodeArray(pdImage, PDDeviceGray.INSTANCE, 1);
        int transparent = decode[0] < decode[1] ? 1 : 0;
        byte[] row = new byte[(width + 7) / 8];
        int[] pixels = new int[width];
        try (InputStream input = openSamples(pdImage, DecodeOptions.DEFAULT))
        {
            for (int y = 0; y < height; y++)
            {
                if (IOUtils.populateBuffer(input, row) < row.length)
                {
                    Log.w("PdfBox-Android", "premature EOF, image will be incomplete");
                    break;
                }
                masked.getPixels(pixels, 0, width, 0, y, width, 1);
                for (int x = 0; x < width; x++)
                {
                    if (((row[x >> 3] >> (7 - (x & 7))) & 1) == transparent)
                    {
                        pixels[x] = Color.TRANSPARENT;
                    }
                }
                masked.setPixels(pixels, 0, width, 0, y, width, 1);
            }
        }
        return masked;
    }

    public static Bitmap getRGBImage(PDImage pdImage, COSArray colorKey) throws IOException
    {
        return getRGBImage(pdImage, null, 1, colorKey);
    }

    static RawImageRaster getRawRaster(PDImage image) throws IOException
    {
        if (image.isEmpty())
        {
            throw new IOException("Image stream is empty");
        }
        int width = image.getWidth();
        int height = image.getHeight();
        int bits = image.getBitsPerComponent();
        PDColorSpace space = image.getColorSpace();
        int components = space.getNumberOfComponents();
        String suffix = image.getSuffix();
        if (("jpg".equals(suffix) || "jpx".equals(suffix)) &&
            (bits != 8 || components != 1 && components != 3))
        {
            throw new IOException("Codec cannot return original image components");
        }
        if ("jpg".equals(suffix))
        {
            Bitmap bitmap = decodeJPEG(image, null, 1);
            try
            {
                width = bitmap.getWidth();
                height = bitmap.getHeight();
                RawImageRaster raster = new RawImageRaster(width, height, space, bits);
                int[] row = new int[width];
                byte[] samples = raster.getData();
                int pos = 0;
                for (int y = 0; y < height; y++)
                {
                    bitmap.getPixels(row, 0, width, 0, y, width, 1);
                    for (int pixel : row)
                    {
                        samples[pos++] = (byte) Color.red(pixel);
                        if (components == 3)
                        {
                            samples[pos++] = (byte) Color.green(pixel);
                            samples[pos++] = (byte) Color.blue(pixel);
                        }
                    }
                }
                return raster;
            }
            finally
            {
                bitmap.recycle();
            }
        }
        try (InputStream input = openSamples(image, DecodeOptions.DEFAULT))
        {
            RawImageRaster raster = new RawImageRaster(width, height, space, bits);
            if (IOUtils.populateBuffer(input, raster.getData()) != raster.getData().length)
            {
                throw new IOException("Truncated image raster");
            }
            return raster;
        }
    }

    static Bitmap getRawImage(PDImage image) throws IOException
    {
        PDColorSpace space = image.getColorSpace();
        if (image.getBitsPerComponent() > 8 ||
            space != PDDeviceGray.INSTANCE && space != PDDeviceRGB.INSTANCE &&
            !(space instanceof PDJPXColorSpace))
        {
            return null;
        }
        return getRGBImage(image, null);
    }

    private static Rect clipRegion(int width, int height, Rect region, int subsampling)
        throws IOException
    {
        Rect clipped = new Rect(0, 0, width, height);
        if (subsampling < 1 || clipped.isEmpty() || region != null && !clipped.intersect(region))
        {
            throw new IOException("Invalid image region or subsampling");
        }
        return clipped;
    }

    static Bitmap sampleBitmap(Bitmap bitmap, Rect region, int subsampling) throws IOException
    {
        if (region == null && subsampling == 1)
        {
            return bitmap;
        }
        Rect clipped = clipRegion(bitmap.getWidth(), bitmap.getHeight(), region, subsampling);
        if (subsampling == 1)
        {
            return Bitmap.createBitmap(bitmap, clipped.left, clipped.top, clipped.width(), clipped.height());
        }
        int width = 1 + (clipped.width() - 1) / subsampling;
        int height = 1 + (clipped.height() - 1) / subsampling;
        Bitmap result = Bitmap.createBitmap(width, height, bitmap.getConfig());
        int[] row = new int[clipped.width()];
        for (int y = 0; y < height; y++)
        {
            bitmap.getPixels(row, 0, row.length, clipped.left, clipped.top + y * subsampling, row.length, 1);
            for (int x = 1; x < width; x++)
            {
                row[x] = row[x * subsampling];
            }
            result.setPixels(row, 0, width, 0, y, width, 1);
        }
        return result;
    }

    /**
     * Returns the requested part of a sampled image. PDF rows are byte-aligned,
     * even when a pixel occupies only part of a byte.
     */
    public static Bitmap getRGBImage(PDImage pdImage, Rect region, int subsampling,
        COSArray colorKey) throws IOException
    {
        if (pdImage.isEmpty())
        {
            throw new IOException("Image stream is empty");
        }
        Rect clipped = clipRegion(pdImage.getWidth(), pdImage.getHeight(), region, subsampling);
        int width = 1 + (clipped.width() - 1) / subsampling;
        int height = 1 + (clipped.height() - 1) / subsampling;
        GraphicsUtil.checkBitmapDimensions(width, height);

        String suffix = pdImage.getSuffix();
        if ("jpg".equals(suffix))
        {
            return applyJPEGColorSpace(pdImage, decodeJPEG(pdImage, region, subsampling), colorKey);
        }

        PDColorSpace colorSpace = pdImage.getColorSpace();
        int components = colorSpace.getNumberOfComponents();
        if ("jpx".equals(suffix) && components != 1 && components != 3)
        {
            // The Android JPEG 2000 decoder exposes an RGB bitmap, even for CMYK input.
            colorSpace = PDDeviceRGB.INSTANCE;
            components = 3;
        }
        int bits = pdImage.getBitsPerComponent();
        if (components <= 0 || components > 32 ||
            bits != 1 && bits != 2 && bits != 4 && bits != 8 && bits != 16)
        {
            throw new IOException("Invalid image components or bit depth: " + components + " x " + bits);
        }
        float[] decode = getDecodeArray(pdImage, colorSpace, bits);
        if (decode.length != components * 2)
        {
            throw new IOException("Invalid decode array for " + colorSpace.getName());
        }
        float[] ranges = colorKey != null && colorKey.size() >= components * 2 ?
            colorKey.toFloatArray() : null;
        boolean direct = (bits == 8 || bits == 16) && ranges == null &&
            Arrays.equals(decode, colorSpace.getDefaultDecode(bits));
        boolean rgb = bits == 8 && direct && (colorSpace == PDDeviceRGB.INSTANCE || colorSpace instanceof PDJPXColorSpace ||
            colorSpace instanceof PDICCBased && ((PDICCBased) colorSpace).isSRGB());
        boolean gray = bits == 8 && direct && colorSpace == PDDeviceGray.INSTANCE;
        boolean rgb16 = bits == 16 && direct && colorSpace == PDDeviceRGB.INSTANCE;
        boolean gray16 = bits == 16 && direct && colorSpace == PDDeviceGray.INSTANCE;
        DecodeOptions options = new DecodeOptions(subsampling);
        options.setSourceRegion(clipped);
        try (InputStream input = openSamples(pdImage, options))
        {
            int inputWidth = pdImage.getWidth();
            if (options.isFilterSubsampled())
            {
                clipped = new Rect(0, 0, width, height);
                inputWidth = width;
                subsampling = 1;
            }
            long rowBits = (long) inputWidth * components * bits;
            if (rowBits > Integer.MAX_VALUE || (rowBits + 7) / 8 > Runtime.getRuntime().maxMemory())
            {
                throw new IOException("Image row too wide");
            }
            byte[] row = new byte[(int) ((rowBits + 7) / 8)];
            int[] pixels = new int[width];
            float[] values = new float[components];
            int[] palette = components == 1 && bits <= 8 && !gray ? new int[1 << bits] : null;
            Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < clipped.bottom; y++)
            {
                if (IOUtils.populateBuffer(input, row) != row.length)
                {
                    Log.w("PdfBox-Android", "premature EOF, image will be incomplete");
                    break;
                }
                if (y < clipped.top || (y - clipped.top) % subsampling != 0)
                {
                    continue;
                }
                for (int x = 0; x < width; x++)
                {
                    int offset = (clipped.left + x * subsampling) * components;
                    if (rgb)
                    {
                        pixels[x] = Color.rgb(row[offset] & 255, row[offset + 1] & 255, row[offset + 2] & 255);
                    }
                    else if (gray)
                    {
                        int value = row[offset] & 255;
                        pixels[x] = Color.rgb(value, value, value);
                    }
                    else if (rgb16)
                    {
                        int index = offset * 2;
                        pixels[x] = Color.rgb(channel16(row, index), channel16(row, index + 2),
                            channel16(row, index + 4));
                    }
                    else if (gray16)
                    {
                        int value = channel16(row, offset * 2);
                        pixels[x] = Color.rgb(value, value, value);
                    }
                    else if (palette != null)
                    {
                        // Convert at most 256 distinct samples, including Indexed and Separation.
                        int bit = offset * bits;
                        int sample = (row[bit >> 3] >> (8 - bits - (bit & 7))) & (palette.length - 1);
                        if (palette[sample] == 0)
                        {
                            palette[sample] = readPixel(row, offset, bits, values, decode, ranges, colorSpace);
                        }
                        pixels[x] = palette[sample];
                    }
                    else
                    {
                        pixels[x] = readPixel(row, offset, bits, values, decode, ranges, colorSpace);
                    }
                }
                result.setPixels(pixels, 0, width, 0, (y - clipped.top) / subsampling, width, 1);
            }
            return result;
        }
        catch (IllegalArgumentException ex)
        {
            throw new IOException(ex);
        }
    }

    private static Bitmap decodeJPEG(PDImage image, Rect region, int subsampling)
        throws IOException
    {
        // DCTFilter passes the compressed bytes through. Stop before it to avoid copying
        // the entire JPEG. Check the JPEG header independently of the PDF dictionary.
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = image.createInputStream(DCT_FILTERS))
        {
            BitmapFactory.decodeStream(input, null, options);
        }
        options.inSampleSize = 1;
        if (region == null && Integer.bitCount(subsampling) == 1)
        {
            options.inSampleSize = subsampling;
            subsampling = 1;
        }
        GraphicsUtil.checkBitmapDimensions(
            (int) Math.ceil((double) options.outWidth / options.inSampleSize),
            (int) Math.ceil((double) options.outHeight / options.inSampleSize));

        options.inJustDecodeBounds = false;
        options.inMutable = true;
        try (InputStream input = image.createInputStream(DCT_FILTERS))
        {
            Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
            if (bitmap == null)
            {
                throw new IOException("Cannot decode JPEG image");
            }
            Bitmap sampled = sampleBitmap(bitmap, region, subsampling);
            if (sampled != bitmap)
            {
                bitmap.recycle();
            }
            return sampled;
        }
    }

    private static Bitmap applyJPEGColorSpace(PDImage image, Bitmap bitmap, COSArray colorKey)
        throws IOException
    {
        PDColorSpace space;
        try
        {
            space = image.getColorSpace();
        }
        catch (IOException ex)
        {
            // A self-contained JPEG can still be displayed if the PDF omitted its ColorSpace.
            return bitmap;
        }
        int components = space.getNumberOfComponents();
        // BitmapFactory has already converted CMYK JPEGs to RGB. The original four samples
        // are unavailable and their (usually inverted) Decode array no longer applies.
        if (components != 1 && components != 3)
        {
            return bitmap;
        }
        float[] decode = getDecodeArray(image, space, 8);
        float[] ranges = colorKey != null && colorKey.size() >= components * 2 ?
            colorKey.toFloatArray() : null;
        if (ranges == null && Arrays.equals(decode, space.getDefaultDecode(8)) &&
            (space == PDDeviceGray.INSTANCE || space == PDDeviceRGB.INSTANCE ||
                space instanceof PDICCBased && ((PDICCBased) space).isSRGB()))
        {
            return bitmap;
        }
        if (!bitmap.isMutable())
        {
            bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true);
        }
        if (ranges != null)
        {
            bitmap.setHasAlpha(true);
        }
        int[] row = new int[bitmap.getWidth()];
        byte[] samples = new byte[components];
        float[] values = new float[components];
        for (int y = 0; y < bitmap.getHeight(); y++)
        {
            bitmap.getPixels(row, 0, row.length, 0, y, row.length, 1);
            for (int x = 0; x < row.length; x++)
            {
                samples[0] = (byte) Color.red(row[x]);
                if (components == 3)
                {
                    samples[1] = (byte) Color.green(row[x]);
                    samples[2] = (byte) Color.blue(row[x]);
                }
                row[x] = readPixel(samples, 0, 8, values, decode, ranges, space);
            }
            bitmap.setPixels(row, 0, row.length, 0, y, row.length, 1);
        }
        return bitmap;
    }

    private static int readPixel(byte[] row, int offset, int bits, float[] values, float[] decode,
        float[] ranges, PDColorSpace colorSpace) throws IOException
    {
        int max = (1 << bits) - 1;
        boolean masked = ranges != null;
        for (int i = 0; i < values.length; i++)
        {
            int bit = (offset + i) * bits;
            int index = bit >> 3;
            int sample = bits == 16 ? (row[index] & 255) << 8 | row[index + 1] & 255 :
                (row[index] >> (8 - bits - (bit & 7))) & max;
            if (masked && (sample < ranges[2 * i] || sample > ranges[2 * i + 1]))
            {
                masked = false;
            }
            float min = decode[2 * i];
            values[i] = min + sample * (decode[2 * i + 1] - min) / max;
        }
        if (masked)
        {
            return Color.TRANSPARENT;
        }
        float[] rgb = colorSpace.toRGB(values);
        return Color.rgb(channel(rgb[0]), channel(rgb[1]), channel(rgb[2]));
    }

    private static int channel(float value)
    {
        return Math.max(0, Math.min(255, Math.round(value * 255)));
    }

    private static int channel16(byte[] row, int offset)
    {
        int sample = ((row[offset] & 255) << 8) | (row[offset + 1] & 255);
        return (sample + 128) / 257;
    }

    private static float[] getDecodeArray(PDImage pdImage, PDColorSpace colorSpace, int bits)
    {
        COSArray cosDecode = pdImage.getDecode();
        if (cosDecode != null)
        {
            int count = colorSpace.getNumberOfComponents() * 2;
            if (cosDecode.size() >= count)
            {
                float[] decode = new float[count];
                boolean valid = true;
                for (int i = 0; i < count; i++)
                {
                    COSBase base = cosDecode.getObject(i);
                    if (!(base instanceof COSNumber))
                    {
                        valid = false;
                        break;
                    }
                    decode[i] = ((COSNumber) base).floatValue();
                }
                if (valid && (!pdImage.isStencil() || decode[0] >= 0 && decode[0] <= 1 &&
                    decode[1] >= 0 && decode[1] <= 1))
                {
                    return decode;
                }
            }
            Log.w("PdfBox-Android", "Invalid image decode array, using default");
        }
        return colorSpace.getDefaultDecode(bits);
    }
}
