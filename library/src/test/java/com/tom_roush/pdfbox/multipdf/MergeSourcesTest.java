package com.tom_roush.pdfbox.multipdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.atomic.AtomicInteger;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.io.RandomAccessReadBuffer;
import com.tom_roush.pdfbox.io.ScratchFile;
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility.DocumentMergeMode;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.common.PDStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class MergeSourcesTest
{
    @Rule
    public final TemporaryFolder cache = new TemporaryFolder();

    @Test
    public void mergerUsesRequestedCacheAndClosesSources() throws IOException
    {
        byte[] first = pdf(' ');
        byte[] second = pdf('\n');
        for (DocumentMergeMode mode : DocumentMergeMode.values())
        {
            PDFMergerUtility merger = new PDFMergerUtility();
            merger.setDocumentMergeMode(mode);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            merger.setDestinationStream(output);
            RandomAccessReadBuffer input = new RandomAccessReadBuffer(first);
            merger.addSource(input);
            merger.addSource(new RandomAccessReadBuffer(second));
            assertFalse(input.isClosed());
            AtomicInteger created = new AtomicInteger();
            merger.mergeDocuments(() -> {
                created.incrementAndGet();
                return new ScratchFile(cache.getRoot());
            });
            assertEquals(3, created.get());
            assertTrue(input.isClosed());
            assertEquals(0, cache.getRoot().list().length);
            try (PDDocument merged = Loader.loadPDF(output.toByteArray()))
            {
                assertEquals(2, merged.getNumberOfPages());
                try (InputStream one = merged.getPage(0).getContents();
                     InputStream two = merged.getPage(1).getContents())
                {
                    assertEquals(' ', one.read());
                    assertEquals('\n', two.read());
                }
            }
        }
    }

    @Test
    public void invalidSourceReleasesScratchFilesAndStopsBeforeNextStream() throws IOException
    {
        byte[] valid = pdf(' ');
        for (DocumentMergeMode mode : DocumentMergeMode.values())
        {
            PDFMergerUtility merger = new PDFMergerUtility();
            merger.setDocumentMergeMode(mode);
            merger.setDestinationStream(new ByteArrayOutputStream());
            RandomAccessReadBuffer last = new RandomAccessReadBuffer(valid);
            merger.addSource(new RandomAccessReadBuffer(valid));
            merger.addSource(new RandomAccessReadBuffer(new byte[128]));
            merger.addSource(last);
            MemoryUsageSetting memory = MemoryUsageSetting.setupTempFileOnly().setTempDir(cache.getRoot());
            assertThrows(IOException.class, () -> merger.mergeDocuments(memory.streamCache));
            assertEquals(0, last.getPosition());
            last.close();
            assertEquals(0, cache.getRoot().list().length);
        }
    }

    private byte[] pdf(int marker) throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage();
            document.addPage(page);
            PDStream contents = new PDStream(document);
            try (OutputStream stream = contents.createOutputStream())
            {
                stream.write(marker);
            }
            page.setContents(contents);
            document.save(output);
        }
        return output.toByteArray();
    }
}
