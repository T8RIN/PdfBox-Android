package com.tom_roush.pdfbox.rendering;

import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDFormContentStream;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.PDResources;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.graphics.blend.BlendMode;
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDTransparencyGroup;
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory;
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import com.tom_roush.pdfbox.util.Matrix;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TransparencyRenderingTest
{
    @Before
    public void setUp()
    {
        PDFBoxResourceLoader.init(InstrumentationRegistry.getInstrumentation().getContext());
    }

    @Test
    public void groupOpacityIsAppliedOnceAtTheOverlap() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = page(document);
            PDTransparencyGroup group = group(document);
            try (PDFormContentStream stream = new PDFormContentStream(group))
            {
                stream.setNonStrokingColor(1f, 0f, 0f);
                stream.addRect(0, 0, 32, 32);
                stream.fill();
                stream.addRect(16, 0, 32, 32);
                stream.fill();
            }
            PDExtendedGraphicsState state = new PDExtendedGraphicsState();
            state.setNonStrokingAlphaConstant(0.5f);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.setGraphicsStateParameters(state);
                stream.drawForm(group);
            }
            Bitmap pixels = render(document, ImageType.ARGB);
            assertEquals(Color.argb(128, 255, 0, 0), pixels.getPixel(8, 16));
            assertEquals(pixels.getPixel(8, 16), pixels.getPixel(24, 16));
            assertEquals(Color.TRANSPARENT, pixels.getPixel(56, 16));
        }
    }

    @Test
    public void alphaMaskKeepsItsOriginalTransformAcrossPathsAndImages() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = page(document);
            PDTransparencyGroup group = group(document);
            try (PDFormContentStream stream = new PDFormContentStream(group))
            {
                stream.addRect(0, 0, 32, 32);
                stream.fill();
            }
            Bitmap blue = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
            blue.eraseColor(Color.BLUE);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.saveGraphicsState();
                stream.transform(Matrix.getTranslateInstance(16, 0));
                stream.setGraphicsStateParameters(mask(group, COSName.ALPHA, new COSDictionary()));
                stream.transform(Matrix.getTranslateInstance(-16, 0));
                stream.setNonStrokingColor(1f, 0f, 0f);
                stream.addRect(0, 0, 64, 16);
                stream.fill();
                stream.drawImage(LosslessFactory.createFromImage(document, blue), 0, 16, 64, 16);
                stream.restoreGraphicsState();
                stream.setNonStrokingColor(0f, 1f, 0f);
                stream.addRect(52, 0, 12, 32);
                stream.fill();
            }
            Bitmap pixels = render(document, ImageType.RGB);
            assertEquals(Color.WHITE, pixels.getPixel(8, 24));
            assertEquals(Color.WHITE, pixels.getPixel(8, 8));
            assertEquals(Color.RED, pixels.getPixel(40, 24));
            assertEquals(Color.BLUE, pixels.getPixel(40, 8));
            assertEquals(Color.GREEN, pixels.getPixel(56, 8));
        }
    }

    @Test
    public void luminosityUsesBackdropAndTransferFunction() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = page(document);
            PDTransparencyGroup group = group(document);
            try (PDFormContentStream stream = new PDFormContentStream(group))
            {
                stream.setNonStrokingColor(0f);
                stream.addRect(0, 0, 32, 32);
                stream.fill();
            }
            COSDictionary inverse = new COSDictionary();
            inverse.setInt(COSName.FUNCTION_TYPE, 2);
            inverse.setItem(COSName.DOMAIN, values(0, 1));
            inverse.setItem(COSName.C0, values(1));
            inverse.setItem(COSName.C1, values(0));
            inverse.setInt(COSName.N, 1);
            COSDictionary parameters = new COSDictionary();
            parameters.setItem(COSName.TR, inverse);
            parameters.setItem(COSName.BC, values(1, 1, 1));
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.setGraphicsStateParameters(mask(group, COSName.LUMINOSITY, parameters));
                stream.setNonStrokingColor(0f, 0f, 1f);
                stream.addRect(0, 0, 64, 32);
                stream.fill();
            }
            Bitmap pixels = render(document, ImageType.ARGB);
            assertEquals(Color.BLUE, pixels.getPixel(16, 16));
            assertEquals(Color.TRANSPARENT, pixels.getPixel(48, 16));
        }
    }

    @Test
    public void multiplyDoesNotLeakIntoTheNextPaint() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = page(document);
            PDExtendedGraphicsState state = new PDExtendedGraphicsState();
            state.setBlendMode(BlendMode.MULTIPLY);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.setNonStrokingColor(0f, 1f, 1f);
                stream.addRect(0, 0, 64, 32);
                stream.fill();
                stream.saveGraphicsState();
                stream.setGraphicsStateParameters(state);
                stream.setNonStrokingColor(1f, 0f, 0f);
                stream.addRect(0, 0, 32, 32);
                stream.fill();
                stream.restoreGraphicsState();
                stream.setNonStrokingColor(1f, 0f, 0f);
                stream.addRect(32, 0, 32, 32);
                stream.fill();
            }
            Bitmap pixels = render(document, ImageType.RGB);
            assertEquals(Color.BLACK, pixels.getPixel(16, 16));
            assertEquals(Color.RED, pixels.getPixel(48, 16));
        }
    }

    @Test
    public void grayscaleAndBinaryAreOpaque() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = page(document);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.setNonStrokingColor(1f, 0f, 0f);
                stream.addRect(0, 0, 32, 32);
                stream.fill();
            }
            PDFRenderer renderer = new PDFRenderer(document);
            Bitmap gray = renderer.renderImage(0, 1, ImageType.GRAY);
            Bitmap binary = renderer.renderImage(0, 1, ImageType.BINARY);
            assertEquals(Color.rgb(76, 76, 76), gray.getPixel(16, 16));
            assertEquals(Color.WHITE, gray.getPixel(48, 16));
            assertEquals(Color.BLACK, binary.getPixel(16, 16));
            assertEquals(Color.WHITE, binary.getPixel(48, 16));
        }
    }

    private static PDPage page(PDDocument document)
    {
        PDPage page = new PDPage(new PDRectangle(64, 32));
        document.addPage(page);
        return page;
    }

    private static PDTransparencyGroup group(PDDocument document)
    {
        PDTransparencyGroup group = new PDTransparencyGroup(document);
        group.setResources(new PDResources());
        group.setBBox(new PDRectangle(64, 32));
        COSDictionary attributes = new COSDictionary();
        attributes.setItem(COSName.S, COSName.TRANSPARENCY);
        attributes.setBoolean(COSName.I, true);
        attributes.setItem(COSName.CS, COSName.DEVICERGB);
        group.getCOSObject().setItem(COSName.GROUP, attributes);
        return group;
    }

    private static COSArray values(float... numbers)
    {
        COSArray array = new COSArray();
        array.setFloatArray(numbers);
        return array;
    }

    private static PDExtendedGraphicsState mask(PDTransparencyGroup group, COSName subtype,
        COSDictionary parameters)
    {
        parameters.setItem(COSName.S, subtype);
        parameters.setItem(COSName.G, group);
        PDExtendedGraphicsState state = new PDExtendedGraphicsState();
        state.getCOSObject().setItem(COSName.SMASK, parameters);
        return state;
    }

    private static Bitmap render(PDDocument document, ImageType type) throws IOException
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        document.save(bytes);
        try (PDDocument saved = Loader.loadPDF(bytes.toByteArray()))
        {
            return new PDFRenderer(saved).renderImage(0, 1, type);
        }
    }
}
