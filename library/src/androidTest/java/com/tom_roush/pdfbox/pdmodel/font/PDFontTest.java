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

package com.tom_roush.pdfbox.pdmodel.font;

import android.content.Context;
import android.graphics.Path;
import android.graphics.RectF;
import androidx.test.platform.app.InstrumentationRegistry;
import com.tom_roush.fontbox.ttf.TTFParser;
import com.tom_roush.fontbox.ttf.TrueTypeCollection;
import com.tom_roush.fontbox.ttf.TrueTypeFont;
import com.tom_roush.fontbox.util.autodetect.FontFileFinder;
import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.android.PDFBoxConfig;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.android.TestResourceGenerator;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.io.IOUtils;
import com.tom_roush.pdfbox.io.RandomAccessReadBuffer;
import com.tom_roush.pdfbox.io.RandomAccessReadBufferedFile;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.font.encoding.WinAnsiEncoding;
import com.tom_roush.pdfbox.rendering.PDFRenderer;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assume.assumeTrue;

/**
 *
 * @author adam
 * @author Tilman Hausherr
 */
public class PDFontTest
{
    private File IN_DIR;
    private File OUT_DIR;
    private Context testContext;

    @Before
    public void setUp() throws Exception
    {
        testContext = InstrumentationRegistry.getInstrumentation().getContext();
        PDFBoxResourceLoader.init(testContext);
        IN_DIR = new File(testContext.getCacheDir(), "fonts");
        IN_DIR.mkdirs();
        OUT_DIR = new File(testContext.getCacheDir(), "pdfbox-test-output");
        OUT_DIR.mkdirs();
    }

    /**
     * Test of the error reported in PDFBOX-988
     *
     * @throws IOException
     * @throws URISyntaxException
     */
    @Test
    public void testPDFBox988() throws IOException, URISyntaxException
    {
        PDDocument doc = null;
        try
        {
            File pdf = new File(testContext.getCacheDir(), "F001u_3_7j.pdf");
            OutputStream os = new FileOutputStream(pdf);
            IOUtils.copy(testContext.getAssets().open("pdfbox/com/tom_roush/pdfbox/pdmodel/font/F001u_3_7j.pdf"), os);
            os.close();

            doc = Loader.loadPDF(pdf);
            PDFRenderer renderer = new PDFRenderer(doc);
            renderer.renderImage(0);
            // the allegation is that renderImage() will crash the JVM or hang
        }
        finally
        {
            if (doc != null)
            {
                doc.close();
            }
        }
    }

    /**
     * PDFBOX-3826: Test ability to reuse a TrueTypeFont created from a file or a stream for several
     * PDFs to avoid parsing it over and over again. Also check that full or partial embedding is
     * done, and do render and text extraction.
     *
     * @throws IOException
     * @throws URISyntaxException
     */
    @Test
    public void testPDFBox3826() throws IOException, URISyntaxException
    {
        File fontFile = new File(testContext.getCacheDir(), "F001u_3_7j.pdf");
        OutputStream os = new FileOutputStream(fontFile);
        IOUtils.copy(testContext.getAssets().open("com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf"), os);
        os.close();

        TrueTypeFont ttf1 = new TTFParser().parse(new RandomAccessReadBufferedFile(fontFile));
        testPDFBox3826checkFonts(testPDFBox3826createDoc(ttf1), fontFile);
        ttf1.close();

        TrueTypeFont ttf2 = new TTFParser().parse(RandomAccessReadBuffer.createBufferFromStream(new FileInputStream(fontFile)));
        testPDFBox3826checkFonts(testPDFBox3826createDoc(ttf2), fontFile);
        ttf2.close();
    }

