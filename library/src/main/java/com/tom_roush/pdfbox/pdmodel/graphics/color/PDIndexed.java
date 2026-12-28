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
package com.tom_roush.pdfbox.pdmodel.graphics.color;

import java.io.IOException;
import java.io.InputStream;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSBase;
import com.tom_roush.pdfbox.cos.COSInteger;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSNumber;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.cos.COSString;
import com.tom_roush.pdfbox.pdmodel.PDResources;
import com.tom_roush.pdfbox.io.IOUtils;

/**
 * An Indexed colour space specifies that an area is to be painted using a colour table
 * of arbitrary colours from another color space.
 *
 * @author John Hewson
 * @author Ben Litchfield
 */
public final class PDIndexed extends PDSpecialColorSpace
{
    private final PDColor initialColor = new PDColor(new float[] { 0 }, this);

    private PDColorSpace baseColorSpace = null;

    private float[][] colorTable;

    /**
     * Creates a new Indexed color space.
     * Default DeviceRGB, hival 255.
     *
     * @deprecated This will be removed in 4.0. If you need it, please contact us.
     */
    @Deprecated
    public PDIndexed()
    {
        array = new COSArray();
        array.add(COSName.INDEXED);
        array.add(COSName.DEVICERGB);
        array.add(COSInteger.get(255));
        array.add(com.tom_roush.pdfbox.cos.COSNull.NULL);
    }

    /**
     * Creates a new indexed color space from the given PDF array.
     * @param indexedArray the array containing the indexed parameters
     * @throws java.io.IOException
     */
    public PDIndexed(COSArray indexedArray) throws IOException
    {
        this(indexedArray, null);
    }

    /**
     * Creates a new indexed color space from the given PDF array.
     * @param indexedArray the array containing the indexed parameters
     * @param resources the resources, can be null. Allows to use its cache for the colorspace.
     * @throws java.io.IOException
     */
    public PDIndexed(COSArray indexedArray, PDResources resources) throws IOException
    {
        array = indexedArray;
        if (array.size() < 4 || !(array.getObject(2) instanceof COSNumber))
        {
            throw new IOException("Invalid Indexed color space");
        }
        // don't call getObject(1), we want to pass a reference if possible
        // to profit from caching (PDFBOX-4149)
        baseColorSpace = PDColorSpace.create(array.get(1), resources);
        readColorTable();
    }

    /** Creates an indexed color space with entries 0 through hival. */
    public static PDIndexed create(PDColorSpace base, int hival, byte[] lookupData)
            throws IOException
    {
        if (base == null)
        {
            throw new IllegalArgumentException("base must not be null");
        }
        if (lookupData == null)
        {
            throw new IllegalArgumentException("lookupData must not be null");
        }
        if (hival < 0 || hival > 255)
        {
            throw new IllegalArgumentException("hival must be between 0 and 255");
        }
        int expected = (hival + 1) * base.getNumberOfComponents();
        if (lookupData.length < expected)
        {
            throw new IllegalArgumentException("lookupData too short: expected at least " + expected
                    + " bytes ((hival+1) * components), got " + lookupData.length);
        }
        PDIndexed pdIndexed = new PDIndexed();
        pdIndexed.baseColorSpace = base;
        pdIndexed.array.set(1, base.getCOSObject());
        pdIndexed.array.set(2, hival);
        COSString cosLookupData = new COSString(lookupData, true);
        pdIndexed.array.set(3, cosLookupData);
        pdIndexed.readColorTable();
        return pdIndexed;
    }

    @Override
    public String getName()
    {
        return COSName.INDEXED.getName();
    }

    @Override
    public int getNumberOfComponents()
    {
        return 1;
    }

    @Override
    public float[] getDefaultDecode(int bitsPerComponent)
    {
        return new float[] { 0, (float)Math.pow(2, bitsPerComponent) - 1 };
    }

    @Override
    public PDColor getInitialColor()
    {
        return initialColor;
    }

    @Override
    public float[] toRGB(float[] value)
    {
        int index = Math.max(0, Math.min(Math.round(value[0]), colorTable.length - 1));
        return colorTable[index].clone();
    }

    /**
     * Returns the base color space.
     * @return the base color space.
     */
    public PDColorSpace getBaseColorSpace()
    {
        return baseColorSpace;
    }

    // returns "hival" array element
    private int getHival()
    {
        return ((COSNumber) array.getObject(2)).intValue();
    }

    private void readColorTable() throws IOException
    {
        int count = Math.min(getHival(), 255) + 1;
        int components = baseColorSpace.getNumberOfComponents();
        if (count < 1 || components < 1 || components > 32)
        {
            throw new IOException("Invalid Indexed color table dimensions");
        }

        byte[] data;
        int size;
        COSBase lookup = array.getObject(3);
        if (lookup instanceof COSString)
        {
            data = ((COSString) lookup).getBytes();
            size = data.length;
        }
        else if (lookup instanceof COSStream)
        {
            data = new byte[count * components];
            try (InputStream input = ((COSStream) lookup).createInputStream())
            {
                size = (int) IOUtils.populateBuffer(input, data);
            }
        }
        else
        {
            throw new IOException("Invalid Indexed color table");
        }

        // Some files specify a larger hival than the number of complete entries.
        count = Math.min(count, size / components);
        if (count == 0)
        {
            throw new IOException("Empty Indexed color table");
        }
        colorTable = new float[count][];
        float[] decode = baseColorSpace.getDefaultDecode(8);
        int offset = 0;
        for (int i = 0; i < count; i++)
        {
            float[] value = new float[components];
            for (int c = 0; c < components; c++)
            {
                float min = decode[c * 2];
                value[c] = min + (data[offset++] & 255) / 255f * (decode[c * 2 + 1] - min);
            }
            colorTable[i] = baseColorSpace.toRGB(value);
        }
    }

    /**
     * Sets the base color space.
     * @param base the base color space
     *
     * @deprecated This will be removed in 4.0. If you need it, please contact us.
     */
    @Deprecated
    public void setBaseColorSpace(PDColorSpace base)
    {
        array.set(1, base.getCOSObject());
        baseColorSpace = base;
    }

    /**
     * Sets the highest value that is allowed. This cannot be higher than 255.
     * @param high the highest value for the lookup table
     *
     * @deprecated This will be removed in 4.0. If you need it, please contact us.
     */
    @Deprecated
    public void setHighValue(int high)
    {
        array.set(2, high);
    }

    @Override
    public String toString()
    {
        return "Indexed{base:" + baseColorSpace + " " +
                "hival:" + getHival() + " " +
                "lookup:(" + colorTable.length + " entries)}";
    }
}
