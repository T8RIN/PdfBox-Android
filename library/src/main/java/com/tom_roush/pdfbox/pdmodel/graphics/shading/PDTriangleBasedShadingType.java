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
package com.tom_roush.pdfbox.pdmodel.graphics.shading;

import android.graphics.PointF;
import android.graphics.RectF;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

import com.tom_roush.harmony.awt.geom.AffineTransform;
import com.tom_roush.harmony.javax.imageio.stream.ImageInputStream;
import com.tom_roush.harmony.javax.imageio.stream.ImageInputStreamImpl;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSNumber;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRange;
import com.tom_roush.pdfbox.util.Matrix;

/**
 * Common resources for shading types 4,5,6 and 7
 */
abstract class PDTriangleBasedShadingType extends PDShading
{
    // an array of 2^n numbers specifying the linear mapping of sample values
    // into the range appropriate for the function's output values. Default
    // value: same as the value of Range
    private COSArray decode = null;

    private int bitsPerCoordinate = -1;
    private int bitsPerColorComponent = -1;

    PDTriangleBasedShadingType(COSDictionary shadingDictionary)
    {
        super(shadingDictionary);
    }

    /**
     * The bits per component of this shading. This will return -1 if one has not been set.
     *
     * @return the number of bits per component
     */
    public int getBitsPerComponent()
    {
        if (bitsPerColorComponent == -1)
        {
            bitsPerColorComponent = getCOSObject().getInt(COSName.BITS_PER_COMPONENT, -1);
        }
        return bitsPerColorComponent;
    }

    /**
     * Set the number of bits per component.
     *
     * @param bitsPerComponent the number of bits per component
     */
    public void setBitsPerComponent(int bitsPerComponent)
    {
        getCOSObject().setInt(COSName.BITS_PER_COMPONENT, bitsPerComponent);
        bitsPerColorComponent = bitsPerComponent;
    }

    /**
     * The bits per coordinate of this shading. This will return -1 if one has
     * not been set.
     *
     * @return the number of bits per coordinate
     */
    public int getBitsPerCoordinate()
    {
        if (bitsPerCoordinate == -1)
        {
            bitsPerCoordinate = getCOSObject().getInt(COSName.BITS_PER_COORDINATE, -1);
        }
        return bitsPerCoordinate;
    }

    /**
     * Set the number of bits per coordinate.
     *
     * @param bitsPerCoordinate the number of bits per coordinate
     */
    public void setBitsPerCoordinate(int bitsPerCoordinate)
    {
        getCOSObject().setInt(COSName.BITS_PER_COORDINATE, bitsPerCoordinate);
        this.bitsPerCoordinate = bitsPerCoordinate;
    }

    /**
     * The number of color components of this shading.
     *
     * @return number of color components of this shading
     */
    public int getNumberOfColorComponents() throws IOException
    {
        // A /Function array also takes a single interpolated input.
        return getCOSObject().getDictionaryObject(COSName.FUNCTION) == null ?
            getColorSpace().getNumberOfComponents() : 1;
    }

    /**
     * Returns all decode values as COSArray.
     *
     * @return the decode array
     */
    private COSArray getDecodeValues()
    {
        if (decode == null)
        {
            decode = getCOSObject().getCOSArray(COSName.DECODE);
        }
        return decode;
    }

    /**
     * This will set the decode values.
     *
     * @param decodeValues the new decode values
     */
    public void setDecodeValues(COSArray decodeValues)
    {
        decode = decodeValues;
        getCOSObject().setItem(COSName.DECODE, decodeValues);
    }

    /**
     * Get the decode for the input parameter.
     *
     * @param paramNum the function parameter number
     * @return the decode parameter range or null if none is set
     */
    public PDRange getDecodeForParameter(int paramNum)
    {
        PDRange retval = null;
        COSArray decodeValues = getDecodeValues();
        if (decodeValues != null && paramNum >= 0 && paramNum < decodeValues.size() / 2 &&
            decodeValues.getObject(2 * paramNum) instanceof COSNumber &&
            decodeValues.getObject(2 * paramNum + 1) instanceof COSNumber)
        {
            retval = new PDRange(decodeValues, paramNum);
        }
        return retval;
    }

    /**
     * Calculate the interpolation, see p.345 pdf spec 1.7.
     *
     * @param src src value
     * @param srcMax max src value (2^bits-1)
     * @param dstMin min dst value
     * @param dstMax max dst value
     * @return interpolated value
     */
    protected float interpolate(float src, long srcMax, float dstMin, float dstMax)
    {
        return (float) (dstMin + src * ((double) dstMax - dstMin) / srcMax);
    }

