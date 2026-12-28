package com.tom_roush.pdfbox;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Arrays;

import com.tom_roush.pdfbox.io.IOUtils;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.io.RandomAccessRead;
import com.tom_roush.pdfbox.io.RandomAccessReadBuffer;
import com.tom_roush.pdfbox.io.RandomAccessReadBufferedFile;
import com.tom_roush.pdfbox.io.RandomAccessReadMemoryMappedFile;
import com.tom_roush.pdfbox.io.RandomAccessStreamCache.StreamCacheCreateFunction;
import com.tom_roush.pdfbox.io.ScratchFile;
import com.tom_roush.pdfbox.pdfwriter.compress.CompressParameters;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.common.PDStream;
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission;
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException;
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class LoaderTest
{
    @Rule
    public final TemporaryFolder cache = new TemporaryFolder();

    @Test
    public void mixedCacheKeepsLazyPageStreamsIndependent() throws IOException
    {
        byte[] first = new byte[9000];
        byte[] second = new byte[6000];
        Arrays.fill(first, (byte) ' ');
        Arrays.fill(second, (byte) '\n');
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            addPage(document, first);
            addPage(document, second);
            document.save(output);
        }
        MemoryUsageSetting settings = MemoryUsageSetting.setupMixed(4096).setTempDir(cache.getRoot());
        InputStream input = new ByteArrayInputStream(output.toByteArray())
        {
            @Override
            public void close()
            {
                throw new AssertionError("The caller owns the input stream");
            }
        };
        try (PDDocument document = Loader.loadPDF(IOUtils.createBuffer(input, settings.streamCache)))
        {
            assertEquals(1, cache.getRoot().list().length);
            try (InputStream page1 = document.getPage(0).getContents();
                 InputStream page2 = document.getPage(1).getContents())
            {
                assertEquals(' ', page1.read());
                assertArrayEquals(second, IOUtils.toByteArray(page2));
                assertArrayEquals(Arrays.copyOfRange(first, 1, first.length), IOUtils.toByteArray(page1));
            }
            addPage(document, second);
            output.reset();
            document.save(output);
            assertEquals(1, cache.getRoot().list().length);
        }
        assertEquals(0, cache.getRoot().list().length);
        try (PDDocument saved = Loader.loadPDF(output.toByteArray()))
        {
            assertEquals(3, saved.getNumberOfPages());
            assertArrayEquals(first, IOUtils.toByteArray(saved.getPage(0).getContents()));
            assertArrayEquals(second, IOUtils.toByteArray(saved.getPage(2).getContents()));
        }
    }

    @Test
    public void fileBackedDocumentCannotOverwriteItsSource() throws IOException
    {
        File source = createSource();
        File copy = cache.newFile();
        byte[] original = Files.readAllBytes(source.toPath());
        try (PDDocument document = Loader.loadPDF(source))
        {
            document.addPage(new PDPage());
            assertThrows(IOException.class, () -> document.save(source));
            String alias = new File(source.getParentFile(), "./" + source.getName()).getPath();
            assertThrows(IOException.class, () -> document.save(alias, CompressParameters.NO_COMPRESSION));
            assertArrayEquals(original, Files.readAllBytes(source.toPath()));
            document.save(copy);
        }
        try (PDDocument saved = Loader.loadPDF(copy))
        {
            assertEquals(2, saved.getNumberOfPages());
            assertArrayEquals(new byte[9000], IOUtils.toByteArray(saved.getPage(0).getContents()));
        }
        try (PDDocument document = Loader.loadPDF(new RandomAccessReadMemoryMappedFile(source)))
        {
            assertThrows(IOException.class, () -> document.save(source.getPath()));
        }
        assertArrayEquals(original, Files.readAllBytes(source.toPath()));
    }

    @Test
    public void bufferedInputNoLongerNeedsTheOriginalFile() throws IOException
    {
        File source = createSource();
        MemoryUsageSetting memory = MemoryUsageSetting.setupTempFileOnly().setTempDir(cache.getRoot());
        PDDocument loaded;
        try (InputStream input = new FileInputStream(source))
        {
            loaded = Loader.loadPDF(IOUtils.createBuffer(input, memory.streamCache));
        }
        try (PDDocument document = loaded)
        {
            document.addPage(new PDPage());
            document.save(source);
        }
        assertEquals(1, cache.getRoot().list().length);
        assertThrows(IOException.class, () -> loaded.save(source));
        try (PDDocument saved = Loader.loadPDF(source))
        {
            assertEquals(2, saved.getNumberOfPages());
            assertArrayEquals(new byte[9000], IOUtils.toByteArray(saved.getPage(0).getContents()));
        }
    }

    @Test
    public void cacheAndParseFailuresCloseRandomAccessSources() throws IOException
    {
        File source = createSource();
        IOException failure = new IOException("Cannot open scratch file");
        StreamCacheCreateFunction cacheFactory = () -> {
            throw failure;
        };
        RandomAccessRead input = new RandomAccessReadBufferedFile(source);
        assertSame(failure, assertThrows(IOException.class, () -> Loader.loadPDF(input, cacheFactory)));
        assertTrue(input.isClosed());
        assertSame(failure, assertThrows(IOException.class, () -> Loader.loadPDF(source, cacheFactory)));
        RandomAccessRead invalid = new RandomAccessReadBufferedFile(cache.newFile());
        assertThrows(IOException.class, () -> Loader.loadPDF(invalid));
        assertTrue(invalid.isClosed());
    }

    @Test
    public void failedParserInitializationReleasesTheAllocatedCache() throws IOException
    {
        IOException failure = new IOException("Source unavailable");
        RandomAccessRead input = new RandomAccessReadBuffer(new byte[1])
        {
            @Override
            public long length() throws IOException
            {
                throw failure;
            }
        };
        ScratchFile scratch = new ScratchFile(cache.getRoot());
        scratch.createBuffer().write(0);
        assertEquals(1, cache.getRoot().list().length);
        assertSame(failure, assertThrows(IOException.class, () -> Loader.loadPDF(input, () -> scratch)));
        assertTrue(input.isClosed());
        assertEquals(0, cache.getRoot().list().length);
    }

    private File createSource() throws IOException
    {
        File source = cache.newFile();
        try (PDDocument document = new PDDocument())
        {
            addPage(document, new byte[9000]);
            document.save(source);
        }
        return source;
    }

    @Test
    public void failedReadReleasesTheScratchFile() throws IOException
    {
        IOException failure = new IOException("read failed");
        InputStream input = new InputStream()
        {
            @Override
            public int read() throws IOException
            {
                throw failure;
            }
        };
        MemoryUsageSetting settings = MemoryUsageSetting.setupTempFileOnly().setTempDir(cache.getRoot());
        assertSame(failure, assertThrows(IOException.class, () -> IOUtils.createBuffer(input, settings.streamCache)));
        assertEquals(0, cache.getRoot().list().length);
    }

    @Test
    public void wrongPasswordAndMalformedPdfReleaseTheScratchFile() throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            document.addPage(new PDPage());
            document.protect(new StandardProtectionPolicy("owner", "read", new AccessPermission()));
            document.save(output);
        }
        MemoryUsageSetting settings = MemoryUsageSetting.setupTempFileOnly().setTempDir(cache.getRoot());
        byte[] bytes = output.toByteArray();
        assertThrows(InvalidPasswordException.class,
                () -> Loader.loadPDF(IOUtils.createBuffer(new ByteArrayInputStream(bytes), settings.streamCache), "wrong"));
        assertEquals(0, cache.getRoot().list().length);
        assertThrows(IOException.class,
                () -> Loader.loadPDF(IOUtils.createBuffer(new ByteArrayInputStream(new byte[128]), settings.streamCache)));
        assertEquals(0, cache.getRoot().list().length);
        try (PDDocument document = Loader.loadPDF(IOUtils.createBuffer(new ByteArrayInputStream(bytes), settings.streamCache), "read"))
        {
            assertEquals(1, document.getNumberOfPages());
        }
        assertEquals(0, cache.getRoot().list().length);
    }

    private void addPage(PDDocument document, byte[] data) throws IOException
    {
        PDPage page = new PDPage();
        document.addPage(page);
        PDStream contents = new PDStream(document);
        try (OutputStream stream = contents.createOutputStream())
        {
            stream.write(data);
        }
        page.setContents(contents);
    }
}
