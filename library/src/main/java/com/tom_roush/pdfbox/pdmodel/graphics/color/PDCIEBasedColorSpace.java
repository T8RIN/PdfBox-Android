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

import android.graphics.Bitmap;
import android.graphics.Color;

import java.io.IOException;

/**
 * CIE-based colour spaces specify colours in a way that is independent of the characteristics
 * of any particular output device. They are based on an international standard for colour
 * specification created by the Commission Internationale de l'Éclairage (CIE).
 *
 * @author John Hewson
 */
public abstract class PDCIEBasedColorSpace extends PDColorSpace
{
    //
    // WARNING: this method is performance sensitive, modify with care!
    //
    @Override
    public Bitmap toRGBImage(Bitmap raster) throws IOException
    {
        int width = raster.getWidth();
        int height = raster.getHeight();
        Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        float[] decode = getDefaultDecode(8);
        float[] values = new float[getNumberOfComponents()];
        int[] row = new int[width];
        for (int y = 0; y < height; y++)
        {
            raster.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++)
            {
                for (int i = 0; i < values.length; i++)
                {
                    int channel = (row[x] >> (16 - 8 * i)) & 255;
                    values[i] = decode[i * 2] + (decode[i * 2 + 1] - decode[i * 2]) * channel / 255f;
                }
                float[] rgb = toRGB(values);
                row[x] = Color.rgb(Math.round(255 * rgb[0]), Math.round(255 * rgb[1]),
                    Math.round(255 * rgb[2]));
            }
            image.setPixels(row, 0, width, 0, y, width, 1);
        }
        return image;
    }

    @Override
    public String toString()
    {
        return getName();
    }
}
