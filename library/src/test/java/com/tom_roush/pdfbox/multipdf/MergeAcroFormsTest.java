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
package com.tom_roush.pdfbox.multipdf;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.cos.COSBase;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.io.IOUtils;
import com.tom_roush.pdfbox.io.RandomAccessReadBuffer;
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility.AcroFormMergeMode;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDField;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDNonTerminalField;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assume.assumeTrue;

/**
 * Test merging different PDFs with AcroForms.
 *
 *
 */
public class MergeAcroFormsTest
{
    private static final File IN_DIR = new File("src/test/resources/pdfbox/com/tom_roush/pdfbox/multipdf");
    private static final File OUT_DIR = new File("target/test-output/merge/");
    private static final File TARGET_PDF_DIR = new File("target/pdfs");

    @Before
    public void setUp()
    {
        OUT_DIR.mkdirs();
    }

    /*
     * Test LegacyMode merge
     */
    @Test
    public void testLegacyModeMerge() throws IOException
    {
        PDFMergerUtility merger = new PDFMergerUtility();
        File toBeMerged = new File(IN_DIR,"AcroFormForMerge.pdf");
        File pdfOutput = new File(OUT_DIR,"PDFBoxLegacyMerge-SameMerged.pdf");
        merger.setDestinationFileName(pdfOutput.getAbsolutePath());
        merger.addSource(toBeMerged);
        merger.addSource(toBeMerged);
        merger.setAcroFormMergeMode(AcroFormMergeMode.PDFBOX_LEGACY_MODE);
        merger.mergeDocuments(null);

        PDDocument compliantDocument = null;
        PDDocument toBeCompared = null;


        try
        {
            compliantDocument = Loader.loadPDF(new File(IN_DIR,"PDFBoxLegacyMerge-SameMerged.pdf"));
            toBeCompared = Loader.loadPDF(new File(OUT_DIR,"PDFBoxLegacyMerge-SameMerged.pdf"));


            PDAcroForm compliantAcroForm = compliantDocument.getDocumentCatalog().getAcroForm();
            PDAcroForm toBeComparedAcroForm = toBeCompared.getDocumentCatalog().getAcroForm();

            assertEquals("There shall be the same number of root fields",
                compliantAcroForm.getFields().size(),
                toBeComparedAcroForm.getFields().size());

            for (PDField compliantField : compliantAcroForm.getFieldTree())
            {
                assertNotNull("There shall be a field with the same FQN", toBeComparedAcroForm.getField(compliantField.getFullyQualifiedName()));
                PDField toBeComparedField = toBeComparedAcroForm.getField(compliantField.getFullyQualifiedName());
                compareFieldProperties(compliantField, toBeComparedField);
            }

            for (PDField toBeComparedField : toBeComparedAcroForm.getFieldTree())
            {
                assertNotNull("There shall be a field with the same FQN", compliantAcroForm.getField(toBeComparedField.getFullyQualifiedName()));
                PDField compliantField = compliantAcroForm.getField(toBeComparedField.getFullyQualifiedName());
                compareFieldProperties(toBeComparedField, compliantField);
            }
        }
        finally
        {
            IOUtils.closeQuietly(compliantDocument);
            IOUtils.closeQuietly(toBeCompared);
        }
    }

