package com.tom_roush.pdfbox.rendering;

import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.test.platform.app.InstrumentationRegistry;

import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

import com.tom_roush.harmony.awt.geom.AffineTransform;
import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.common.PDStream;
import com.tom_roush.pdfbox.pdmodel.common.function.PDFunction;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.pattern.PDShadingPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShading;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShadingType1;
import com.tom_roush.pdfbox.util.Matrix;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ShadingRenderingTest
{
    @Before
    public void setUp()
    {
        PDFBoxResourceLoader.init(InstrumentationRegistry.getInstrumentation().getContext());
    }

    @Test
    public void functionShadingUsesBothMatricesAndRespectsClip() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(100, 80));
            document.addPage(page);
            COSStream function = new PDStream(document).getCOSObject();
            function.setInt(COSName.FUNCTION_TYPE, 4);
            function.setItem(COSName.DOMAIN, array(0, 1, 0, 1));
            function.setItem(COSName.RANGE, array(0, 1, 0, 1, 0, 1));
            try (OutputStream output = function.createOutputStream())
            {
                // The two inputs are red and green. Push zero for blue.
                output.write("{ 0 }".getBytes(StandardCharsets.US_ASCII));
            }
            PDShadingType1 shading = new PDShadingType1(new COSDictionary());
            shading.setShadingType(1);
            shading.setColorSpace(PDDeviceRGB.INSTANCE);
            shading.setFunction(PDFunction.create(function));
            shading.setDomain(array(0, 1, 0, 1));
            shading.setMatrix(new AffineTransform(64, 0, 0, 48, 4, 4));
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.addRect(0, 0, 72, 80);
                stream.clip();
                stream.transform(new Matrix(1, 0, 0, 1, 12, 8));
                stream.shadingFill(shading);
            }
            Bitmap bitmap = render(document);
            assertColor(bitmap, 32, 24, 64, 64, 0);
            assertColor(bitmap, 64, 24, 191, 64, 0);
            assertColor(bitmap, 32, 48, 64, 191, 0);
            assertColor(bitmap, 76, 32, 255, 255, 255);
            assertColor(bitmap, 10, 32, 255, 255, 255);
        }
    }

    @Test
    public void freeFormMeshReusesThePreviousEdge() throws IOException
    {
        Bitmap bitmap = renderMesh(4,
            0, 0, 0, 255, 0, 0,
            0, 255, 0, 0, 255, 0,
            0, 0, 255, 0, 0, 255,
            1, 255, 255, 255, 255, 0);
        assertColor(bitmap, 24, 18, 191, 32, 32);
        assertColor(bitmap, 20, 54, 16, 16, 223);
        assertColor(bitmap, 72, 54, 191, 223, 32);
        assertColor(bitmap, 8, 36, 255, 255, 255);
    }

    @Test
    public void packedMeshInterpolatesBeforeApplyingFunction() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            // Each vertex contains a 2-bit flag, 4 bits each for x, y and t, then 2 padding bits.
            PDShading shading = mesh(document, 4, 0x00, 0x00, 0x3c, 0x3c, 0x03, 0xc0);
            COSDictionary dictionary = shading.getCOSObject();
            dictionary.setInt(COSName.BITS_PER_FLAG, 2);
            dictionary.setInt(COSName.BITS_PER_COORDINATE, 4);
            dictionary.setInt(COSName.BITS_PER_COMPONENT, 4);
            dictionary.setItem(COSName.DECODE, array(0, 64, 0, 48, 0, 1));
            COSDictionary function = new COSDictionary();
            function.setInt(COSName.FUNCTION_TYPE, 2);
            function.setInt(COSName.N, 2);
            function.setItem(COSName.DOMAIN, array(0, 1));
            function.setItem(COSName.C0, array(0, 0, 1));
            function.setItem(COSName.C1, array(1, 0, 0));
            shading.setFunction(PDFunction.create(function));
            Bitmap bitmap = renderMesh(document, shading);
            assertColor(bitmap, 32, 24, 16, 0, 239);
            assertColor(bitmap, 48, 24, 64, 0, 191);
            assertColor(bitmap, 64, 48, 255, 255, 255);
        }
    }

    @Test
    public void latticePatternFillsOnlyTheIntersectionOfMeshAndPath() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(100, 80));
            document.addPage(page);
            PDShadingPattern pattern = new PDShadingPattern();
            pattern.setShading(mesh(document, 5,
                0, 0, 0, 0, 0,
                255, 0, 255, 0, 0,
                0, 255, 0, 255, 0,
                255, 255, 255, 255, 0));
            pattern.setMatrix(new AffineTransform(1, 0, 0, 1, 16, 12));
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                COSName name = page.getResources().add(pattern);
                stream.setNonStrokingColor(new PDColor(name, new PDPattern(page.getResources())));
                stream.addRect(28, 0, 64, 80);
                stream.fill();
            }
            Bitmap bitmap = render(document);
            assertColor(bitmap, 32, 24, 64, 64, 0);
            assertColor(bitmap, 64, 48, 191, 191, 0);
            assertColor(bitmap, 20, 30, 255, 255, 255);
            assertColor(bitmap, 84, 30, 255, 255, 255);
        }
    }

    @Test
    public void coonsPatchFollowsTheCurvedTopEdge() throws IOException
    {
        Bitmap bitmap = renderMesh(6, 0,
            0, 0, 85, 0, 170, 0, 255, 0,
            255, 64, 255, 128, 255, 192,
            170, 255, 85, 255, 0, 192,
            0, 128, 0, 64,
            0, 0, 0, 255, 0, 0, 255, 255, 0, 0, 255, 0);
        assertColor(bitmap, 24, 18, 32, 38, 0);
        assertColor(bitmap, 48, 52, 128, 226, 0);
        assertColor(bitmap, 19, 54, 255, 255, 255);
    }

    @Test
    public void tensorPatchUsesTheInteriorControlPoints() throws IOException
    {
        // Moving the four interior points left shifts the patch center from x=48 to x=36.
        Bitmap bitmap = renderMesh(7, 0,
            0, 0, 85, 0, 170, 0, 255, 0,
            255, 85, 255, 170, 255, 255,
            170, 255, 85, 255, 0, 255,
            0, 170, 0, 85,
            0, 85, 85, 85, 85, 170, 0, 170,
            0, 0, 0, 255, 0, 0, 255, 255, 0, 0, 255, 0);
        assertColor(bitmap, 36, 36, 128, 128, 0);
        assertColor(bitmap, 64, 36, 211, 128, 0);
        assertColor(bitmap, 48, 66, 255, 255, 255);
    }

    private Bitmap renderMesh(int type, int... data) throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            return renderMesh(document, mesh(document, type, data));
        }
    }

    private Bitmap renderMesh(PDDocument document, PDShading shading) throws IOException
    {
        PDPage page = new PDPage(new PDRectangle(100, 80));
        document.addPage(page);
        try (PDPageContentStream stream = new PDPageContentStream(document, page))
        {
            stream.transform(new Matrix(1, 0, 0, 1, 16, 12));
            stream.shadingFill(shading);
        }
        return render(document);
    }

    private PDShading mesh(PDDocument document, int type, int... data) throws IOException
    {
        COSStream stream = new PDStream(document).getCOSObject();
        stream.setInt(COSName.SHADING_TYPE, type);
        stream.setItem(COSName.COLORSPACE, COSName.DEVICERGB);
        stream.setInt(COSName.BITS_PER_COORDINATE, 8);
        stream.setInt(COSName.BITS_PER_COMPONENT, 8);
        if (type == 5)
        {
            stream.setInt(COSName.VERTICES_PER_ROW, 2);
        }
        else
        {
            stream.setInt(COSName.BITS_PER_FLAG, 8);
        }
        stream.setItem(COSName.DECODE, array(0, 64, 0, 48, 0, 1, 0, 1, 0, 1));
        try (OutputStream output = stream.createOutputStream(COSName.FLATE_DECODE))
        {
            for (int value : data)
            {
                output.write(value);
            }
        }
        return PDShading.create(stream);
    }

    private Bitmap render(PDDocument document) throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        document.save(output);
        try (PDDocument saved = Loader.loadPDF(output.toByteArray()))
        {
            return new PDFRenderer(saved).renderImage(0);
        }
    }

    private COSArray array(float... values)
    {
        COSArray array = new COSArray();
        array.setFloatArray(values);
        return array;
    }

    private void assertColor(Bitmap bitmap, int x, int y, int red, int green, int blue)
    {
        int pixel = bitmap.getPixel(x, bitmap.getHeight() - y - 1);
        String position = " at (" + x + ", " + y + ")";
        assertEquals("Red" + position, red, Color.red(pixel), 12);
        assertEquals("Green" + position, green, Color.green(pixel), 12);
        assertEquals("Blue" + position, blue, Color.blue(pixel), 12);
    }
}
