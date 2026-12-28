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
package com.tom_roush.pdfbox.pdmodel.interactive.form;

import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceEntry;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class PDButtonAppearanceTest
{
    @Test
    public void preservesOriginalAppearanceNameAfterSave() throws IOException
    {
        // PDFBOX-4076, PDFBOX-6178: same text, different PDF names.
        PDFStreamParser parser = new PDFStreamParser("/Caf#E9 /Caf#C3#A9".getBytes(StandardCharsets.US_ASCII));
        COSName latin1 = (COSName) parser.parseNextToken();
        COSName utf8 = (COSName) parser.parseNextToken();
        assertEquals(utf8.getName(), latin1.getName());
        assertNotEquals(utf8, latin1);

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            PDCheckBox field = createCheckBox(document, latin1);
            field.setValue("Café");
            document.save(output);
        }
        try (PDDocument document = Loader.loadPDF(output.toByteArray()))
        {
            PDAcroForm form = document.getDocumentCatalog().getAcroForm(null);
            PDCheckBox field = (PDCheckBox) form.getField("choice");
            assertTrue(field.isChecked());
            assertEquals(latin1, field.getCOSObject().getCOSName(COSName.V));
            assertEquals(latin1, field.getWidgets().get(0).getAppearanceState());
        }
    }

    @Test
    public void ignoresEmptyExportValue() throws IOException
    {
        // PDFBOX-6207
        try (PDDocument document = new PDDocument())
        {
            PDCheckBox field = createCheckBox(document, COSName.YES);
            field.getCOSObject().setString(COSName.OPT, "");
            field.check();
            assertTrue(field.isChecked());
            assertEquals(COSName.YES, field.getWidgets().get(0).getAppearanceState());
        }
    }

    private PDCheckBox createCheckBox(PDDocument document, COSName onValue) throws IOException
    {
        PDAcroForm form = new PDAcroForm(document);
        document.getDocumentCatalog().setAcroForm(form);
        PDCheckBox field = new PDCheckBox(form);
        field.setPartialName("choice");
        form.getFields().add(field);

        COSDictionary states = new COSDictionary();
        states.setItem(COSName.Off, new PDAppearanceStream(document));
        states.setItem(onValue, new PDAppearanceStream(document));
        PDAppearanceDictionary appearance = new PDAppearanceDictionary();
        appearance.setNormalAppearance(new PDAppearanceEntry(states));
        field.getWidgets().get(0).setAppearance(appearance);

        PDPage page = new PDPage();
        document.addPage(page);
        page.getAnnotations().add(field.getWidgets().get(0));
        return field;
    }
}
