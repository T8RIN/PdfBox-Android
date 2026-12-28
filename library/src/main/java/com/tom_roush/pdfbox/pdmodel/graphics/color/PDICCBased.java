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

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSBase;
import com.tom_roush.pdfbox.cos.COSFloat;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSObject;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDResources;
import com.tom_roush.pdfbox.pdmodel.ResourceCache;
import com.tom_roush.pdfbox.pdmodel.common.PDRange;
import com.tom_roush.pdfbox.pdmodel.common.PDStream;

/**
 * ICCBased color spaces are based on a cross-platform color profile as defined by the
 * International Color Consortium (ICC).
 *
 * @author Ben Litchfield
 * @author John Hewson
 */
public final class PDICCBased extends PDCIEBasedColorSpace
{
   private final PDStream stream;
   private int numberOfComponents = -1;
   private PDColorSpace alternateColorSpace;
   private PDColor initialColor;
   private ICCProfile profile;

   /**
    * Creates a new ICC color space with an empty stream.
    * @param doc the document to store the ICC data
    */
   public PDICCBased(PDDocument doc)
   {
      array = new COSArray();
      array.add(COSName.ICCBASED);
      stream = new PDStream(doc);
      array.add(stream);
   }

   private PDICCBased(COSArray iccArray) throws IOException
   {
      checkArray(iccArray);
      array = iccArray;
      stream = new PDStream((COSStream) iccArray.getObject(1));
      if (getNumberOfComponents() == 1 || numberOfComponents == 3 || numberOfComponents == 4)
      {
         try (InputStream input = stream.createInputStream())
         {
            profile = ICCProfile.read(input, numberOfComponents);
         }
         catch (IOException ignored)
         {
            // Invalid or unsupported profiles fall back to /Alternate.
         }
      }
      if (profile != null)
      {
         float[] initial = new float[numberOfComponents];
         for (int i = 0; i < initial.length; i++)
         {
            initial[i] = Math.max(0, getRangeForComponent(i).getMin());
         }
         initialColor = new PDColor(initial, this);
         return;
      }
      alternateColorSpace = getAlternateColorSpace();
      if (alternateColorSpace.getNumberOfComponents() != getNumberOfComponents())
      {
         throw new IOException("ICCBased color space has incompatible alternate color space");
      }
      initialColor = alternateColorSpace.getInitialColor();
   }

   /**
    * Creates a new ICC color space using the PDF array, optionally using a resource cache.
    *
    * @param iccArray the ICC stream object.
    * @param resources resources to use as cache, or null for no caching.
    * @return an ICC color space.
    * @throws IOException if there is an error reading the ICC profile or if the parameter is
    * invalid.
    */
   public static PDICCBased create(COSArray iccArray, PDResources resources) throws IOException
   {
      checkArray(iccArray);
      COSBase base = iccArray.get(1);
      ResourceCache cache = resources == null ? null : resources.getResourceCache();
      if (base instanceof COSObject && cache != null)
      {
         COSObject indirect = (COSObject) base;
         PDColorSpace space = cache.getColorSpace(indirect);
         if (space instanceof PDICCBased)
         {
            return (PDICCBased) space;
         }
         PDICCBased newSpace = new PDICCBased(iccArray);
         cache.put(indirect, newSpace);
         return newSpace;
      }
      return new PDICCBased(iccArray);
   }

   private static void checkArray(COSArray iccArray) throws IOException
   {
      if (iccArray.size() < 2)
      {
         throw new IOException("ICCBased colorspace array must have two elements");
      }
      if (!(iccArray.getObject(1) instanceof COSStream))
      {
         throw new IOException("ICCBased colorspace array must have a stream as second element");
      }
   }

   @Override
   public String getName()
   {
      return COSName.ICCBASED.getName();
   }

   /**
    * Get the underlying ICC profile stream.
    * @return the underlying ICC profile stream
    */
   public PDStream getPDStream()
   {
      return stream;
   }

   @Override
   public float[] toRGB(float[] value) throws IOException
   {
      return profile == null ? alternateColorSpace.toRGB(value) : profile.toRGB(value);
   }

   @Override
   public Bitmap toRGBImage(Bitmap raster) throws IOException
   {
      return profile == null ? alternateColorSpace.toRGBImage(raster) : super.toRGBImage(raster);
   }

   @Override
   public int getNumberOfComponents()
   {
      if (numberOfComponents < 0)
      {
         numberOfComponents = stream.getCOSObject().getInt(COSName.N);
      }
      return numberOfComponents;
   }

