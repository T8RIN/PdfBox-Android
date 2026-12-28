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
package com.tom_roush.pdfbox.pdmodel.interactive.annotation.handlers;

import com.tom_roush.pdfbox.contentstream.operator.Operator;
import com.tom_roush.pdfbox.contentstream.operator.OperatorName;
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationCircle;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderEffectDictionary;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary;

import org.junit.Test;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CloudyBorderTest
{
    @Test
    public void testCloudyEllipse() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDAnnotationCircle circle = createCircle(document, 180, 98);
            PDAppearanceStream appearance = circle.getNormalAppearanceStream();
            List<Object> tokens = new PDFStreamParser(appearance).parse();

            // Coordinates and curve count from the PDFBox 3.0.8 desktop appearance.
            assertEquals(102, Collections.frequency(tokens, Operator.getOperator(OperatorName.CURVE_TO)));
            assertTrue(tokens.contains(Operator.getOperator(OperatorName.CLOSE_PATH)));
            PDRectangle box = appearance.getBBox();
            assertEquals(31.234f, box.getLowerLeftX(), 0.001f);
            assertEquals(22.920f, box.getLowerLeftY(), 0.001f);
            assertEquals(228.766f, box.getUpperRightX(), 0.001f);
            assertEquals(139.080f, box.getUpperRightY(), 0.001f);
        }
    }

    @Test
    public void testSmallEllipseFallsBackToPlainOutline() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDAnnotationCircle circle = createCircle(document, 2, 2);
            List<Object> tokens = new PDFStreamParser(circle.getNormalAppearanceStream()).parse();
            assertEquals(4, Collections.frequency(tokens, Operator.getOperator(OperatorName.CURVE_TO)));
            assertEquals(4, circle.getRectangle().getWidth(), 0);
            assertEquals(4, circle.getRectangle().getHeight(), 0);
        }
    }

    private PDAnnotationCircle createCircle(PDDocument document, float width, float height)
    {
        PDAnnotationCircle circle = new PDAnnotationCircle();
        circle.setRectangle(new PDRectangle(40, 32, width, height));
        circle.setColor(new PDColor(new float[] { 1, 0, 0 }, PDDeviceRGB.INSTANCE));
        PDBorderStyleDictionary border = new PDBorderStyleDictionary();
        border.setWidth(2);
        circle.setBorderStyle(border);
        PDBorderEffectDictionary effect = new PDBorderEffectDictionary();
        effect.setStyle(PDBorderEffectDictionary.STYLE_CLOUDY);
        effect.setIntensity(1.5f);
        circle.setBorderEffect(effect);
        circle.constructAppearances(document);
        return circle;
    }
}
