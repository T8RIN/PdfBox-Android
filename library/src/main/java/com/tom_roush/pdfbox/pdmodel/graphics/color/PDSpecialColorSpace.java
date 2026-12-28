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

import com.tom_roush.pdfbox.cos.COSBase;

/**
 * Special colour spaces add features or properties to an underlying colour space.
 *
 * @author John Hewson
 */
public abstract class PDSpecialColorSpace extends PDColorSpace
{
   @Override
   public COSBase getCOSObject()
   {
      return array;
   }

   @Override
   public Bitmap toRGBImage(Bitmap raster) throws IOException
   {
      int components = getNumberOfComponents();
      if (components < 1 || components > 4)
      {
         throw new IOException("Cannot represent " + components + " components in a bitmap");
      }
      int width = raster.getWidth();
      int height = raster.getHeight();
      Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
      int[] row = new int[width];
      float[] values = new float[components];
      float scale = this instanceof PDIndexed ? 1f : 1f / 255;
      for (int y = 0; y < height; y++)
      {
         raster.getPixels(row, 0, width, 0, y, width, 1);
         for (int x = 0; x < width; x++)
         {
            int color = row[x];
            values[0] = (raster.getConfig() == Bitmap.Config.ALPHA_8 ?
                Color.alpha(color) : Color.red(color)) * scale;
            if (components > 1)
            {
               values[1] = Color.green(color) * scale;
            }
            if (components > 2)
            {
               values[2] = Color.blue(color) * scale;
            }
            if (components > 3)
            {
               values[3] = Color.alpha(color) * scale;
            }
            float[] rgb = toRGB(values);
            row[x] = Color.rgb(Math.round(rgb[0] * 255), Math.round(rgb[1] * 255),
                Math.round(rgb[2] * 255));
         }
         image.setPixels(row, 0, width, 0, y, width, 1);
      }
      return image;
   }
}
