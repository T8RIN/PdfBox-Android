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
package com.tom_roush.pdfbox.pdmodel;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import com.tom_roush.pdfbox.io.IOUtils;
import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSInteger;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSNull;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission;
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException;
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font;
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class DocumentEditingTest
{
    @Rule
    public final TemporaryFolder scratch = new TemporaryFolder();

    @Test
    public void unlockingAndCroppingPreserveTheTextLayer() throws IOException
    {
        String text = "Страница 1";
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage();
            document.addPage(page);
            PDType0Font font = PDType0Font.load(document, getClass().getResourceAsStream(
                "/com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf"));
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.beginText();
                stream.setRenderingMode(RenderingMode.NEITHER);
                stream.setFont(font, 12);
                stream.newLineAtOffset(40, 600);
                stream.showText(text);
                stream.endText();
            }
            StandardProtectionPolicy policy = new StandardProtectionPolicy(
                "owner", "reader", new AccessPermission());
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            document.save(encrypted);
        }

        byte[] input = encrypted.toByteArray();
        MemoryUsageSetting memory = MemoryUsageSetting.setupTempFileOnly().setTempDir(scratch.getRoot());
        assertThrows(InvalidPasswordException.class,
            () -> Loader.loadPDF(IOUtils.createBuffer(new ByteArrayInputStream(input), memory.streamCache), "wrong", memory.streamCache));
        assertEquals(0, scratch.getRoot().list().length);

        ByteArrayOutputStream edited = new ByteArrayOutputStream();
        try (PDDocument document = Loader.loadPDF(IOUtils.createBuffer(new ByteArrayInputStream(input), memory.streamCache), "reader", memory.streamCache))
        {
            assertTrue(document.isEncrypted());
            assertTrue(scratch.getRoot().list().length > 0);
            document.getPage(0).setCropBox(new PDRectangle(20, 30, 400, 620));
            document.getDocumentInformation().setTitle(text);
            document.setAllSecurityToBeRemoved(true);
            document.save(edited);
        }
        assertEquals(0, scratch.getRoot().list().length);

        try (PDDocument document = Loader.loadPDF(edited.toByteArray()))
        {
            assertFalse(document.isEncrypted());
            assertEquals(text, document.getDocumentInformation().getTitle());
            assertEquals(400, document.getPage(0).getCropBox().getWidth(), 0);
            assertEquals(text, new PDFTextStripper().getText(document).trim());
        }
    }

    @Test
    public void importPageSkipsMalformedAnnotation() throws IOException
    {
        // PDFBOX-6206
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument source = new PDDocument(); PDDocument target = new PDDocument())
        {
            PDPage page = new PDPage();
            source.addPage(page);
            source.getPages().getCOSObject().setInt(COSName.ROTATE, 90);
            PDAnnotationText note = new PDAnnotationText();
            note.setContents("Keep this note");
            COSArray annotations = new COSArray();
            annotations.add(COSInteger.ONE);
            annotations.add(note);
            page.getCOSObject().setItem(COSName.ANNOTS, annotations);

            PDPage imported = target.importPage(page);
            imported.setAnnotations(page.getAnnotations());
            target.save(output);
        }
        try (PDDocument document = Loader.loadPDF(output.toByteArray()))
        {
            PDPage page = document.getPage(0);
            assertEquals(90, page.getRotation());
            assertEquals(1, page.getAnnotations().size());
            assertEquals("Keep this note", page.getAnnotations().get(0).getContents());
        }
    }

    @Test
    public void nullPageDoesNotShiftFollowingPages()
    {
        PDPageTree pages = new PDPageTree();
        pages.add(new PDPage());
        PDPage last = new PDPage();
        pages.add(last);
        pages.getCOSObject().getCOSArray(COSName.KIDS).set(0, COSNull.NULL);

        assertFalse(pages.get(0).hasContents());
        assertSame(last.getCOSObject(), pages.get(1).getCOSObject());
    }

    @Test
    public void inheritedAttributesStopAtCyclicParent()
    {
        COSDictionary parent = new PDPageTree().getCOSObject();
        parent.setItem(COSName.PARENT, parent);
        parent.setInt(COSName.ROTATE, 90);
        PDPage page = new PDPage();
        page.getCOSObject().setItem(COSName.PARENT, parent);

        assertEquals(90, page.getRotation());
        assertNull(page.getResources());
    }
}