    /**
     * PDFBOX-4115: Test ability to create PDF with german umlaut glyphs with a type 1 font.
     * Test for everything that went wrong before this was fixed.
     *
     * @throws IOException
     */
    @Test
    public void testPDFBOX4115() throws IOException
    {
        File fontFile = TestResourceGenerator.downloadTestResource(IN_DIR, "n019003l.pfb", "https://issues.apache.org/jira/secure/attachment/12911053/n019003l.pfb");
        assumeTrue(fontFile.exists());

        File outputFile = new File(OUT_DIR, "FontType1.pdf");
        String text = "äöüÄÖÜ";

        PDDocument doc = new PDDocument();

        PDPage page = new PDPage();
        PDPageContentStream contentStream = new PDPageContentStream(doc, page);

        PDType1Font font = new PDType1Font(doc, new FileInputStream(fontFile), WinAnsiEncoding.INSTANCE);

        contentStream.beginText();
        contentStream.setFont(font, 10);
        contentStream.newLineAtOffset(10, 700);
        contentStream.showText(text);
        contentStream.endText();
        contentStream.close();

        doc.addPage(page);

        doc.save(outputFile);
        doc.close();

        doc = Loader.loadPDF(outputFile);

        font = (PDType1Font) doc.getPage(0).getResources().getFont(COSName.getPDFName("F1"));
        Assert.assertEquals(WinAnsiEncoding.INSTANCE, font.getEncoding());

        for (char c : text.toCharArray())
        {
            String name = font.getEncoding().getName(c);
            Assert.assertEquals("dieresis", name.substring(1));
            Assert.assertFalse(font.getPath(name).isEmpty());
        }

        PDFTextStripper stripper = new PDFTextStripper();
        Assert.assertEquals(text, stripper.getText(doc).trim());

        doc.close();
    }

    /**
     * Test whether bug from PDFBOX-4318 is fixed, which had the wrong cache key.
     * @throws java.io.IOException
     */
    @Test
    public void testPDFox4318() throws IOException
    {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        try
        {
            bold.encode("\u0080");
            Assert.fail("should have thrown IllegalArgumentException");
        }
        catch (IllegalArgumentException ex)
        {
        }
        bold.encode("€");
        try
        {
            bold.encode("\u0080");
            Assert.fail("should have thrown IllegalArgumentException");
        }
        catch (IllegalArgumentException ex)
        {
        }
    }

    @Test
    public void testFullEmbeddingTTC() throws IOException
    {
        FontFileFinder fff = new FontFileFinder();
        File collection = null;
        for (URI uri : fff.find())
        {
            if (uri.getPath().endsWith(".ttc"))
            {
                collection = new File(uri);
                break;
            }
        }
        assumeTrue("testFullEmbeddingTTC skipped, no .ttc files available", collection != null);

        List<String> names = new ArrayList<>();
        TrueTypeCollection.processAllFontHeaders(collection, header -> names.add(header.getName()));
        Assert.assertFalse(names.isEmpty());
        try (TrueTypeCollection ttc = new TrueTypeCollection(collection);
             TrueTypeFont ttf = ttc.getFontByName(names.get(0));
             PDDocument document = new PDDocument())
        {
            Assert.assertNotNull(ttf);
            try
            {
                PDType0Font.load(document, ttf, false);
                Assert.fail("Full embedding of a collection must be rejected");
            }
            catch (IOException ex)
            {
                Assert.assertEquals("Full embedding of TrueType font collections not supported", ex.getMessage());
            }
        }
    }

    /**
     * Test using broken Type1C font.
     *
     * @throws IOException
     */
    @Test
    public void testPDFox5048() throws IOException
    {
        File file = TestResourceGenerator.downloadTestResource(IN_DIR, "stringwidth.pdf",
            "https://issues.apache.org/jira/secure/attachment/13017227/stringwidth.pdf");
        assumeTrue(file.exists());
        PDDocument doc = Loader.loadPDF(file);
        PDPage page = doc.getPage(0);
        PDFont font = page.getResources().getFont(COSName.getPDFName("F70"));
        Assert.assertTrue(font.isDamaged());
        Assert.assertEquals(0f, font.getHeight(0), 0);
        Assert.assertEquals(0f, font.getStringWidth("Pa"), 0);
        doc.close();
    }

