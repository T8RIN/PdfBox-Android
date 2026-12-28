package com.tom_roush.pdfbox.printing;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.print.PageRange;
import android.print.PrintAttributes;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject;
import com.tom_roush.pdfbox.rendering.PDFRenderer;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

public class PDFPrintingTest
{
    private Context context;

    @Before
    public void setUp()
    {
        context = InstrumentationRegistry.getInstrumentation().getContext();
        PDFBoxResourceLoader.init(context);
    }

    @Test
    public void printableCentersAndRestoresTheCallersCanvas() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            addPage(document, 32, 16, Color.RED);
            PDFPrintable printable = new PDFPrintable(document);
            Bitmap pixels = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(pixels);
            canvas.translate(8, 4);
            canvas.clipRect(0, 0, 64, 48);
            Matrix matrix = canvas.getMatrix();
            Rect clip = canvas.getClipBounds();
            Rect content = new Rect(12, 12, 52, 32);
            assertEquals(PDFPrintable.NO_SUCH_PAGE, printable.print(canvas, content, 1));
            assertEquals(PDFPrintable.PAGE_EXISTS, printable.print(canvas, content, 0));
            assertEquals(matrix, canvas.getMatrix());
            assertEquals(clip, canvas.getClipBounds());
            assertEquals(Color.TRANSPARENT, pixels.getPixel(21, 17));
            assertEquals(Color.RED, pixels.getPixel(25, 19));
            assertEquals(Color.TRANSPARENT, pixels.getPixel(57, 35));
        }
    }

    @Test
    public void rasterizedPageScalesToFitAndKeepsItsAspectRatio() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            addPage(document, 20, 10, Color.BLUE);
            PDFPrintable printable = new PDFPrintable(document, Scaling.SCALE_TO_FIT, false, 144);
            Bitmap pixels = Bitmap.createBitmap(60, 60, Bitmap.Config.ARGB_8888);
            printable.print(new Canvas(pixels), new Rect(0, 0, 60, 60), 0);
            assertEquals(Color.TRANSPARENT, pixels.getPixel(30, 10));
            assertEquals(Color.BLUE, pixels.getPixel(3, 30));
            assertEquals(Color.BLUE, pixels.getPixel(57, 30));
            assertEquals(Color.TRANSPARENT, pixels.getPixel(30, 50));
        }
    }

    @Test
    public void pageFormatRotatesTheCropBoxAroundTheMediaBox() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(200, 100));
            page.setCropBox(new PDRectangle(10, 5, 60, 50));
            page.setRotation(90);
            document.addPage(page);
            PDFPageable pageable = new PDFPageable(document);
            assertEquals(1, pageable.getNumberOfPages());
            PdfDocument.PageInfo info = pageable.getPageFormat(0);
            assertEquals(100, info.getPageWidth());
            assertEquals(200, info.getPageHeight());
            assertEquals(new Rect(5, 10, 55, 70), info.getContentRect());
            PDFPageable landscape = new PDFPageable(document, Orientation.LANDSCAPE);
            assertEquals(200, landscape.getPageFormat(0).getPageWidth());
            assertNotNull(landscape.createPrintDocumentAdapter(context, "page.pdf"));
        }
    }

    @Test
    public void selectedPagesKeepOrderMarginsAndVectorContent() throws IOException
    {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            addPage(document, 140, 60, Color.RED);
            addPage(document, 140, 60, Color.GREEN);
            addPage(document, 140, 60, Color.BLUE);
            PDFPageable pageable = new PDFPageable(document);
            PageRange[] ranges = { new PageRange(2, 4), new PageRange(0, 0), new PageRange(2, 2) };
            PageRange[] written = pageable.writeTo(context, paper(), ranges, data, new CancellationSignal());
            assertArrayEquals(new PageRange[] { new PageRange(0, 0), new PageRange(2, 2) }, written);
        }
        try (PDDocument printed = Loader.loadPDF(data.toByteArray()))
        {
            assertEquals(2, printed.getNumberOfPages());
            PDFRenderer renderer = new PDFRenderer(printed);
            for (int i = 0; i < 2; i++)
            {
                PDPage page = printed.getPage(i);
                for (COSName name : page.getResources().getXObjectNames())
                {
                    assertFalse(page.getResources().getXObject(name) instanceof PDImageXObject);
                }
                Bitmap bitmap = renderer.renderImage(i);
                assertEquals(144, bitmap.getWidth());
                assertEquals(72, bitmap.getHeight());
                assertEquals(Color.WHITE, bitmap.getPixel(4, 36));
                assertEquals(i == 0 ? Color.RED : Color.BLUE, bitmap.getPixel(10, 36));
                assertEquals(Color.WHITE, bitmap.getPixel(140, 36));
            }
        }
    }

    @Test
    public void cancellationLeavesTheSourceOpenAndDestinationEmpty() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            addPage(document, 100, 50, Color.BLUE);
            PDFPageable pageable = new PDFPageable(document);
            CancellationSignal signal = new CancellationSignal();
            signal.cancel();
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            try
            {
                pageable.writeTo(context, paper(), new PageRange[] { PageRange.ALL_PAGES }, data, signal);
                fail("Expected cancelled print");
            }
            catch (OperationCanceledException expected)
            {
                assertEquals(0, data.size());
                assertEquals(1, document.getNumberOfPages());
            }
        }
    }

    private PrintAttributes paper()
    {
        return new PrintAttributes.Builder()
            .setMediaSize(new PrintAttributes.MediaSize("test", "Test", 2000, 1000))
            .setMinMargins(new PrintAttributes.Margins(125, 125, 125, 125))
            .setResolution(new PrintAttributes.Resolution("test", "Test", 144, 144))
            .build();
    }

    private void addPage(PDDocument document, float width, float height, int color) throws IOException
    {
        PDPage page = new PDPage(new PDRectangle(width, height));
        document.addPage(page);
        try (PDPageContentStream stream = new PDPageContentStream(document, page))
        {
            stream.setNonStrokingColor(Color.red(color) / 255f, Color.green(color) / 255f,
                Color.blue(color) / 255f);
            stream.addRect(0, 0, width, height);
            stream.fill();
        }
    }
}
