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
import android.graphics.Color;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.io.IOUtils;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceCMYK;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB;

/**
 * Factory for creating a PDImageXObject containing a JPEG compressed image.
 * @author John Hewson
 */
public final class JPEGFactory
{
    private JPEGFactory()
    {
    }

    /**
     * Creates a new JPEG Image XObject from an input stream containing JPEG data.
     *
     * The input stream data will be preserved and embedded in the PDF file without modification.
     * @param document the document where the image will be created
     * @param stream a stream of JPEG data
     * @return a new Image XObject
     *
     * @throws IOException if the input stream cannot be read
     */
    public static PDImageXObject createFromStream(PDDocument document, InputStream stream)
        throws IOException
    {
        PDImageXObject image = new PDImageXObject(document);
        try (OutputStream out = image.getCOSObject().createRawOutputStream())
        {
            IOUtils.copy(stream, out);
        }
        try (DataInputStream input = new DataInputStream(image.getCOSObject().createRawInputStream()))
        {
            readFrameHeader(input, image);
        }
        image.getCOSObject().setItem(COSName.FILTER, COSName.DCT_DECODE);
        return image;
    }

    /**
     * Creates a new JPEG Image XObject from a byte array containing JPEG data.
     *
     * @param document the document where the image will be created
     * @param byteArray bytes of JPEG image
     * @return a new Image XObject
     *
     * @throws IOException if the input stream cannot be read
     */
    public static PDImageXObject createFromByteArray(PDDocument document, byte[] byteArray)
        throws IOException
    {
        return createFromStream(document, new ByteArrayInputStream(byteArray));
    }

    // Read the frame component count, not the number of components of an individual scan.
    // BitmapFactory reports RGB after conversion, including for gray and CMYK JPEGs.
    private static void readFrameHeader(DataInputStream input, PDImageXObject image) throws IOException
    {
        if (input.readUnsignedShort() != 0xffd8)
        {
            throw new IOException("Missing JPEG SOI marker");
        }
        while (input.readUnsignedByte() == 0xff)
        {
            int marker;
            do
            {
                marker = input.readUnsignedByte();
            }
            while (marker == 0xff);
            if (marker == 0xd9 || marker == 0xda)
            {
                break;
            }
            if (marker == 1 || marker >= 0xd0 && marker <= 0xd7)
            {
                continue;
            }
            int length = input.readUnsignedShort();
            if (marker >= 0xc0 && marker <= 0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc)
            {
                int precision = input.readUnsignedByte();
                int height = input.readUnsignedShort();
                int width = input.readUnsignedShort();
                int components = input.readUnsignedByte();
                if (width == 0 || height == 0 || precision != 8 || length != 8 + 3 * components)
                {
                    throw new IOException("Invalid or unsupported JPEG frame header");
                }
                image.setWidth(width);
                image.setHeight(height);
                image.setBitsPerComponent(precision);
                switch (components)
                {
                    case 1:
                        image.setColorSpace(PDDeviceGray.INSTANCE);
                        return;
                    case 3:
                        image.setColorSpace(PDDeviceRGB.INSTANCE);
                        return;
                    case 4:
                        image.setColorSpace(PDDeviceCMYK.INSTANCE);
                        COSArray decode = new COSArray();
                        decode.setFloatArray(new float[] { 1, 0, 1, 0, 1, 0, 1, 0 });
                        image.setDecode(decode);
                        return;
                    default:
                        throw new IOException("Unsupported JPEG component count: " + components);
                }
            }
            if (length < 2 || input.skipBytes(length - 2) != length - 2)
            {
                throw new IOException("Invalid JPEG segment length");
            }
        }
        throw new IOException("Missing JPEG frame header");
    }

    /**
     * Creates a new JPEG PDImageXObject from a Bitmap.
     * <p>
     * Do not read a JPEG image from a stream/file and call this method; you'll get more speed and
     * quality by calling {@link #createFromStream(com.tom_roush.pdfbox.pdmodel.PDDocument,
     * java.io.InputStream) createFromStream()} instead.
     *
     * @param document the document where the image will be created
     * @param image the Bitmap to embed
     * @return a new Image XObject
     * @throws IOException if the JPEG data cannot be written
     */
    public static PDImageXObject createFromImage(PDDocument document, Bitmap image)
        throws IOException
    {
        return createFromImage(document, image, 0.75f);
    }