    private void testPDFBox3826checkFonts(byte[] byteArray, File fontFile) throws IOException
    {
        PDDocument doc = Loader.loadPDF(byteArray);

        PDPage page2 = doc.getPage(0);

        // F1 = type0 subset
        PDType0Font fontF1 = (PDType0Font) page2.getResources().getFont(COSName.getPDFName("F1"));
        Assert.assertTrue(fontF1.getName().contains("+"));
        Assert.assertTrue(fontFile.length() > fontF1.getFontDescriptor().getFontFile2().toByteArray().length);

        // F2 = type0 full embed
        PDType0Font fontF2 = (PDType0Font) page2.getResources().getFont(COSName.getPDFName("F2"));
        Assert.assertFalse(fontF2.getName().contains("+"));
        Assert.assertEquals(fontFile.length(), fontF2.getFontDescriptor().getFontFile2().toByteArray().length);

        // F3 = tt full embed
        PDTrueTypeFont fontF3 = (PDTrueTypeFont) page2.getResources().getFont(COSName.getPDFName("F3"));
        Assert.assertFalse(fontF2.getName().contains("+"));
        Assert.assertEquals(fontFile.length(), fontF3.getFontDescriptor().getFontFile2().toByteArray().length);

        new PDFRenderer(doc).renderImage(0);

        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setLineSeparator("\n");
        String text = stripper.getText(doc);
        Assert.assertEquals("testMultipleFontFileReuse1\ntestMultipleFontFileReuse2\ntestMultipleFontFileReuse3", text.trim());

        doc.close();
    }

    private byte[] testPDFBox3826createDoc(TrueTypeFont ttf) throws IOException
    {
        PDDocument doc = new PDDocument();

        PDPage page = new PDPage();
        doc.addPage(page);

        // type 0 subset embedding
        PDFont font = PDType0Font.load(doc, ttf, true);
        PDPageContentStream cs = new PDPageContentStream(doc, page);

        cs.beginText();
        cs.newLineAtOffset(10, 700);
        cs.setFont(font, 10);
        cs.showText("testMultipleFontFileReuse1");
        cs.endText();

        // type 0 full embedding
        font = PDType0Font.load(doc, ttf, false);

        cs.beginText();
        cs.newLineAtOffset(10, 650);
        cs.setFont(font, 10);
        cs.showText("testMultipleFontFileReuse2");
        cs.endText();

        // tt full embedding but only WinAnsiEncoding
        font = PDTrueTypeFont.load(doc, ttf, WinAnsiEncoding.INSTANCE);

        cs.beginText();
        cs.newLineAtOffset(10, 600);
        cs.setFont(font, 10);
        cs.showText("testMultipleFontFileReuse3");
        cs.endText();

        cs.close();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        doc.save(baos);
        doc.close();
        return baos.toByteArray();
    }

    /**
     * Check that font can be deleted after usage.
     *
     * @throws IOException
     */
    @Test
    public void testDeleteFont() throws IOException
    {
        File tempFontFile = new File(OUT_DIR, "LiberationSans-Regular.ttf");
        File tempPdfFile = new File(OUT_DIR, "testDeleteFont.pdf");
        String text = "Test PDFBOX-4823";

        InputStream is = testContext.getAssets().open("com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf");

        OutputStream os = new FileOutputStream(tempFontFile);
        IOUtils.copy(is, os);
        is.close();
        os.close();

        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        PDPageContentStream cs = new PDPageContentStream(doc, page);
        PDFont font1 = PDType0Font.load(doc, tempFontFile);
        cs.beginText();
        cs.setFont(font1, 50);
        cs.newLineAtOffset(50, 700);
        cs.showText(text);
        cs.endText();
        cs.close();
        doc.save(tempPdfFile);
        doc.close();

        Assert.assertTrue(tempFontFile.delete());

        doc = Loader.loadPDF(tempPdfFile);
        PDFTextStripper stripper = new PDFTextStripper();
        String extractedText = stripper.getText(doc);
        Assert.assertEquals(text, extractedText.trim());
        doc.close();

        Assert.assertTrue(tempPdfFile.delete());
    }

