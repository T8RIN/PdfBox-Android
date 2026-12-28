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

package com.tom_roush.pdfbox.printing;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.pdf.PrintedPdfDocument;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;

/**
 * Page formats and print jobs for a PDF document. The caller owns the source document and
 * must keep it open until printing finishes. A document must not be used concurrently.
 *
 * @author John Hewson
 */
public final class PDFPageable
{
    private final PDDocument document;
    private final int numberOfPages;
    private final boolean showPageBorder;
    private final float dpi;
    private final boolean center;
    private final Orientation orientation;
    private boolean subsamplingAllowed;

    public PDFPageable(PDDocument document)
    {
        this(document, Orientation.AUTO);
    }

    public PDFPageable(PDDocument document, Orientation orientation)
    {
        this(document, orientation, false);
    }

    public PDFPageable(PDDocument document, Orientation orientation, boolean showPageBorder)
    {
        this(document, orientation, showPageBorder, PDFPrintable.RASTERIZE_OFF);
    }

    public PDFPageable(PDDocument document, Orientation orientation, boolean showPageBorder, float dpi)
    {
        this(document, orientation, showPageBorder, dpi, true);
    }

    public PDFPageable(PDDocument document, Orientation orientation, boolean showPageBorder,
        float dpi, boolean center)
    {
        this.document = document;
        this.orientation = orientation;
        this.showPageBorder = showPageBorder;
        this.dpi = dpi;
        this.center = center;
        numberOfPages = document.getNumberOfPages();
    }

    public boolean isSubsamplingAllowed()
    {
        return subsamplingAllowed;
    }

    public void setSubsamplingAllowed(boolean subsamplingAllowed)
    {
        this.subsamplingAllowed = subsamplingAllowed;
    }

    public int getNumberOfPages()
    {
        return numberOfPages;
    }

    /** Returns the page's original paper and crop boxes in Android's top-left coordinate system. */
    public PdfDocument.PageInfo getPageFormat(int pageIndex)
    {
        PDPage page = document.getPage(pageIndex);
        PDRectangle media = page.getMediaBox();
        PDRectangle crop = page.getCropBox();
        int width = (int) Math.ceil(media.getWidth());
        int height = (int) Math.ceil(media.getHeight());
        Rect content = new Rect(
            (int) Math.floor(crop.getLowerLeftX() - media.getLowerLeftX()),
            (int) Math.floor(media.getUpperRightY() - crop.getUpperRightY()),
            (int) Math.ceil(crop.getUpperRightX() - media.getLowerLeftX()),
            (int) Math.ceil(media.getUpperRightY() - crop.getLowerLeftY()));
        int turns = page.getRotation() / 90;
        if (isLandscape(page) != (turns % 2 == 0 ? width > height : height > width))
        {
            turns++;
        }
        if (orientation == Orientation.REVERSE_LANDSCAPE)
        {
            turns += 2;
        }
        for (int i = 0; i < turns % 4; i++)
        {
            content.set(height - content.bottom, content.left, height - content.top, content.right);
            int swap = width;
            width = height;
            height = swap;
        }
        return new PdfDocument.PageInfo.Builder(width, height, pageIndex)
            .setContentRect(content).create();
    }

    private boolean isLandscape(PDPage page)
    {
        if (orientation == Orientation.AUTO)
        {
            PDRectangle media = PDFPrintable.getRotatedMediaBox(page);
            return media.getWidth() > media.getHeight();
        }
        return orientation != Orientation.PORTRAIT;
    }

    /** Returns a printable at the original PDF size for use with the page's own paper format. */
    public PDFPrintable getPrintable(int pageIndex)
    {
        if (pageIndex < 0 || pageIndex >= numberOfPages)
        {
            throw new IndexOutOfBoundsException("Invalid PDF page " + pageIndex);
        }
        PDFPrintable printable = new PDFPrintable(document, Scaling.ACTUAL_SIZE, showPageBorder, dpi, center);
        printable.setSubsamplingAllowed(subsamplingAllowed);
        return printable;
    }

