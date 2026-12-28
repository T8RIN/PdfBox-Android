package com.tom_roush.pdfbox.rendering;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.IOException;
import java.io.InputStream;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSBoolean;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.PDPatternContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.common.function.PDFunction;
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceCMYK;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDInlineImage;
import com.tom_roush.pdfbox.pdmodel.graphics.pattern.PDShadingPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.pattern.PDTilingPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShadingType2;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShadingType3;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PageDrawerRegressionTest
{
    @Before
    public void setUp()
    {
        PDFBoxResourceLoader.init(InstrumentationRegistry.getInstrumentation().getContext());
    }

    @Test
    public void downscalingRetainsThinLinesInScans() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(4, 2));
            document.addPage(page);
            Bitmap stripes = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888);
            stripes.eraseColor(Color.WHITE);
            for (int y = 0; y < stripes.getHeight(); y++)
            {
                for (int x = 0; x < stripes.getWidth(); x += 4)
                {
                    stripes.setPixel(x, y, Color.BLACK);
                }
            }
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.drawImage(LosslessFactory.createFromImage(document, stripes), 0, 0, 4, 2);
            }
            Bitmap image = new PDFRenderer(document).renderImage(0);
            // Each target pixel covers four black and twelve white columns.
            assertEquals(191, Color.red(image.getPixel(1, 1)), 2);
        }
    }

    @Test
    public void cachedGlyphKeepsItsShapeBetweenDrawsAndPages() throws IOException
    {
        try (PDDocument document = new PDDocument();
             InputStream input = PDFBoxResourceLoader.getStream(
                 "com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf"))
        {
            PDPage page = new PDPage(new PDRectangle(96, 32));
            document.addPage(page);
            PDType0Font font = PDType0Font.load(document, input);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.beginText();
                stream.setFont(font, 24);
                stream.newLineAtOffset(4, 4);
                for (int i = 0; i < 3; i++)
                {
                    stream.showText("H");
                    stream.newLineAtOffset(32, 0);
                }
                stream.endText();
            }
            PDFRenderer renderer = new PDFRenderer(document);
            Bitmap first = renderer.renderImage(0);
            Bitmap second = renderer.renderImage(0);
            assertTrue(first.sameAs(second));
            int drawn = 0;
            for (int y = 0; y < 32; y++)
            {
                for (int x = 0; x < 32; x++)
                {
                    int pixel = first.getPixel(x, y);
                    if (pixel != Color.WHITE)
                    {
                        drawn++;
                    }
                    assertEquals(pixel, first.getPixel(x + 32, y));
                    assertEquals(pixel, first.getPixel(x + 64, y));
                }
            }
            assertTrue(drawn > 0);
        }
    }

    @Test
    public void zeroLengthDashesDoNotReuseThePreviousStroke() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(32, 16));
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.setLineWidth(4);
                stream.moveTo(0, 12);
                stream.lineTo(32, 12);
                stream.stroke();
                stream.setLineDashPattern(new float[] { 0, 0 }, 0);
                stream.moveTo(0, 4);
                stream.lineTo(32, 4);
                stream.stroke();
            }
            Bitmap image = new PDFRenderer(document).renderImage(0);
            assertEquals(Color.BLACK, image.getPixel(16, 4));
            assertEquals(Color.WHITE, image.getPixel(16, 12));
        }
    }

    @Test
    public void inlineStencilUsesNonStrokingColor() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(40, 20));
            document.addPage(page);
            COSDictionary params = new COSDictionary();
            params.setBoolean(COSName.IM, true);
            params.setInt(COSName.W, 2);
            params.setInt(COSName.H, 1);
            PDInlineImage stencil = new PDInlineImage(params, new byte[] { 0x40 }, null);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.setNonStrokingColor(1f, 0f, 0f);
                stream.drawImage(stencil, 0, 0, 40, 20);
            }
            Bitmap bitmap = new PDFRenderer(document).renderImage(0);
            assertEquals(Color.RED, bitmap.getPixel(10, 10));
            assertEquals(Color.WHITE, bitmap.getPixel(30, 10));
        }
    }

    @Test
    public void clipAndCmykFillRespectSavedGraphicsState() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(60, 20));
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.saveGraphicsState();
                stream.addRect(0, 0, 20, 20);
                stream.clip();
                stream.setNonStrokingColor(1f, 0f, 0f, 0f);
                stream.addRect(0, 0, 60, 20);
                stream.fill();
                stream.restoreGraphicsState();
                stream.setNonStrokingColor(0f, 0f, 1f);
                stream.addRect(40, 0, 20, 20);
                stream.fill();
            }
            Bitmap bitmap = new PDFRenderer(document).renderImage(0);
            assertEquals(0xff00aeef, bitmap.getPixel(10, 10));
            assertEquals(Color.WHITE, bitmap.getPixel(30, 10));
            assertEquals(Color.BLUE, bitmap.getPixel(50, 10));
        }
    }

    @Test
    public void axialShadingStopsAtItsEndpoints() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(80, 20));
            document.addPage(page);
            PDShadingType2 axial = new PDShadingType2(new COSDictionary());
            axial.setShadingType(2);
            axial.setCoords(array(20, 0, 60, 0));
            axial.setColorSpace(PDDeviceRGB.INSTANCE);
            axial.setFunction(redToBlue());
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.shadingFill(axial);
            }
            Bitmap bitmap = new PDFRenderer(document).renderImage(0);
            assertEquals(Color.WHITE, bitmap.getPixel(10, 10));
            assertTrue(Color.red(bitmap.getPixel(21, 10)) > 220);
            assertTrue(Color.green(bitmap.getPixel(40, 10)) < 10);
            assertTrue(Color.blue(bitmap.getPixel(58, 10)) > 220);
            assertEquals(Color.WHITE, bitmap.getPixel(70, 10));
        }
    }

    @Test
    public void extendedCmykShadingRendersIntoTranslatedCanvas() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(80, 20));
            document.addPage(page);
            PDShadingType2 axial = new PDShadingType2(new COSDictionary());
            axial.setShadingType(2);
            axial.setCoords(array(20, 0, 60, 0));
            axial.setColorSpace(PDDeviceCMYK.INSTANCE);
            COSArray extend = new COSArray();
            extend.add(COSBoolean.TRUE);
            extend.add(COSBoolean.TRUE);
            axial.setExtend(extend);
            COSDictionary function = new COSDictionary();
            function.setInt(COSName.FUNCTION_TYPE, 2);
            function.setInt(COSName.N, 1);
            function.setItem(COSName.DOMAIN, array(0, 1));
            function.setItem(COSName.C0, array(0.2f, 0.4f, 0, 0));
            function.setItem(COSName.C1, array(0.2f, 1, 0, 0));
            axial.setFunction(PDFunction.create(function));
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.shadingFill(axial);
            }
            Bitmap bitmap = Bitmap.createBitmap(100, 40, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.translate(10, 10);
            int saves = canvas.getSaveCount();
            new PDFRenderer(document).renderPageToGraphics(0, canvas);
            assertEquals(saves, canvas.getSaveCount());
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(2, 20));
            assertEquals(0xffc7a0cb, bitmap.getPixel(20, 20));
            assertEquals(0xffc6178d, bitmap.getPixel(80, 20));
        }
    }

    @Test
    public void radialPatternDoesNotLeakIntoNextFill() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(60, 40));
            document.addPage(page);
            PDShadingType3 radial = new PDShadingType3(new COSDictionary());
            radial.setShadingType(3);
            radial.setCoords(array(20, 20, 0, 20, 20, 20));
            radial.setColorSpace(PDDeviceRGB.INSTANCE);
            radial.setFunction(redToBlue());
            PDShadingPattern pattern = new PDShadingPattern();
            pattern.setShading(radial);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                COSName name = page.getResources().add(pattern);
                stream.setNonStrokingColor(new PDColor(name, new PDPattern(page.getResources())));
                stream.addRect(0, 0, 40, 40);
                stream.fill();
                stream.setNonStrokingColor(0f, 1f, 0f);
                stream.addRect(40, 0, 20, 40);
                stream.fill();
            }
            Bitmap bitmap = new PDFRenderer(document).renderImage(0);
            assertTrue(Color.red(bitmap.getPixel(20, 20)) > 220);
            assertTrue(Color.blue(bitmap.getPixel(20, 20)) < 35);
            assertTrue(Color.blue(bitmap.getPixel(38, 20)) > 220);
            assertEquals(Color.WHITE, bitmap.getPixel(1, 1));
            assertEquals(Color.GREEN, bitmap.getPixel(50, 20));
        }
    }

    @Test
    public void tilingPatternRepeatsItsCell() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(40, 20));
            document.addPage(page);
            PDTilingPattern pattern = new PDTilingPattern();
            pattern.setBBox(new PDRectangle(10, 10));
            pattern.setXStep(10);
            pattern.setYStep(10);
            pattern.setPaintType(PDTilingPattern.PAINT_COLORED);
            pattern.setTilingType(PDTilingPattern.TILING_CONSTANT_SPACING);
            try (PDPatternContentStream tile = new PDPatternContentStream(pattern))
            {
                tile.setNonStrokingColor(0f, 0f, 1f);
                tile.addRect(0, 0, 5, 10);
                tile.fill();
            }
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                COSName name = page.getResources().add(pattern);
                stream.setNonStrokingColor(new PDColor(name, new PDPattern(page.getResources())));
                stream.addRect(0, 0, 40, 20);
                stream.fill();
            }
            Bitmap bitmap = new PDFRenderer(document).renderImage(0);
            for (int x = 0; x < 40; x += 10)
            {
                assertEquals(Color.BLUE, bitmap.getPixel(x + 2, 5));
                assertEquals(Color.WHITE, bitmap.getPixel(x + 7, 15));
            }
        }
    }

    private PDFunction redToBlue() throws IOException
    {
        COSDictionary function = new COSDictionary();
        function.setInt(COSName.FUNCTION_TYPE, 2);
        function.setInt(COSName.N, 1);
        function.setItem(COSName.DOMAIN, array(0, 1));
        function.setItem(COSName.C0, array(1, 0, 0));
        function.setItem(COSName.C1, array(0, 0, 1));
        return PDFunction.create(function);
    }

    private COSArray array(float... values)
    {
        COSArray array = new COSArray();
        array.setFloatArray(values);
        return array;
    }
}
