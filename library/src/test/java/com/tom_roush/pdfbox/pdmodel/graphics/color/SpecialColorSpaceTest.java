package com.tom_roush.pdfbox.pdmodel.graphics.color;

import java.io.IOException;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSInteger;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSString;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class SpecialColorSpaceTest
{
    @Test
    public void cmykReturnsNormalizedRgb() throws IOException
    {
        PDColor color = new PDColor(new float[] { 1, 0, 0, 0 }, PDDeviceCMYK.INSTANCE);
        // Apache PDFBox 3.0.8, CGATS001Compat-v2-micro.icc.
        assertEquals(0x00aeef, color.toRGB());
        assertArrayEquals(new float[] { 0.56416f, 0.33518f, 0 },
            PDDeviceCMYK.INSTANCE.toRGB(new float[] { 0, 0.5f, 1, 0.5f }), 0.001f);
    }

    @Test
    public void indexedFactoryKeepsAnIndependentLookupTable() throws IOException
    {
        byte[] entries = { -1, 0, 0, 0, 0, -1 };
        PDIndexed indexed = PDIndexed.create(PDDeviceRGB.INSTANCE, 1, entries);
        entries[0] = 0;
        PDColorSpace reopened = PDColorSpace.create(indexed.getCOSObject());
        assertArrayEquals(new float[] { 1, 0, 0 }, reopened.toRGB(new float[] { 0 }), 0);
        assertArrayEquals(new float[] { 0, 0, 1 }, indexed.toRGB(new float[] { 1 }), 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void indexedFactoryRejectsTruncatedLookupTable() throws IOException
    {
        PDIndexed.create(PDDeviceRGB.INSTANCE, 1, new byte[5]);
    }

    @Test
    public void indexedClampsToLastCompleteEntry() throws IOException
    {
        COSArray indexed = new COSArray();
        indexed.add(COSName.INDEXED);
        indexed.add(COSName.DEVICERGB);
        indexed.add(COSInteger.get(255));
        indexed.add(new COSString(new byte[] { -1, 0, 0, 0, -1, 0, 1 }));
        PDColorSpace colorSpace = PDColorSpace.create(indexed);
        assertEquals(1, colorSpace.getNumberOfComponents());
        assertArrayEquals(new float[] { 1, 0, 0 }, colorSpace.toRGB(new float[] { -1 }), 0);
        assertArrayEquals(new float[] { 0, 1, 0 }, colorSpace.toRGB(new float[] { 255 }), 0);
    }

    @Test(expected = IOException.class)
    public void recursiveIndexedBaseIsRejected() throws IOException
    {
        COSArray indexed = new COSArray();
        indexed.add(COSName.INDEXED);
        indexed.add(indexed);
        indexed.add(COSInteger.ONE);
        indexed.add(new COSString(new byte[6]));
        PDColorSpace.create(indexed);
    }

    @Test
    public void spotColorUsesItsTintTransform() throws IOException
    {
        COSDictionary tint = new COSDictionary();
        tint.setInt(COSName.FUNCTION_TYPE, 2);
        tint.setInt(COSName.N, 1);
        tint.setItem(COSName.DOMAIN, array(0, 1));
        tint.setItem(COSName.C0, array(1, 1, 1));
        tint.setItem(COSName.C1, array(1, 0, 0));
        COSName red = COSName.getPDFName("Red");
        COSArray names = new COSArray();
        names.add(red);
        for (COSName type : new COSName[] { COSName.SEPARATION, COSName.DEVICEN })
        {
            COSArray spot = new COSArray();
            spot.add(type);
            spot.add(type == COSName.SEPARATION ? red : names);
            spot.add(COSName.DEVICERGB);
            spot.add(tint);
            PDColorSpace colorSpace = PDColorSpace.create(spot);
            assertEquals(1, colorSpace.getNumberOfComponents());
            assertArrayEquals(new float[] { 1, 0.25f, 0.25f },
                colorSpace.toRGB(new float[] { 0.75f }), 0);
        }
    }

    private COSArray array(float... values)
    {
        COSArray array = new COSArray();
        array.setFloatArray(values);
        return array;
    }
}