    /**
     * Writes selected pages synchronously, using the paper size and margins selected by the printer.
     * Pages larger than the imageable area are shrunk to fit. Ranges are zero based and inclusive.
     * The caller owns the output stream. Returns the source page ranges actually written.
     */
    public PageRange[] writeTo(Context context, PrintAttributes attributes, PageRange[] pages,
        OutputStream destination, CancellationSignal cancellation) throws IOException
    {
        cancellation.throwIfCanceled();
        PageRange[] selected = selectPages(pages);
        PDFPrintable printable = new PDFPrintable(document, Scaling.SHRINK_TO_FIT,
            showPageBorder, dpi, center);
        printable.setSubsamplingAllowed(subsamplingAllowed);
        PrintAttributes.Resolution resolution = attributes.getResolution();
        int printerDpi = resolution == null ? 72 : resolution.getHorizontalDpi();
        PrintedPdfDocument target = new PrintedPdfDocument(context, attributes);
        try
        {
            Rect area = target.getPageContentRect();
            int outputPage = 0;
            for (PageRange range : selected)
            {
                for (int i = range.getStart(); i <= range.getEnd(); i++)
                {
                    cancellation.throwIfCanceled();
                    // A full-page canvas lets us apply margins once, before the orientation transform.
                    PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(
                        target.getPageWidth(), target.getPageHeight(), outputPage++).create();
                    PdfDocument.Page page = target.startPage(info);
                    try
                    {
                        Canvas canvas = page.getCanvas();
                        canvas.translate(area.left, area.top);
                        int width = area.width();
                        int height = area.height();
                        if (isLandscape(document.getPage(i)) != (width > height))
                        {
                            canvas.translate(width, 0);
                            canvas.rotate(90);
                            int swap = width;
                            width = height;
                            height = swap;
                        }
                        if (orientation == Orientation.REVERSE_LANDSCAPE)
                        {
                            canvas.rotate(180, width / 2f, height / 2f);
                        }
                        printable.print(canvas, new Rect(0, 0, width, height), i, printerDpi);
                    }
                    finally
                    {
                        target.finishPage(page);
                    }
                }
            }
            cancellation.throwIfCanceled();
            target.writeTo(destination);
            cancellation.throwIfCanceled();
        }
        finally
        {
            target.close();
        }
        return selected;
    }

    private PageRange[] selectPages(PageRange[] pages) throws IOException
    {
        PageRange[] sorted = pages.clone();
        Arrays.sort(sorted, Comparator.comparingInt(PageRange::getStart));
        List<PageRange> selected = new ArrayList<>();
        for (PageRange range : sorted)
        {
            int start = range.getStart();
            if (start >= numberOfPages)
            {
                break;
            }
            int end = Math.min(range.getEnd(), numberOfPages - 1);
            if (!selected.isEmpty() && selected.get(selected.size() - 1).getEnd() + 1 >= start)
            {
                PageRange previous = selected.remove(selected.size() - 1);
                start = previous.getStart();
                end = Math.max(previous.getEnd(), end);
            }
            selected.add(new PageRange(start, end));
        }
        if (selected.isEmpty())
        {
            throw new IOException("No pages selected for printing");
        }
        return selected.toArray(new PageRange[0]);
    }

    /**
     * Creates an adapter for {@link android.print.PrintManager#print}. Print writes run off
     * the main thread. The adapter closes the spooler's file descriptor, not the source PDF.
     */
    public PrintDocumentAdapter createPrintDocumentAdapter(Context context, String name)
    {
        Context application = context.getApplicationContext();
        return new PrintDocumentAdapter()
        {
            private PrintAttributes attributes;

            @Override
            public void onLayout(PrintAttributes previous, PrintAttributes current,
                CancellationSignal cancellation, LayoutResultCallback callback, Bundle extras)
            {
                if (cancellation.isCanceled())
                {
                    callback.onLayoutCancelled();
                    return;
                }
                if (numberOfPages == 0 || current.getMediaSize() == null || current.getMinMargins() == null)
                {
                    callback.onLayoutFailed("No pages or missing print attributes");
                    return;
                }
                attributes = current;
                PrintDocumentInfo info = new PrintDocumentInfo.Builder(name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(numberOfPages).build();
                callback.onLayoutFinished(info, !current.equals(previous));
            }

            @Override
            public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                CancellationSignal cancellation, WriteResultCallback callback)
            {
                PrintAttributes current = attributes;
                new Thread(() ->
                {
                    PageRange[] written;
                    try (OutputStream output = new ParcelFileDescriptor.AutoCloseOutputStream(destination))
                    {
                        written = writeTo(application, current, pages, output, cancellation);
                    }
                    catch (OperationCanceledException ex)
                    {
                        callback.onWriteCancelled();
                        return;
                    }
                    catch (IOException | RuntimeException ex)
                    {
                        if (cancellation.isCanceled())
                        {
                            callback.onWriteCancelled();
                        }
                        else
                        {
                            callback.onWriteFailed(ex.getMessage());
                        }
                        return;
                    }
                    callback.onWriteFinished(written);
                }, "PDFBox print").start();
            }
        };
    }
}