    /**
     * Read a vertex from the bit input stream performs interpolations.
     *
     * @param input bit input stream
     * @param maxSrcCoord max value for source coordinate (2^bits-1)
     * @param maxSrcColor max value for source color (2^bits-1)
     * @param rangeX dest range for X
     * @param rangeY dest range for Y
     * @param colRangeTab dest range array for colors
     * @param matrix the pattern matrix concatenated with that of the parent content stream
     * @return a new vertex with the flag and the interpolated values
     * @throws IOException if something went wrong
     */
    protected Vertex readVertex(ImageInputStream input, long maxSrcCoord, long maxSrcColor,
        PDRange rangeX, PDRange rangeY, PDRange[] colRangeTab,
        Matrix matrix, AffineTransform xform) throws IOException
    {
        int numberOfColorComponents = colRangeTab.length;
        float[] colorComponentTab = new float[numberOfColorComponents];
        long x = input.readBits(bitsPerCoordinate);
        long y = input.readBits(bitsPerCoordinate);
        float dstX = interpolate(x, maxSrcCoord, rangeX.getMin(), rangeX.getMax());
        float dstY = interpolate(y, maxSrcCoord, rangeY.getMin(), rangeY.getMax());
        PointF p = matrix.transformPoint(dstX, dstY);
        xform.transform(p, p);

        for (int n = 0; n < numberOfColorComponents; ++n)
        {
            int color = (int) input.readBits(bitsPerColorComponent);
            colorComponentTab[n] = interpolate(color, maxSrcColor, colRangeTab[n].getMin(),
                colRangeTab[n].getMax());
        }

        // "Each set of vertex data shall occupy a whole number of bytes.
        // If the total number of bits required is not divisible by 8, the last data byte
        // for each vertex is padded at the end with extra bits, which shall be ignored."
        int bitOffset = input.getBitOffset();
        if (bitOffset != 0)
        {
            input.readBits(8 - bitOffset);
        }

        return new Vertex(p, colorComponentTab);
    }

    interface TriangleConsumer
    {
        void accept(ShadedTriangle triangle) throws IOException;
    }

    // Process triangles in stream order. Type 5 only needs one lattice row and
    // types 6 and 7 only need the preceding patch for shared edges.
    final void processTriangles(AffineTransform xform, Matrix matrix, TriangleConsumer target)
        throws IOException
    {
        if (!(getCOSObject() instanceof COSStream))
        {
            return;
        }
        try (InputStream stream = new BufferedInputStream(((COSStream) getCOSObject()).createInputStream()))
        {
            MeshInput input = new MeshInput(stream, xform, matrix);
            readTriangles(input, target);
        }
    }

    abstract void readTriangles(MeshInput input, TriangleConsumer target) throws IOException;

    /**
     * Forward-only reader for the packed values in a shading stream. No seeking
     * or buffering of previously consumed vertices is necessary.
     */
    final class MeshInput extends ImageInputStreamImpl
    {
        private final InputStream stream;
        private int current;
        final Matrix matrix;
        final AffineTransform xform;
        final PDRange rangeX;
        final PDRange rangeY;
        final PDRange[] colors;
        final long maxCoord;
        final long maxColor;
        final int flagBits;

        MeshInput(InputStream stream, AffineTransform xform, Matrix matrix) throws IOException
        {
            this.stream = stream;
            this.matrix = matrix;
            this.xform = xform;
            int coordinateBits = getBitsPerCoordinate();
            int colorBits = getBitsPerComponent();
            flagBits = PDTriangleBasedShadingType.this instanceof PDShadingType4 ?
                ((PDShadingType4) PDTriangleBasedShadingType.this).getBitsPerFlag() : 0;
            if (coordinateBits < 1 || coordinateBits > 32 || colorBits < 1 || colorBits > 16 ||
                getShadingType() != SHADING_TYPE5 && flagBits != 2 && flagBits != 4 && flagBits != 8)
            {
                throw new IOException("Invalid mesh bit depths");
            }
            maxCoord = (1L << coordinateBits) - 1;
            maxColor = (1L << colorBits) - 1;
            int count = getNumberOfColorComponents();
            if (count < 1 || count > 32)
            {
                throw new IOException("Invalid mesh component count: " + count);
            }
            rangeX = range(0);
            rangeY = range(1);
            colors = new PDRange[count];
            for (int i = 0; i < count; i++)
            {
                colors[i] = range(2 + i);
            }
        }

        private PDRange range(int index) throws IOException
        {
            PDRange result = getDecodeForParameter(index);
            if (result == null)
            {
                throw new IOException("Missing mesh /Decode range " + index);
            }
            return result;
        }

        boolean hasNext() throws IOException
        {
            stream.mark(1);
            int next = stream.read();
            stream.reset();
            return next != -1;
        }

        int flag() throws IOException
        {
            return (int) (readBits(flagBits) & 3);
        }

        Vertex vertex() throws IOException
        {
            return readVertex(this, maxCoord, maxColor, rangeX, rangeY, colors, matrix, xform);
        }

        @Override
        public long readBits(int count) throws IOException
        {
            long result = 0;
            while (count > 0)
            {
                if (bitOffset == 0)
                {
                    current = stream.read();
                    if (current == -1)
                    {
                        throw new EOFException("Truncated mesh data");
                    }
                }
                int bits = Math.min(8 - bitOffset, count);
                int shift = 8 - bitOffset - bits;
                result = (result << bits) | ((current >> shift) & ((1 << bits) - 1));
                bitOffset = (bitOffset + bits) & 7;
                count -= bits;
            }
            return result;
        }

        @Override
        public int read() throws IOException
        {
            bitOffset = 0;
            return stream.read();
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException
        {
            bitOffset = 0;
            return stream.read(bytes, offset, length);
        }
    }

    @Override
    public RectF getBounds(AffineTransform xform, Matrix matrix) throws IOException
    {
        final RectF bounds = new RectF(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY);
        processTriangles(xform, matrix, triangle -> {
            for (PointF point : triangle.corner)
            {
                bounds.union(point.x, point.y);
            }
        });
        return bounds.isEmpty() ? new RectF() : bounds;
    }
}