    /**
     * PDFBOX-5115: U+00AD (soft hyphen) should work with WinAnsiEncoding.
     */
    @Test
    public void testSoftHyphen() throws IOException
    {
        String text = "- \u00AD";
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        PDFont font1 = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        PDFont font2 = PDType0Font.load(doc, testContext.getAssets().open(
            "com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf"));

        Assert.assertEquals(font1.getStringWidth("-"), font1.getStringWidth("\u00AD"), 0);
        Assert.assertEquals(font2.getStringWidth("-"), font2.getStringWidth("\u00AD"), 0);

        PDPageContentStream cs = new PDPageContentStream(doc, page);
        cs.beginText();
        cs.newLineAtOffset(100, 500);
        cs.setFont(font1, 10);
        cs.showText(text);
        cs.newLineAtOffset(0, 100);
        cs.setFont(font2, 10);
        cs.showText(text);
        cs.endText();
        cs.close();
        doc.save(baos);
        doc.close();

        doc = Loader.loadPDF(baos.toByteArray());
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setLineSeparator("\n");
        String extractedText = stripper.getText(doc);
        Assert.assertEquals(text + "\n" + text, extractedText.trim());
        doc.close();
    }

    /**
     * Test font with an unusual cmap table combination (0, 3).
     *
     * @throws IOException
     */
    @Test
    public void testPDFBox5484() throws IOException
    {
        File fontFile = TestResourceGenerator.downloadTestResource(IN_DIR, "PDFBOX-5484.ttf", "https://issues.apache.org/jira/secure/attachment/13047577/PDFBOX-5484.ttf");
        assumeTrue(fontFile.exists());

        TrueTypeFont ttf = new TTFParser().parse(new RandomAccessReadBufferedFile(fontFile));
        PDDocument doc = new PDDocument();
        PDTrueTypeFont tr = PDTrueTypeFont.load(doc, ttf, WinAnsiEncoding.INSTANCE);
        Path path1 = tr.getPath("oslash");
        Path path2 = tr.getPath(248);
        Assert.assertFalse(path2.isEmpty()); // not empty

        RectF area1 = new RectF();
        path1.computeBounds(area1, true);
        RectF area2 = new RectF();
        path2.computeBounds(area2, true);

        Assert.assertTrue(area1.equals(area2)); // assertEquals does not test equals()
        doc.close();
    }

    @Test
    public void testNormalizedGlyphPaths() throws IOException
    {
        String resource = "com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
        try (TrueTypeFont ttf = new TTFParser().parse(RandomAccessReadBuffer.createBufferFromStream(testContext.getAssets().open(resource)));
             PDDocument doc = new PDDocument())
        {
            float scale = 1000f / ttf.getUnitsPerEm();
            PDTrueTypeFont simple = PDTrueTypeFont.load(doc, ttf, WinAnsiEncoding.INSTANCE);
            checkNormalizedGlyph(simple, 'A', scale);

            PDType0Font composite = PDType0Font.load(doc, ttf, true);
            int code = composite.readCode(new ByteArrayInputStream(composite.encode("A")));
            checkNormalizedGlyph(composite, code, scale);
        }
    }

    private static void checkNormalizedGlyph(PDVectorFont font, int code, float scale) throws IOException
    {
        Assert.assertTrue(font.hasGlyph(code));
        RectF raw = new RectF();
        font.getPath(code).computeBounds(raw, true);
        Assert.assertFalse(raw.isEmpty());

        RectF bounds = new RectF();
        for (int i = 0; i < 2; ++i)
        {
            // PDFBOX-5567: normalizing twice must not scale the cached glyph a second time.
            font.getNormalizedPath(code).computeBounds(bounds, true);
            Assert.assertEquals(raw.width() * scale, bounds.width(), 0.01f);
            Assert.assertEquals(raw.height() * scale, bounds.height(), 0.01f);
        }
        font.getPath(code).computeBounds(bounds, true);
        Assert.assertEquals(raw, bounds);
    }

    @Test
    public void testStandard14Glyphs() throws IOException
    {
        Standard14Fonts.FontName name = Standard14Fonts.FontName.HELVETICA;
        PDType1Font font = new PDType1Font(name);
        Assert.assertTrue(font.hasGlyph('A'));
        Assert.assertFalse(font.getNormalizedPath('A').isEmpty());
        Assert.assertFalse(Standard14Fonts.getGlyphPath(name, "A").isEmpty());
        Assert.assertTrue(Standard14Fonts.getGlyphPath(name, ".notdef").isEmpty());
    }

