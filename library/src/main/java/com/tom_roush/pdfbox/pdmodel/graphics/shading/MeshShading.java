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

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PointF;

import java.io.IOException;

import com.tom_roush.harmony.awt.geom.AffineTransform;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColorSpace;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDPattern;
import com.tom_roush.pdfbox.util.Matrix;

/** Rasterizes Gouraud triangles and Coons or tensor-product patches into an Android bitmap. */
public final class MeshShading
{
    private final Bitmap bitmap;
    private final PDShading shading;
    private final PDColorSpace colorSpace;
    private final boolean hasFunction;
    private final float[] components;
    private final int[] pixels;

    private MeshShading(PDTriangleBasedShadingType shading, Bitmap bitmap) throws IOException
    {
        this.bitmap = bitmap;
        this.shading = shading;
        colorSpace = shading.getColorSpace();
        if (colorSpace == null || colorSpace instanceof PDPattern ||
            colorSpace.getNumberOfComponents() < 1 || colorSpace.getNumberOfComponents() > 32)
        {
            throw new IOException("Invalid mesh color space");
        }
        hasFunction = shading.getCOSObject().getDictionaryObject(COSName.FUNCTION) != null;
        components = new float[shading.getNumberOfColorComponents()];
        pixels = new int[Math.min(bitmap.getWidth(), 4096)];
    }

    /**
     * Paints a type 4, 5, 6 or 7 shading. The matrix maps PDF coordinates directly
     * to pixels in the mutable destination. Pixels outside the mesh are preserved.
     */
    public static void render(PDShading shading, Matrix matrix, Bitmap bitmap) throws IOException
    {
        if (!(shading instanceof PDTriangleBasedShadingType))
        {
            throw new IOException("Expected a mesh shading");
        }
        PDTriangleBasedShadingType mesh = (PDTriangleBasedShadingType) shading;
        MeshShading renderer = new MeshShading(mesh, bitmap);
        mesh.processTriangles(new AffineTransform(), matrix, renderer::drawTriangle);
    }

    private void drawTriangle(ShadedTriangle triangle) throws IOException
    {
        PointF a = triangle.corner[0];
        PointF b = triangle.corner[1];
        PointF c = triangle.corner[2];
        double bx = (double) b.x - a.x;
        double by = (double) b.y - a.y;
        double cx = (double) c.x - a.x;
        double cy = (double) c.y - a.y;
        double determinant = bx * cy - cx * by;
        if (determinant == 0 || Double.isInfinite(determinant) || Double.isNaN(determinant))
        {
            return;
        }

        PointF top = a;
        PointF middle = b;
        PointF bottom = c;
        if (top.y > middle.y)
        {
            top = b;
            middle = a;
        }
        if (middle.y > bottom.y)
        {
            bottom = middle;
            middle = c;
        }
        if (top.y > middle.y)
        {
            PointF temp = top;
            top = middle;
            middle = temp;
        }

        // Sample pixel centers. Including the top and left edges only gives
        // adjacent triangles a common boundary without cracks or double painting.
        int first = Math.max(0, (int) Math.ceil(top.y - 0.5));
        int end = Math.min(bitmap.getHeight(), (int) Math.ceil(bottom.y - 0.5));
        for (int y = first; y < end; y++)
        {
            double py = y + 0.5;
            double x0 = intersection(top, bottom, py);
            double x1 = py < middle.y ? intersection(top, middle, py) : intersection(middle, bottom, py);
            int left = Math.max(0, (int) Math.ceil(Math.min(x0, x1) - 0.5));
            int right = Math.min(bitmap.getWidth(), (int) Math.ceil(Math.max(x0, x1) - 0.5));
            for (int x = left; x < right;)
            {
                int count = Math.min(pixels.length, right - x);
                for (int i = 0; i < count; i++)
                {
                    double px = x + i + 0.5 - a.x;
                    double wb = (px * cy - (py - a.y) * cx) / determinant;
                    double wc = ((py - a.y) * bx - px * by) / determinant;
                    for (int j = 0; j < components.length; j++)
                    {
                        components[j] = (float) ((1 - wb - wc) * triangle.color[0][j]
                            + wb * triangle.color[1][j] + wc * triangle.color[2][j]);
                    }
                    pixels[i] = color();
                }
                bitmap.setPixels(pixels, 0, count, x, y, count, 1);
                x += count;
            }
        }
    }

    private static double intersection(PointF start, PointF end, double y)
    {
        return start.x + (y - start.y) * ((double) end.x - start.x) / ((double) end.y - start.y);
    }

    private int color() throws IOException
    {
        // Functions operate on the interpolated parameter, not on the vertices.
        float[] values = hasFunction ? shading.evalFunction(components) : components;
        if (values.length < colorSpace.getNumberOfComponents())
        {
            throw new IOException("Missing mesh color components");
        }
        if (colorSpace == PDDeviceGray.INSTANCE)
        {
            int gray = channel(values[0]);
            return Color.rgb(gray, gray, gray);
        }
        float[] rgb = colorSpace.toRGB(values);
        return Color.rgb(channel(rgb[0]), channel(rgb[1]), channel(rgb[2]));
    }

    private static int channel(float value)
    {
        return Math.max(0, Math.min(255, Math.round(value * 255)));
    }
}