    /**
     * Creates a new JPEG PDImageXObject from a Bitmap and a given quality.
     * <p>
     * Do not read a JPEG image from a stream/file and call this method; you'll get more speed and
     * quality by calling {@link #createFromStream(com.tom_roush.pdfbox.pdmodel.PDDocument,
     * java.io.InputStream) createFromStream()} instead.
     *
     * The image will be created with a dpi value of 72 to be stored in metadata.
     * @param document the document where the image will be created
     * @param image the Bitmap to embed
     * @param quality The desired JPEG compression quality; between 0 (best
     * compression) and 1 (best image quality). See
     * {@link Bitmap#compress(Bitmap.CompressFormat, int, OutputStream)} for more details.
     * @return a new Image XObject
     * @throws IOException if the JPEG data cannot be written
     */
    public static PDImageXObject createFromImage(PDDocument document, Bitmap image,
        float quality) throws IOException
    {
        return createFromImage(document, image, quality, 72);
    }

    /**
     * Creates a new JPEG Image XObject from a Bitmap, a given quality and dpi metadata.
     * <p>
     * Do not read a JPEG image from a stream/file and call this method; you'll get more speed and
     * quality by calling {@link #createFromStream(com.tom_roush.pdfbox.pdmodel.PDDocument,
     * java.io.InputStream) createFromStream()} instead.
     *
     * @param document the document where the image will be created
     * @param image the Bitmap to embed
     * @param quality The desired JPEG compression quality; between 0 (best
     * compression) and 1 (best image quality). See
     * {@link Bitmap#compress(Bitmap.CompressFormat, int, OutputStream)} for more details.
     * @param dpi the desired dpi (resolution) value of the JPEG to be stored in metadata. This
     * value has no influence on image content or size.
     * @return a new Image XObject
     * @throws IOException if the JPEG data cannot be written
     */
    public static PDImageXObject createFromImage(PDDocument document, Bitmap image,
        float quality, int dpi) throws IOException
    {
        return createJPEG(document, image, quality);
    }

    private static PDImageXObject createJPEG(PDDocument document, Bitmap image, float quality)
        throws IOException
    {
        PDImageXObject jpeg = new PDImageXObject(document);
        jpeg.setWidth(image.getWidth());
        jpeg.setHeight(image.getHeight());
        jpeg.setBitsPerComponent(8);
        jpeg.setColorSpace(PDDeviceRGB.INSTANCE);
        try (OutputStream output = jpeg.getCOSObject().createRawOutputStream())
        {
            if (!image.compress(Bitmap.CompressFormat.JPEG, (int) (quality * 100), output))
            {
                throw new IOException("JPEG compression failed");
            }
        }
        jpeg.getCOSObject().setItem(COSName.FILTER, COSName.DCT_DECODE);
        if (image.hasAlpha())
        {
            jpeg.getCOSObject().setItem(COSName.SMASK, createAlphaFromARGBImage(document, image));
        }
        return jpeg;
    }

    private static PDImageXObject createAlphaFromARGBImage(PDDocument document, Bitmap image)
        throws IOException
    {
        int width = image.getWidth();
        int height = image.getHeight();
        PDImageXObject mask = new PDImageXObject(document);
        mask.setWidth(width);
        mask.setHeight(height);
        mask.setBitsPerComponent(8);
        mask.setColorSpace(PDDeviceGray.INSTANCE);
        try (OutputStream output = LosslessFactory.flateStream(mask))
        {
            int[] row = new int[width];
            byte[] alpha = new byte[width];
            for (int y = 0; y < height; y++)
            {
                image.getPixels(row, 0, width, 0, y, width, 1);
                for (int x = 0; x < width; x++)
                {
                    alpha[x] = (byte) Color.alpha(row[x]);
                }
                output.write(alpha);
            }
        }
        return mask;
    }
}