    @Test
    public void testTimesSystemSerif() throws IOException
    {
        assumeTrue(new File("/system/fonts/NotoSerif-Regular.ttf").isFile());
        PDFBoxConfig.FontLoadLevel previous = PDFBoxConfig.getFontLoadLevel();
        try
        {
            PDFBoxConfig.setFontLoadLevel(PDFBoxConfig.FontLoadLevel.MINIMUM);
            PDType1Font times = new PDType1Font(Standard14Fonts.FontName.TIMES_ROMAN);
            String name = times.getFontBoxFont().getName();
            Assert.assertTrue(name, name.startsWith("NotoSerif"));
            Assert.assertFalse(times.getNormalizedPath('A').isEmpty());
            Assert.assertEquals(722, times.getWidth('A'), 0);
            PDFBoxConfig.setFontLoadLevel(PDFBoxConfig.FontLoadLevel.NONE);
            PDType1Font disabled = new PDType1Font(Standard14Fonts.FontName.TIMES_ROMAN);
            Assert.assertFalse(disabled.getFontBoxFont().getName().startsWith("NotoSerif"));
        }
        finally
        {
            PDFBoxConfig.setFontLoadLevel(previous);
        }
    }

    @Test
    public void testMissingCjkGlyphs() throws IOException
    {
        PDFBoxConfig.FontLoadLevel previous = PDFBoxConfig.getFontLoadLevel();
        try
        {
            checkCjkGlyph("UniJIS-UTF16-H", "Japan1", COSName.CID_FONT_TYPE0, '日');
            checkCjkGlyph("UniGB-UTF16-H", "GB1", COSName.CID_FONT_TYPE2, '中');
            checkCjkGlyph("UniCNS-UTF16-H", "CNS1", COSName.CID_FONT_TYPE0, '華');
            checkCjkGlyph("UniKS-UTF16-H", "Korea1", COSName.CID_FONT_TYPE2, '한');
        }
        finally
        {
            PDFBoxConfig.setFontLoadLevel(previous);
        }
    }

    private void checkCjkGlyph(String encoding, String ordering, COSName subtype, char code)
            throws IOException
    {
        PDFBoxConfig.setFontLoadLevel(PDFBoxConfig.FontLoadLevel.MINIMUM);
        COSDictionary descendant = new COSDictionary();
        descendant.setItem(COSName.SUBTYPE, subtype);
        descendant.setName(COSName.BASE_FONT, "MissingCJK");
        descendant.setItem(COSName.CIDSYSTEMINFO, new PDCIDSystemInfo("Adobe", ordering, 0));
        COSArray descendants = new COSArray();
        descendants.add(descendant);
        COSDictionary dictionary = new COSDictionary();
        dictionary.setItem(COSName.TYPE, COSName.FONT);
        dictionary.setItem(COSName.SUBTYPE, COSName.TYPE0);
        dictionary.setName(COSName.BASE_FONT, "MissingCJK");
        dictionary.setName(COSName.ENCODING, encoding);
        dictionary.setItem(COSName.DESCENDANT_FONTS, descendants);

        PDType0Font font = new PDType0Font(dictionary);
        Assert.assertEquals(String.valueOf(code), font.toUnicode(code));
        Assert.assertTrue(encoding, font.hasGlyph(code));
        Assert.assertFalse(font.getPath(code).isEmpty());
        RectF bounds = new RectF();
        font.getNormalizedPath(code).computeBounds(bounds, true);
        float height = bounds.height() * font.getFontMatrix().getScaleY();
        Assert.assertTrue(encoding, height > 0.5f && height < 1.2f);
        Assert.assertTrue(bounds.bottom > -bounds.top);
        Assert.assertTrue(font.getWidthFromFont(code) > 0);
        Assert.assertEquals(1000, font.getWidth(code), 0);

        PDFBoxConfig.setFontLoadLevel(PDFBoxConfig.FontLoadLevel.NONE);
        Assert.assertFalse(font.hasGlyph(code));
        Assert.assertEquals(1000, font.getWidth(code), 0);
    }
}
