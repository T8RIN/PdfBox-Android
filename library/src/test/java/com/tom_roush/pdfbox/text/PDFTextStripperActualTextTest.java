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
package com.tom_roush.pdfbox.text;

import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.io.OutputStream;

import com.tom_roush.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDResources;
import com.tom_roush.pdfbox.pdmodel.common.PDStream;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PDFTextStripperActualTextTest
{
    @Test
    public void nestedSpansPreserveLigatures() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            addPage(document, "(re) Tj /Span << /ActualText (fl) >> BDC /Span BMC " +
                "/Span << /MCID 1 >> BDC (XX) Tj EMC EMC EMC (ect) Tj");
            assertEquals("reflect", new PDFTextStripper().getText(document).trim());
        }
    }

    @Test
    public void unterminatedSpanEndsAtPageBoundary() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            addPage(document, "/Span << /ActualText (first) >> BDC (X) Tj");
            addPage(document, "(second) Tj");
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setPageEnd("|");
            assertEquals("first|second|", stripper.getText(document));
        }
    }

    private void addPage(PDDocument document, String text) throws IOException
    {
        PDPage page = new PDPage();
        PDResources resources = new PDResources();
        resources.put(COSName.getPDFName("F1"), new PDType1Font(FontName.HELVETICA));
        page.setResources(resources);
        PDStream stream = new PDStream(document);
        try (OutputStream output = stream.createOutputStream())
        {
            output.write(("BT /F1 12 Tf 50 700 Td " + text + " ET").getBytes(StandardCharsets.US_ASCII));
        }
        page.setContents(stream);
        document.addPage(page);
    }
}
