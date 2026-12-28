package com.tom_roush.pdfbox;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission;
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException;
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

public class LoaderUriTest
{
    private static final Uri CONTENT = Uri.parse("content://com.tom_roush.pdfbox.test.loader");
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Rule
    public final TemporaryFolder cache = new TemporaryFolder(context.getCacheDir());

    @Before
    public void setUp()
    {
        PDFBoxResourceLoader.init(context);
    }

    @Test
    public void assetOffsetAndLengthAreRespected() throws IOException
    {
        Uri uri = Uri.withAppendedPath(CONTENT, "slice");
        try (PDDocument document = Loader.loadPDF(context, uri))
        {
            assertEquals("asset", document.getDocumentInformation().getTitle());
            assertEquals(1, document.getNumberOfPages());
        }
    }

    @Test
    public void encryptedProviderPipeCanBeReadWithoutSeeking() throws IOException
    {
        Uri uri = Uri.withAppendedPath(CONTENT, "pipe");
        MemoryUsageSetting memory = MemoryUsageSetting.setupTempFileOnly().setTempDir(cache.getRoot());
        assertThrows(InvalidPasswordException.class, () -> Loader.loadPDF(context, uri, "bad", memory.streamCache));
        assertEquals(0, cache.getRoot().list().length);
        try (PDDocument document = Loader.loadPDF(context, uri, "read", memory.streamCache))
        {
            assertEquals(1, cache.getRoot().list().length);
            assertEquals("pipe", document.getDocumentInformation().getTitle());
        }
        assertEquals(0, cache.getRoot().list().length);
    }

    @Test
    public void fileDescriptorIsReleasedBeforeReturning() throws IOException
    {
        File source = cache.newFile();
        try (FileOutputStream output = new FileOutputStream(source))
        {
            output.write(createPdf(false));
        }
        MemoryUsageSetting memory = MemoryUsageSetting.setupMixed(4096);
        try (PDDocument document = Loader.loadPDF(context, Uri.fromFile(source), memory.streamCache))
        {
            assertNull(memory.getTempDir());
            assertFileClosed(source);
            assertEquals(1, document.getNumberOfPages());
        }
        Uri missing = Uri.fromFile(new File(cache.getRoot(), "missing.pdf"));
        assertThrows(FileNotFoundException.class, () -> Loader.loadPDF(context, missing));
    }

    @Test
    public void openSourceCannotBeOverwrittenAfterRename() throws IOException, ErrnoException
    {
        File source = cache.newFile();
        try (FileOutputStream output = new FileOutputStream(source))
        {
            output.write(createPdf(true));
        }
        assertThrows(InvalidPasswordException.class, () -> Loader.loadPDF(source));
        assertFileClosed(source);
        assertThrows(IOException.class, () -> Loader.loadPDF(source, "read", () -> {
            throw new IOException("Cache unavailable");
        }));
        assertFileClosed(source);

        File alias = new File(cache.getRoot(), "alias.pdf");
        try (PDDocument document = Loader.loadPDF(source, "read"))
        {
            Os.rename(source.getPath(), alias.getPath());
            assertThrows(IOException.class, () -> document.save(alias));
        }
        assertFileClosed(alias);
        try (PDDocument document = Loader.loadPDF(alias, "read"))
        {
            assertEquals(1, document.getNumberOfPages());
        }
    }

    private void assertFileClosed(File source) throws IOException
    {
        for (File descriptor : new File("/proc/self/fd").listFiles())
        {
            try
            {
                assertNotEquals(source.getCanonicalPath(), Os.readlink(descriptor.getPath()));
            }
            catch (ErrnoException ignored)
            {
                // The descriptor may already have been closed.
            }
        }
    }

    @Test
    public void mergerOpensUrisLazilyAndCanReuseThem() throws IOException
    {
        MemoryUsageSetting memory = MemoryUsageSetting.setupTempFileOnly().setTempDir(cache.getRoot());
        PDFMergerUtility merger = new PDFMergerUtility();
        File source = new File(cache.getRoot(), "queued.pdf");
        merger.addSource(context, Uri.fromFile(source));
        merger.addSource(context, Uri.withAppendedPath(CONTENT, "slice"));
        try (FileOutputStream file = new FileOutputStream(source))
        {
            file.write(createPdf(false));
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        merger.setDestinationStream(output);
        for (int i = 0; i < 2; i++)
        {
            output.reset();
            merger.mergeDocuments(memory.streamCache);
            assertEquals(1, cache.getRoot().list().length);
            try (PDDocument document = Loader.loadPDF(output.toByteArray()))
            {
                assertEquals(2, document.getNumberOfPages());
            }
        }

        merger.addSource(context, Uri.withAppendedPath(CONTENT, "pipe"));
        assertThrows(InvalidPasswordException.class, () -> merger.mergeDocuments(memory.streamCache));
        assertEquals(1, cache.getRoot().list().length);
    }

    private static byte[] createPdf(boolean encrypted) throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            document.addPage(new PDPage());
            document.getDocumentInformation().setTitle(encrypted ? "pipe" : "asset");
            if (encrypted)
            {
                document.protect(new StandardProtectionPolicy("owner", "read", new AccessPermission()));
            }
            document.save(output);
        }
        return output.toByteArray();
    }

    public static class Provider extends ContentProvider
    {
        @Override
        public boolean onCreate()
        {
            return true;
        }

        @Override
        public AssetFileDescriptor openAssetFile(Uri uri, String mode) throws FileNotFoundException
        {
            try
            {
                if ("pipe".equals(uri.getLastPathSegment()))
                {
                    ParcelFileDescriptor pipe = openPipeHelper(uri, getType(uri), null, createPdf(true),
                            (output, request, mimeType, options, data) -> {
                                try (OutputStream stream = new ParcelFileDescriptor.AutoCloseOutputStream(output))
                                {
                                    stream.write(data);
                                }
                                catch (IOException e)
                                {
                                    throw new AssertionError(e);
                                }
                            });
                    return new AssetFileDescriptor(pipe, 0, AssetFileDescriptor.UNKNOWN_LENGTH);
                }
                byte[] pdf = createPdf(false);
                byte[] padding = new byte[8192];
                File file = File.createTempFile("slice", ".bin", getContext().getCacheDir());
                try
                {
                    try (FileOutputStream output = new FileOutputStream(file))
                    {
                        output.write(padding);
                        output.write(pdf);
                        output.write(padding);
                    }
                    return new AssetFileDescriptor(ParcelFileDescriptor.open(file,
                            ParcelFileDescriptor.MODE_READ_ONLY), padding.length, pdf.length);
                }
                finally
                {
                    file.delete();
                }
            }
            catch (IOException e)
            {
                throw (FileNotFoundException) new FileNotFoundException(uri.toString()).initCause(e);
            }
        }

        @Override
        public String getType(Uri uri)
        {
            return "application/pdf";
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort)
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public Uri insert(Uri uri, ContentValues values)
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args)
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public int delete(Uri uri, String selection, String[] args)
        {
            throw new UnsupportedOperationException();
        }
    }
}
