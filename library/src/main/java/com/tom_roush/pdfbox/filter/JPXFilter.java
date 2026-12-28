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

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Build;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;

import kotlin.coroutines.EmptyCoroutineContext;
import kotlinx.coroutines.BuildersKt;

import com.gemalto.jp2.JP2Decoder;
import com.gemalto.jp2.JP2Encoder;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSBase;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDJPXColorSpace;
import com.tom_roush.pdfbox.util.GraphicsUtil;

/**
 * Decompress data encoded using the wavelet-based JPEG 2000 standard,
 * reproducing the original data.
 *
 * Requires the optional ImageToolboxLibs jp2decoder or JP2ForAndroid.
 *
 * @author John Hewson
 * @author Timo Boehme
 */
public final class JPXFilter extends Filter
{
    @Override
    public DecodeResult decode(InputStream encoded, OutputStream decoded, COSDictionary
        parameters, int index, DecodeOptions options) throws IOException
    {
        Bitmap image;
        try
        {
            JP2Decoder decoder = new JP2Decoder(encoded);
            try
            {
                JP2Decoder.Header header = decoder.readHeader();
                if (header == null)
                {
                    throw new IOException("Cannot read JPX header");
                }
                GraphicsUtil.checkBitmapDimensions(header.getWidth(), header.getHeight());
            }
            catch (NoSuchMethodError ex)
            {
                // Older JP2ForAndroid exposes the header as fields instead of getters.
                if (parameters.containsKey(COSName.WIDTH) && parameters.containsKey(COSName.HEIGHT))
                {
                    GraphicsUtil.checkBitmapDimensions(parameters.getInt(COSName.WIDTH),
                        parameters.getInt(COSName.HEIGHT));
                }
            }
            image = decoder.decode();
        }
        catch (LinkageError ex)
        {
            throw missingCodec(ex);
        }
        if (image == null)
        {
            throw new IOException("Cannot decode JPX image");
        }

        try
        {
            COSDictionary repaired = new COSDictionary(parameters);
            DecodeResult result = new DecodeResult(repaired);
            int width = image.getWidth();
            int height = image.getHeight();
            repaired.setInt(COSName.WIDTH, width);
            repaired.setInt(COSName.HEIGHT, height);
            repaired.setInt(COSName.BITS_PER_COMPONENT, 8);
            if (!parameters.getBoolean(COSName.IMAGE_MASK, false))
            {
                repaired.removeItem(COSName.DECODE);
            }
            if (!parameters.containsKey(COSName.COLORSPACE))
            {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && image.getColorSpace() != null)
                {
                    result.setColorSpace(new PDJPXColorSpace(image.getColorSpace()));
                }
                else
                {
                    repaired.setItem(COSName.COLORSPACE, COSName.DEVICERGB);
                }
            }
            if (parameters.getInt(COSName.SMASK_IN_DATA) > 0 && image.hasAlpha())
            {
                result.setJPXSMask(image.extractAlpha());
            }

            // The decoder expands grayscale samples to RGB as well.
            boolean gray = isSingleComponent(parameters.getDictionaryObject(COSName.COLORSPACE, COSName.CS));
            int[] pixels = new int[width];
            byte[] row = new byte[gray ? width : width * 3];
            for (int y = 0; y < height; y++)
            {
                image.getPixels(pixels, 0, width, 0, y, width, 1);
                int pos = 0;
                for (int color : pixels)
                {
                    row[pos++] = (byte) Color.red(color);
                    if (!gray)
                    {
                        row[pos++] = (byte) Color.green(color);
                        row[pos++] = (byte) Color.blue(color);
                    }
                }
                decoded.write(row);
            }
            return result;
        }
        finally
        {
            image.recycle();
        }
    }

    private static boolean isSingleComponent(COSBase space)
    {
        if (space instanceof COSArray && ((COSArray) space).size() > 0)
        {
            COSArray array = (COSArray) space;
            space = array.getObject(0);
            if (COSName.ICCBASED.equals(space) && array.size() > 1 &&
                array.getObject(1) instanceof COSDictionary)
            {
                return ((COSDictionary) array.getObject(1)).getInt(COSName.N) == 1;
            }
        }
        return COSName.DEVICEGRAY.equals(space) || COSName.G.equals(space) || COSName.CALGRAY.equals(space) ||
            COSName.INDEXED.equals(space) || COSName.I.equals(space) || COSName.SEPARATION.equals(space);
    }

    @Override
    public DecodeResult decode(InputStream encoded, OutputStream decoded,
        COSDictionary parameters, int index) throws IOException
    {
        return decode(encoded, decoded, parameters, index, DecodeOptions.DEFAULT);
    }

    private MissingImageReaderException missingCodec(LinkageError cause)
    {
        MissingImageReaderException exception = new MissingImageReaderException(
            "Cannot load JPEG 2000 codec. Add ImageToolboxLibs:jp2decoder to the application.");
        exception.initCause(cause);
        return exception;
    }

    @Override
    protected void encode(InputStream input, OutputStream encoded, COSDictionary parameters)
        throws IOException
    {
        Bitmap bitmap = BitmapFactory.decodeStream(input);
        if (bitmap == null)
        {
            throw new IOException("Cannot read source image for JPX encoding");
        }
        try
        {
            JP2Encoder encoder = new JP2Encoder(bitmap);
            byte[] data;
            try
            {
                // JP2ForAndroid exposes a synchronous Java method.
                data = (byte[]) JP2Encoder.class.getMethod("encode").invoke(encoder);
            }
            catch (NoSuchMethodException ex)
            {
                data = KotlinEncoder.encode(encoder);
            }
            catch (IllegalAccessException ex)
            {
                throw new IOException("Cannot encode JPX image", ex);
            }
            catch (InvocationTargetException ex)
            {
                throw new IOException("Cannot encode JPX image", ex);
            }
            if (data == null || data.length == 0)
            {
                throw new IOException("Cannot encode JPX image");
            }
            encoded.write(data);
            encoded.flush();
        }
        catch (LinkageError ex)
        {
            throw missingCodec(ex);
        }
        finally
        {
            bitmap.recycle();
        }
    }

    // Keep the optional coroutine types out of JPXFilter's method signatures.
    private static final class KotlinEncoder
    {
        static byte[] encode(JP2Encoder encoder) throws IOException
        {
            try
            {
                return BuildersKt.runBlocking(EmptyCoroutineContext.INSTANCE,
                    (scope, continuation) -> encoder.encode(continuation));
            }
            catch (InterruptedException ex)
            {
                Thread.currentThread().interrupt();
                throw new IOException("JPX encoding interrupted", ex);
            }
        }
    }
}
