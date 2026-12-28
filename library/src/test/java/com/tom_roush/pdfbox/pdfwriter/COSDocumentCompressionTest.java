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
package com.tom_roush.pdfbox.pdfwriter;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission;
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;
import com.tom_roush.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * This test attempts to save different documents compressed, without causing errors, it also checks, whether the PDF is
 * readable after compression and whether some central contents are still contained after compression. Output files are
 * created in "target/test-output/compression/" source files are placed in "src/test/resources/pdfbox/input/compression/".
 *
 * @author Christian Appl
 */
public class COSDocumentCompressionTest
{
    private static final File INDIR = new File("src/test/resources/pdfbox/input/compression/");
    private static final File OUTDIR = new File("target/test-output/compression/");

    @BeforeClass
    public static void init()
    {
        OUTDIR.mkdirs();
    }

    /**
     * Compress a document, that contains acroform fields and touch the expected fields.
     *
     * @throws IOException Shall be thrown, when compressing the document failed.
     */
    @Test
    public void testCompressAcroformDoc() throws IOException
    {
        File source = new File(INDIR, "acroform.pdf");
        File target = new File(OUTDIR, "acroform.pdf");

        try (PDDocument document = Loader.loadPDF(source))
        {
            document.save(target);
        }

        try (PDDocument document = Loader.loadPDF(target))
        {
            assertEquals("The number of pages should not have changed, during compression.",
                    1, document.getNumberOfPages());
            PDPage page = document.getPage(0);
            List<PDAnnotation> annotations = page.getAnnotations();
            assertEquals("The number of annotations should not have changed", 13, annotations.size());
            assertEquals("The 1. annotation should have been a text field.",
                    "TextField", annotations.get(0).getCOSObject().getNameAsString(COSName.T));
            assertEquals("The 2. annotation should have been a button.",
                    "Button", annotations.get(1).getCOSObject().getNameAsString(COSName.T));
            assertEquals("The 3. annotation should have been a checkbox.",
                    "CheckBox1", annotations.get(2).getCOSObject().getNameAsString(COSName.T));
            assertEquals("The 4. annotation should have been a checkbox.",
                    "CheckBox2", annotations.get(3).getCOSObject().getNameAsString(COSName.T));
            assertEquals("The 5. annotation should have been a multiline textfield.",
                    "TextFieldMultiLine",
                    annotations.get(4).getCOSObject().getNameAsString(COSName.T));
            assertEquals("The 6. annotation should have been a multiline textfield.",
                    "TextFieldMultiLineRT",
                    annotations.get(5).getCOSObject().getNameAsString(COSName.T));
            assertNotNull("The 7. annotation should have had a parent entry.",
                    annotations.get(6).getCOSObject().getItem(COSName.PARENT));
            assertEquals("The 7. annotation's parent should have been a GroupOption.",
                    "GroupOption",
                    annotations.get(6).getCOSObject().getCOSDictionary(COSName.PARENT)
                            .getNameAsString(COSName.T));
            assertNotNull("The 8. annotation should have had a parent entry.",
                    annotations.get(7).getCOSObject().getItem(COSName.PARENT));
            assertEquals("The 8. annotation's parent should have been a GroupOption.",
                    "GroupOption",
                    annotations.get(7).getCOSObject().getCOSDictionary(COSName.PARENT)
                            .getNameAsString(COSName.T));
            assertEquals("The 9. annotation should have been a ListBox.",
                    "ListBox", annotations.get(8).getCOSObject().getNameAsString(COSName.T));
            assertEquals("The 10. annotation should have been a ListBox Multiselect.",
                    "ListBoxMultiSelect",
                    annotations.get(9).getCOSObject().getNameAsString(COSName.T));
            assertEquals("The 11. annotation should have been a ComboBox.",
                    "ComboBox", annotations.get(10).getCOSObject().getNameAsString(COSName.T));
            assertEquals("The 12. annotation should have been a EditableComboBox.",
                    "ComboBoxEditable",
                    annotations.get(11).getCOSObject().getNameAsString(COSName.T));
            assertEquals("The 13. annotation should have been a Signature.",
                    "Signature", annotations.get(12).getCOSObject().getNameAsString(COSName.T));
        }
    }

