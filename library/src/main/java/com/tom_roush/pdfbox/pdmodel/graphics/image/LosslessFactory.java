/*
 * Copyright 2014 The Apache Software Foundation.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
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

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorSpace;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.os.Build;
import android.util.Half;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.filter.Filter;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB;

/**
 * Creates Flate-compressed image XObjects from Android bitmaps.
 *
 * @author Tilman Hausherr
 */
public final class LosslessFactory
{
    private LosslessFactory()
    {
    }

    /**
     * Writes RGB and optional soft mask samples directly into the document's stream cache.
     * ALPHA_8 is a grayscale image. RGBA_F16 is converted to 16-bit components in the sRGB
     * range, with out-of-gamut values clipped to [0, 1].
     */
    public static PDImageXObject createFromImage(PDDocument document, Bitmap image) throws IOException
    {
        if (Build.VERSION.SDK_INT >= 26 && image.getConfig() == Bitmap.Config.HARDWARE)
        {
            Bitmap software = image.copy(Bitmap.Config.ARGB_8888, false);
            if (software == null)
            {
                throw new IOException("Cannot read hardware bitmap");
            }
            try
            {
                return createFromImage(document, software);
            }
            finally
            {
                software.recycle();
            }
        }

        boolean gray = image.getConfig() == Bitmap.Config.ALPHA_8;
        boolean wide = Build.VERSION.SDK_INT >= 26 && image.getConfig() == Bitmap.Config.RGBA_F16;
        int bits = wide ? 16 : 8;
        PDImageXObject result = createImage(document, image, bits, gray);
        PDImageXObject mask = image.hasAlpha() && !gray ? createImage(document, image, bits, true) : null;
        try (OutputStream pixels = flateStream(result);
             OutputStream alpha = mask == null ? null : flateStream(mask))
        {
            if (Build.VERSION.SDK_INT >= 26 && wide)
            {
                writeHalfFloat(image, pixels, alpha);
            }
            else
            {
                writeBytes(image, pixels, alpha, gray);
            }
        }
        if (mask != null)
        {
            result.getCOSObject().setItem(COSName.SMASK, mask);
        }
        return result;
    }

    private static PDImageXObject createImage(PDDocument document, Bitmap image, int bits,
            boolean gray) throws IOException
    {
        PDImageXObject result = new PDImageXObject(document);
        result.setWidth(image.getWidth());
        result.setHeight(image.getHeight());
        result.setBitsPerComponent(bits);
        result.setColorSpace(gray ? PDDeviceGray.INSTANCE : PDDeviceRGB.INSTANCE);
        return result;
    }

    static OutputStream flateStream(PDImageXObject image) throws IOException
    {
        // Writing to a filtered COSOutputStream would buffer the entire uncompressed image.
        image.getCOSObject().setItem(COSName.FILTER, COSName.FLATE_DECODE);
        return new DeflaterOutputStream(image.getCOSObject().createRawOutputStream(),
                new Deflater(Filter.getCompressionLevel()), 8192)
        {
            @Override
            public void close() throws IOException
            {
                try
                {
                    super.close();
                }
                finally
                {
                    def.end();
                }
            }
        };
    }

    private static void writeBytes(Bitmap image, OutputStream pixels, OutputStream alpha,
            boolean gray) throws IOException
    {
        int width = image.getWidth();
        int[] colors = new int[width];
        byte[] row = new byte[width * (gray ? 1 : 3)];
        byte[] opacity = alpha == null ? null : new byte[width];
        for (int y = 0; y < image.getHeight(); y++)
        {
            image.getPixels(colors, 0, width, 0, y, width, 1);
            int offset = 0;
            for (int x = 0; x < width; x++)
            {
                int argb = colors[x];
                if (gray)
                {
                    row[offset++] = (byte) (argb >>> 24);
                    continue;
                }
                row[offset++] = (byte) (argb >>> 16);
                row[offset++] = (byte) (argb >>> 8);
                row[offset++] = (byte) argb;
                if (opacity != null)
                {
                    opacity[x] = (byte) (argb >>> 24);
                }
            }
            pixels.write(row);
            if (alpha != null)
            {
                alpha.write(opacity);
            }
        }
    }

    @TargetApi(26)
    private static void writeHalfFloat(Bitmap image, OutputStream pixels, OutputStream alpha)
            throws IOException
    {
        // getPixels() truncates F16 to eight bits. Copy strips instead of allocating another
        // full-size image. Canvas performs the color conversion, without scaling or compositing.
        int width = image.getWidth();
        int rows = Math.min(image.getHeight(), Math.max(1, 65536 / width));
        boolean straight = image.hasAlpha() && !image.isPremultiplied();
        Bitmap strip = straight ? image : Bitmap.createBitmap(width, rows, Bitmap.Config.RGBA_F16,
                true, ColorSpace.get(ColorSpace.Named.EXTENDED_SRGB));
        try
        {
            Canvas canvas = straight ? null : new Canvas(strip);
            Paint paint = new Paint();
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
            Rect source = new Rect();
            Rect target = new Rect();
            ByteBuffer buffer = ByteBuffer.allocate(strip.getByteCount()).order(ByteOrder.nativeOrder());
            byte[] row = new byte[6 * width];
            byte[] opacity = alpha == null ? null : new byte[2 * width];
            ColorSpace.Connector connector = straight ? ColorSpace.connect(image.getColorSpace()) : null;
            float[] rgb = new float[3];
            for (int y = 0; y < image.getHeight(); y += strip.getHeight())
            {
                int lines = Math.min(strip.getHeight(), image.getHeight() - y);
                if (canvas != null)
                {
                    source.set(0, y, width, y + lines);
                    target.set(0, 0, width, lines);
                    canvas.drawBitmap(image, source, target, paint);
                }
                buffer.clear();
                strip.copyPixelsToBuffer(buffer);
                for (int line = 0; line < lines; line++)
                {
                    buffer.position(line * strip.getRowBytes());
                    for (int x = 0; x < width; x++)
                    {
                        rgb[0] = readHalf(buffer);
                        rgb[1] = readHalf(buffer);
                        rgb[2] = readHalf(buffer);
                        float a = readHalf(buffer);
                        if (connector != null)
                        {
                            connector.transform(rgb);
                        }
                        float factor = !straight && a > 0 ? 1 / a : 1;
                        writeSample(row, 6 * x, rgb[0] * factor);
                        writeSample(row, 6 * x + 2, rgb[1] * factor);
                        writeSample(row, 6 * x + 4, rgb[2] * factor);
                        if (opacity != null)
                        {
                            writeSample(opacity, 2 * x, a);
                        }
                    }
                    pixels.write(row);
                    if (alpha != null)
                    {
                        alpha.write(opacity);
                    }
                }
            }
        }
        finally
        {
            if (strip != image)
            {
                strip.recycle();
            }
        }
    }

    // Lint flags the argument of Half.toFloat itself as an implicit short-to-float cast.
    @SuppressLint("HalfFloat")
    @TargetApi(26)
    private static float readHalf(ByteBuffer buffer)
    {
        return Half.toFloat(buffer.getShort());
    }

    private static void writeSample(byte[] output, int offset, float value)
    {
        int sample = Math.min(65535, Math.max(0, Math.round(value * 65535)));
        output[offset] = (byte) (sample >>> 8);
        output[offset + 1] = (byte) sample;
    }
}