    /*
     * Test Join Field Merge for text fields only and same source documents
     */
    @Test
    public void testJoinFieldsMerge_TextFieldsOnly_SameMerged() throws IOException
    {
        PDFMergerUtility merger = new PDFMergerUtility();
        File toBeMerged = new File(IN_DIR,"AcroFormForMerge-TextFieldsOnly.pdf");
        File pdfOutput = new File(OUT_DIR,"PDFBoxJoinFieldsMerge-TextFieldsOnly-SameMerged.pdf");
        merger.setDestinationFileName(pdfOutput.getAbsolutePath());
        merger.addSource(toBeMerged);
        merger.addSource(toBeMerged);
        merger.setAcroFormMergeMode(AcroFormMergeMode.JOIN_FORM_FIELDS_MODE);
        merger.mergeDocuments(null);

        PDDocument compliantDocument = null;
        PDDocument toBeCompared = null;


        try
        {
            compliantDocument = Loader.loadPDF(new File(IN_DIR,"AcrobatMerge-TextFieldsOnly-SameMerged.pdf"));
            toBeCompared = Loader.loadPDF(new File(OUT_DIR,"PDFBoxJoinFieldsMerge-TextFieldsOnly-SameMerged.pdf"));


            PDAcroForm compliantAcroForm = compliantDocument.getDocumentCatalog().getAcroForm();
            PDAcroForm toBeComparedAcroForm = toBeCompared.getDocumentCatalog().getAcroForm();

            assertEquals("There shall be the same number of root fields",
                compliantAcroForm.getFields().size(),
                toBeComparedAcroForm.getFields().size());

            for (PDField compliantField : compliantAcroForm.getFieldTree())
            {
                assertNotNull("There shall be a field with the same FQN", toBeComparedAcroForm.getField(compliantField.getFullyQualifiedName()));
                PDField toBeComparedField = toBeComparedAcroForm.getField(compliantField.getFullyQualifiedName());
                compareFieldProperties(compliantField, toBeComparedField);
            }

            for (PDField toBeComparedField : toBeComparedAcroForm.getFieldTree())
            {
                assertNotNull("There shall be a field with the same FQN", compliantAcroForm.getField(toBeComparedField.getFullyQualifiedName()));
                PDField compliantField = compliantAcroForm.getField(toBeComparedField.getFullyQualifiedName());
                compareFieldProperties(toBeComparedField, compliantField);
            }
        }
        finally
        {
            IOUtils.closeQuietly(compliantDocument);
            IOUtils.closeQuietly(toBeCompared);
        }
    }


    @Test
    public void joinNestedFieldsKeepsWidgetsOnTheirPages() throws IOException
    {
        byte[] pair = joinForms(customerForm("name"), customerForm("name", "email"));
        try (PDDocument document = Loader.loadPDF(joinForms(pair, pair)))
        {
            PDAcroForm form = document.getDocumentCatalog().getAcroForm(null);
            assertEquals(1, form.getFields().size());
            PDNonTerminalField customer = (PDNonTerminalField) form.getField("customer");
            assertEquals(2, customer.getChildren().size());
            assertWidgets(document, form.getField("customer.name"), 0, 0, 1, 2, 3);
            assertWidgets(document, form.getField("customer.email"), 1, 1, 3);
        }
    }

    private void assertWidgets(PDDocument document, PDField field, int annotation, int... pages)
            throws IOException
    {
        List<PDAnnotationWidget> widgets = field.getWidgets();
        assertEquals(pages.length, widgets.size());
        for (int i = 0; i < pages.length; i++)
        {
            PDPage page = document.getPage(pages[i]);
            COSDictionary widget = widgets.get(i).getCOSObject();
            assertSame(field.getCOSObject(), widget.getCOSDictionary(COSName.PARENT));
            assertSame(page.getCOSObject(), widget.getCOSDictionary(COSName.P));
            assertSame(widget, page.getAnnotations().get(annotation).getCOSObject());
        }
    }

    private byte[] joinForms(byte[] first, byte[] second) throws IOException
    {
        PDFMergerUtility merger = new PDFMergerUtility();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        merger.setDestinationStream(output);
        merger.setAcroFormMergeMode(AcroFormMergeMode.JOIN_FORM_FIELDS_MODE);
        merger.addSource(new RandomAccessReadBuffer(first));
        merger.addSource(new RandomAccessReadBuffer(second));
        merger.mergeDocuments(IOUtils.createTempFileOnlyStreamCache());
        return output.toByteArray();
    }

