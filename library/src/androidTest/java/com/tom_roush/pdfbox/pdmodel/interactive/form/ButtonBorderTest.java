package com.tom_roush.pdfbox.pdmodel.interactive.form;

import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary;
import com.tom_roush.pdfbox.rendering.PDFRenderer;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class ButtonBorderTest
{
    @Before
    public void setUp()
    {
        PDFBoxResourceLoader.init(InstrumentationRegistry.getInstrumentation().getContext());
    }

    @Test
    public void missingAppearanceDrawsOnlyTheBorderWithoutChangingFormData() throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(80, 64));
            document.addPage(page);
            PDAcroForm form = new PDAcroForm(document);
            document.getDocumentCatalog().setAcroForm(form);
            PDCheckBox button = new PDCheckBox(form);
            button.setPartialName("choice");
            button.getCOSObject().setName(COSName.V, "1");
            form.getFields().add(button);
            PDAnnotationWidget first = widget(page, 40);
            PDAnnotationWidget second = widget(page, 8);
            button.setWidgets(Arrays.asList(first, second));
            COSDictionary mk = new COSDictionary();
            mk.setItem(COSName.BC, COSArray.ofCOSIntegers(Arrays.asList(1, 0, 0)));
            second.getCOSObject().setItem(COSName.MK, mk);
            document.save(output);
        }

        try (PDDocument document = Loader.loadPDF(output.toByteArray()))
        {
            Bitmap image = new PDFRenderer(document).renderImage(0, 2);
            assertEquals(Color.BLACK, image.getPixel(16, 32));
            assertEquals(Color.RED, image.getPixel(16, 96));
            assertEquals(Color.WHITE, image.getPixel(80, 32));
            assertEquals(Color.WHITE, image.getPixel(80, 96));
            assertEquals(Color.WHITE, image.getPixel(15, 32));
            image.recycle();
            output.reset();
            document.save(output);
        }
        try (PDDocument saved = Loader.loadPDF(output.toByteArray()))
        {
            PDField field = saved.getDocumentCatalog().getAcroForm(null).getField("choice");
            assertEquals("1", field.getCOSObject().getNameAsString(COSName.V));
            for (PDAnnotationWidget widget : field.getWidgets())
            {
                assertEquals(COSName.OFF, widget.getAppearanceState());
                assertNull(widget.getAppearance());
            }
        }
    }

    @Test
    public void explicitAppearancesAndInvisibleBordersArePreserved() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage();
            document.addPage(page);
            PDAnnotationWidget widget = widget(page, 10);
            widget.getCOSObject().setItem(COSName.FT, COSName.TX);
            assertNoBorder(document, widget);
            widget.getCOSObject().setItem(COSName.FT, COSName.BTN);
            widget.setHidden(true);
            assertNoBorder(document, widget);
            widget.setHidden(false);
            widget.setBorder(COSArray.ofCOSIntegers(Arrays.asList(0, 0, 0)));
            assertNoBorder(document, widget);
            widget.setBorder(null);
            PDBorderStyleDictionary style = new PDBorderStyleDictionary();
            style.setWidth(0);
            widget.setBorderStyle(style);
            assertNoBorder(document, widget);
            widget.setBorderStyle(null);
            widget.setRectangle(new PDRectangle(0, 0));
            assertNoBorder(document, widget);
            widget.setRectangle(new PDRectangle(32, 16));
            PDAppearanceStream original = new PDAppearanceStream(document);
            PDAppearanceDictionary appearances = new PDAppearanceDictionary();
            appearances.setNormalAppearance(original);
            widget.setAppearance(appearances);
            widget.constructAppearances(document);
            assertSame(original.getCOSObject(), widget.getNormalAppearanceStream().getCOSObject());
        }
    }

    private void assertNoBorder(PDDocument document, PDAnnotationWidget widget)
    {
        widget.constructAppearances(document);
        assertNull(widget.getNormalAppearanceStream());
    }

    private PDAnnotationWidget widget(PDPage page, float y) throws IOException
    {
        PDAnnotationWidget widget = new PDAnnotationWidget();
        widget.setRectangle(new PDRectangle(8, y, 64, 16));
        widget.setAppearanceState(COSName.OFF);
        widget.setPage(page);
        page.getAnnotations().add(widget);
        return widget;
    }
}