   @Override
   public float[] getDefaultDecode(int bitsPerComponent)
   {
      if (profile == null)
      {
         return alternateColorSpace.getDefaultDecode(bitsPerComponent);
      }
      float[] decode = new float[getNumberOfComponents() * 2];
      for (int i = 1; i < decode.length; i += 2)
      {
         decode[i] = 1;
      }
      return decode;
   }

   @Override
   public PDColor getInitialColor()
   {
      return initialColor;
   }

   /**
    * Returns a list of alternate color spaces for non-conforming readers.
    * WARNING: Do not use the information in a conforming reader.
    * @return A list of alternateColorSpace color spaces.
    * @throws IOException If there is an error getting the alternateColorSpace color spaces.
    */
   public PDColorSpace getAlternateColorSpace() throws IOException
   {
      COSBase alternate = stream.getCOSObject().getDictionaryObject(COSName.ALTERNATE);
      COSArray alternateArray;
      if(alternate == null)
      {
         alternateArray = new COSArray();
         int numComponents = getNumberOfComponents();
         COSName csName;
         switch (numComponents)
         {
            case 1:
               csName = COSName.DEVICEGRAY;
               break;
            case 3:
               csName = COSName.DEVICERGB;
               break;
            case 4:
               csName = COSName.DEVICECMYK;
               break;
            default:
               throw new IOException("Unknown color space number of components:" + numComponents);
         }
         alternateArray.add(csName);
      }
      else
      {
         if(alternate instanceof COSArray)
         {
            alternateArray = (COSArray)alternate;
         }
         else if(alternate instanceof COSName)
         {
            alternateArray = new COSArray();
            alternateArray.add(alternate);
         }
         else
         {
            throw new IOException("Error: expected COSArray or COSName and not " +
                alternate.getClass().getName());
         }
      }
      return PDColorSpace.create(alternateArray);
   }

   public boolean isSRGB()
   {
      return profile != null && profile.isSRGB();
   }

   /** Standard ICC color space type numbers used by PDFBox. */
   public int getColorSpaceType()
   {
      switch (getNumberOfComponents())
      {
         case 1: return 6; // TYPE_GRAY
         case 3: return 5; // TYPE_RGB
         case 4: return 9; // TYPE_CMYK
         default: return -1;
      }
   }

   public PDRange getRangeForComponent(int n)
   {
      COSArray rangeArray = stream.getCOSObject().getCOSArray(COSName.RANGE);
      if (rangeArray == null || rangeArray.size() < getNumberOfComponents() * 2)
      {
         return new PDRange(); // 0..1
      }
      return new PDRange(rangeArray, n);
   }

   public void setAlternateColorSpaces(List<PDColorSpace> list)
   {
      COSArray altArray = null;
      if(list != null)
      {
         altArray = new COSArray(list);
      }
      stream.getCOSObject().setItem(COSName.ALTERNATE, altArray);
   }

   /**
    * Sets the range for this color space.
    * @param range the new range for the component
    * @param n the component to set the range for
    */
   public void setRangeForComponent(PDRange range, int n)
   {
      COSArray rangeArray = stream.getCOSObject().getCOSArray(COSName.RANGE);
      if (rangeArray == null)
      {
         rangeArray = new COSArray();
         stream.getCOSObject().setItem(COSName.RANGE, rangeArray);
      }
      // extend range array with default values if needed
      while (rangeArray.size() < (n + 1) * 2)
      {
         rangeArray.add(COSFloat.ZERO);
         rangeArray.add(COSFloat.ONE);
      }
      rangeArray.set(n*2, new COSFloat(range.getMin()));
      rangeArray.set(n*2+1, new COSFloat(range.getMax()));
   }

   /**
    * Returns the metadata stream for this object, or null if there is no metadata stream.
    * @return the metadata stream, or null if there is none
    */
   public COSStream getMetadata()
   {
      return stream.getCOSObject().getCOSStream(COSName.METADATA);
   }

   /**
    * Sets the metadata stream that is associated with this color space.
    * @param metadata the new metadata stream
    */
   public void setMetadata(COSStream metadata)
   {
      stream.getCOSObject().setItem(COSName.METADATA, metadata);
   }

   @Override
   public String toString()
   {
      return getName() + "{numberOfComponents: " + getNumberOfComponents() + "}";
   }
}