    private byte[] customerForm(String... names) throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage();
            document.addPage(page);
            PDAcroForm form = new PDAcroForm(document);
            document.getDocumentCatalog().setAcroForm(form);
            PDNonTerminalField customer = new PDNonTerminalField(form);
            customer.setPartialName("customer");
            form.getFields().add(customer);
            List<PDField> children = new ArrayList<>();
            for (String name : names)
            {
                PDTextField field = new PDTextField(form);
                field.setPartialName(name);
                field.getCOSObject().setItem(COSName.PARENT, customer);
                PDAnnotationWidget widget = field.getWidgets().get(0);
                widget.setRectangle(new PDRectangle(10, 20 + 30 * children.size(), 100, 20));
                widget.setPage(page);
                page.getAnnotations().add(widget);
                children.add(field);
            }
            customer.setChildren(children);
            document.save(output);
        }
        return output.toByteArray();
    }

    private void compareFieldProperties(PDField sourceField, PDField toBeComapredField)
    {
        // List of keys for comparison
        // Don't include too complex properties such as AP as this will fail the test because
        // of a stack overflow when
        final String[] keys = {"FT", "T", "TU", "TM", "Ff", "V", "DV", "Opts", "TI", "I", "Rect", "DA", };

        COSDictionary sourceFieldCos = sourceField.getCOSObject();
        COSDictionary toBeComparedCos = toBeComapredField.getCOSObject();

        for (String key : keys)
        {
            COSBase sourceBase = sourceFieldCos.getDictionaryObject(key);
            COSBase toBeComparedBase = toBeComparedCos.getDictionaryObject(key);

            if (sourceBase != null)
            {
                assertEquals("The content of the field properties shall be the same",sourceBase.toString(), toBeComparedBase.toString());
            }
            else
            {
                assertNull("If the source property is null the compared property shall be null too", toBeComparedBase);
            }
        }
    }

    /*
     * PDFBOX-1031 Ensure that after merging the PDFs there is an Annots entry per page.
     */
    @Test
    public void testAnnotsEntry() throws IOException {

        // Merge the PDFs form PDFBOX-1031
        PDFMergerUtility merger = new PDFMergerUtility();
        File f1 = new File(TARGET_PDF_DIR, "PDFBOX-1031-1.pdf");
        assumeTrue(f1.exists());

        File f2 = new File(TARGET_PDF_DIR, "PDFBOX-1031-2.pdf");
        assumeTrue(f2.exists());

        File pdfOutput = new File(OUT_DIR, "PDFBOX-1031.pdf");
        merger.setDestinationFileName(pdfOutput.getAbsolutePath());
        merger.addSource(f1);
        merger.addSource(f2);
        merger.mergeDocuments(null);

        try (PDDocument mergedPDF = Loader.loadPDF(pdfOutput))
        {
            assertEquals("There shall be 2 pages", 2, mergedPDF.getNumberOfPages());

            assertNotNull("There shall be an /Annots entry for the first page", mergedPDF.getPage(0).getCOSObject().getDictionaryObject(COSName.ANNOTS));
            assertEquals("There shall be 1 annotation for the first page", 1, mergedPDF.getPage(0).getAnnotations().size());

            assertNotNull("There shall be an /Annots entry for the second page", mergedPDF.getPage(1).getCOSObject().getDictionaryObject(COSName.ANNOTS));
            assertEquals("There shall be 1 annotation for the second page", 1, mergedPDF.getPage(1).getAnnotations().size());
        }
    }

    /*
     * PDFBOX-1100 Ensure that after merging the PDFs there is an AP and V entry.
     */
    @Test
    public void testAPEntry() throws IOException {

        // Merge the PDFs form PDFBOX-1100
        PDFMergerUtility merger = new PDFMergerUtility();

        File file1 = new File(TARGET_PDF_DIR, "PDFBOX-1100-1.pdf");
        assumeTrue(file1.exists());

        File file2 = new File(TARGET_PDF_DIR, "PDFBOX-1100-2.pdf");
        assumeTrue(file2.exists());
        File pdfOutput = new File(OUT_DIR, "PDFBOX-1100.pdf");
        merger.setDestinationFileName(pdfOutput.getAbsolutePath());
        merger.addSource(file1);
        merger.addSource(file2);
        merger.mergeDocuments(null);

        try (PDDocument mergedPDF = Loader.loadPDF(pdfOutput))
        {
            assertEquals("There shall be 2 pages", 2, mergedPDF.getNumberOfPages());

            PDAcroForm acroForm = mergedPDF.getDocumentCatalog().getAcroForm();

            PDField formField = acroForm.getField("Testfeld");
            assertNotNull("There shall be an /AP entry for the field", formField.getCOSObject().getDictionaryObject(COSName.AP));
            assertNotNull("There shall be a /V entry for the field", formField.getCOSObject().getDictionaryObject(COSName.V));

            formField = acroForm.getField("Testfeld2");
            assertNotNull("There shall be an /AP entry for the field", formField.getCOSObject().getDictionaryObject(COSName.AP));
            assertNotNull("There shall be a /V entry for the field", formField.getCOSObject().getDictionaryObject(COSName.V));
        }
    }
}