    /**
     * Compress a document, that contains an attachment and touch the expected attachment.
     *
     * @throws IOException Shall be thrown, when compressing the document failed.
     */
    @Test
    public void testCompressAttachmentsDoc() throws IOException
    {
        File source = new File(INDIR, "attachment.pdf");
        File target = new File(OUTDIR, "attachment.pdf");

        try (PDDocument document = Loader.loadPDF(source))
        {
            document.save(target);
        }

        try (PDDocument document = Loader.loadPDF(target))
        {
            assertEquals("The number of pages should not have changed, during compression.",
                    2, document.getNumberOfPages());
            Map<String, PDComplexFileSpecification> embeddedFiles = document.getDocumentCatalog()
                    .getNames().getEmbeddedFiles().getNames();
            assertEquals("The document should have contained an attachment", 1, embeddedFiles.size());
            PDComplexFileSpecification attachment;
            assertNotNull("The document should have contained 'A4Unicode.pdf'.",
                    (attachment = embeddedFiles.get("A4Unicode.pdf")));
            assertEquals("The attachments length is not as expected.", 14997, attachment.getEmbeddedFile().getLength());
        }
    }

    /**
     * Compress and encrypt the given document, without causing an exception to be thrown.
     *
     * @throws IOException Shall be thrown, when compressing/encrypting the document failed.
     */
    @Test
    public void testCompressEncryptedDoc() throws IOException
    {
        File source = new File(INDIR, "unencrypted.pdf");
        File target = new File(OUTDIR, "encrypted.pdf");

        try (PDDocument document = Loader.loadPDF(source, "user"))
        {
            document.protect(
                    new StandardProtectionPolicy("owner", "user", new AccessPermission(0)));
            document.save(target);
        }

        try (PDDocument document = Loader.loadPDF(target, "user"))
        {
            // If this didn't fail, the encryption dictionary should be present and working.
            assertEquals(2, document.getNumberOfPages());
        }
    }

    /**
     * Adds a page to an existing document, compresses it and touches the resulting page content stream.
     *
     * @throws IOException Shall be thrown, if compressing the document failed.
     */
    @Test
    public void testAlteredDoc() throws IOException
    {
        File source = new File(INDIR, "unencrypted.pdf");
        File target = new File(OUTDIR, "altered.pdf");

        try (PDDocument document = Loader.loadPDF(source))
        {
            PDPage page = new PDPage(new PDRectangle(100, 100));
            document.addPage(page);

            try (PDPageContentStream contentStream = new PDPageContentStream(document, page))
            {
                contentStream.beginText();
                contentStream.newLineAtOffset(20, 80);
                contentStream.setFont(new PDType1Font(FontName.HELVETICA), 12);
                contentStream.showText("Test");
                contentStream.endText();
            }

            document.save(target);
        }

        try (PDDocument document = Loader.loadPDF(target))
        {
            assertEquals("The number of pages should not have changed, during compression.",
                    3, document.getNumberOfPages());
            PDPage page = document.getPage(2);
            assertEquals("The stream length of the new page is not as expected.",
                    43, page.getContentStreams().next().getLength());
        }
    }

    /**
     * Check that the bug from PDFBOX-5927 is fixed. This one caused a dictionary key to be written
     * as an indirect object in an object stream.
     *
     * @throws IOException
     */
    @Test
    public void testPDFBox5927() throws IOException
    {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        File input = new File("target/pdfs", "PDFBOX-5927.pdf");
        org.junit.Assume.assumeTrue(input.isFile());
        try (PDDocument doc = Loader.loadPDF(input))
        {
            doc.save(baos);
        }
        try (PDDocument doc = Loader.loadPDF(baos.toByteArray()))
        {
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();
            PDCheckBox cb = (PDCheckBox) acroForm.getField("chkPrivacy1");
            assertTrue(cb.isChecked());
        }
    }
}
