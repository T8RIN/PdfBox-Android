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
package com.tom_roush.pdfbox.pdmodel.graphics.shading;

import android.graphics.PointF;

import java.io.IOException;

import com.tom_roush.harmony.awt.geom.AffineTransform;
import com.tom_roush.harmony.javax.imageio.stream.ImageInputStream;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.pdmodel.common.PDRange;
import com.tom_roush.pdfbox.util.Matrix;

/**
 * Common resources for shading types 6 and 7
 */
abstract class PDMeshBasedShadingType extends PDShadingType4
{

    PDMeshBasedShadingType(COSDictionary shadingDictionary)
    {
        super(shadingDictionary);
    }

    @Override
    final void readTriangles(MeshInput input, TriangleConsumer target) throws IOException
    {
        int controlPoints = getShadingType() == SHADING_TYPE6 ? 12 : 16;
        Patch previous = null;
        while (input.hasNext())
        {
            int flag = input.flag();
            if (previous == null && flag != 0)
            {
                throw new IOException("Invalid initial patch flag: " + flag);
            }
            PointF[] edge = null;
            float[][] colors = null;
            switch (flag)
            {
                case 1:
                    edge = previous.getFlag1Edge();
                    colors = previous.getFlag1Color();
                    break;
                case 2:
                    edge = previous.getFlag2Edge();
                    colors = previous.getFlag2Color();
                    break;
                case 3:
                    edge = previous.getFlag3Edge();
                    colors = previous.getFlag3Color();
                    break;
                default:
                    break;
            }
            previous = readPatch(input, flag == 0, edge, colors, input.maxCoord, input.maxColor,
                input.rangeX, input.rangeY, input.colors, input.matrix, input.xform, controlPoints);
            for (ShadedTriangle triangle : previous.listOfTriangles)
            {
                target.accept(triangle);
            }
        }
    }

    /**
     * Read a single patch from a data stream, a patch contains information of its coordinates and color parameters.
     *
     * @param input the image source data stream
     * @param isFree whether this is a free patch
     * @param implicitEdge implicit edge when a patch is not free, otherwise it's not used
     * @param implicitCornerColor implicit colors when a patch is not free, otherwise it's not used
     * @param maxSrcCoord the maximum coordinate value calculated from source data
     * @param maxSrcColor the maximum color value calculated from source data
     * @param rangeX range for coordinate x
     * @param rangeY range for coordinate y
     * @param colRange range for color
     * @param matrix the pattern matrix concatenated with that of the parent content stream
     * @param xform transformation for user to device space
     * @param controlPoints number of control points, 12 for type 6 shading and 16 for type 7 shading
     * @return a single patch
     * @throws IOException when something went wrong
     */
    protected Patch readPatch(ImageInputStream input, boolean isFree, PointF[] implicitEdge,
            float[][] implicitCornerColor, long maxSrcCoord, long maxSrcColor, PDRange rangeX,
            PDRange rangeY, PDRange[] colRange, Matrix matrix, AffineTransform xform,
            int controlPoints) throws IOException
    {
        int numberOfColorComponents = getNumberOfColorComponents();
        float[][] color = new float[4][numberOfColorComponents];
        PointF[] points = new PointF[controlPoints];
        int pStart = 4;
        int cStart = 2;
        if (isFree)
        {
            pStart = 0;
            cStart = 0;
        }
        else
        {
            points[0] = implicitEdge[0];
            points[1] = implicitEdge[1];
            points[2] = implicitEdge[2];
            points[3] = implicitEdge[3];

            for (int i = 0; i < numberOfColorComponents; i++)
            {
                color[0][i] = implicitCornerColor[0][i];
                color[1][i] = implicitCornerColor[1][i];
            }
        }

        int bitsPerCoordinate = getBitsPerCoordinate();
        for (int i = pStart; i < controlPoints; i++)
        {
            long x = input.readBits(bitsPerCoordinate);
            long y = input.readBits(bitsPerCoordinate);
            float px = interpolate(x, maxSrcCoord, rangeX.getMin(), rangeX.getMax());
            float py = interpolate(y, maxSrcCoord, rangeY.getMin(), rangeY.getMax());
            PointF p = matrix.transformPoint(px, py);
            xform.transform(p, p);
            points[i] = p;
        }
        int bitsPerComponent = getBitsPerComponent();
        for (int i = cStart; i < 4; i++)
        {
            for (int j = 0; j < numberOfColorComponents; j++)
            {
                long c = input.readBits(bitsPerComponent);
                color[i][j] = interpolate(c, maxSrcColor, colRange[j].getMin(),
                        colRange[j].getMax());
            }
        }
        return generatePatch(points, color);
    }

    /**
     * Create a patch using control points and 4 corner color values, in Type6ShadingContext, a CoonsPatch is returned;
     * in Type6ShadingContext, a TensorPatch is returned.
     *
     * @param points 12 or 16 control points
     * @param color 4 corner colors
     * @return a patch instance
     */
    abstract Patch generatePatch(PointF[] points, float[][] color);
}
