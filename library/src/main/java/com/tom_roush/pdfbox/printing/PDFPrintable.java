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

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.IOException;

import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageTree;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.rendering.ImageType;
import com.tom_roush.pdfbox.rendering.PDFRenderer;
import com.tom_roush.pdfbox.rendering.RenderDestination;

/**
 * Prints individual PDF pages on an Android canvas. Coordinates are in PostScript points
 * (1/72 inch). The document belongs to the caller and must remain open while printing.
 *
 * @author John Hewson
 */
public final class PDFPrintable
{
    public static final int PAGE_EXISTS = 0;
    public static final int NO_SUCH_PAGE = 1;
    public static final float RASTERIZE_OFF = 0f;
    public static final float RASTERIZE_DPI_AUTO = -1f;

    private final PDPageTree pageTree;
    private final PDFRenderer renderer;
    private final boolean showPageBorder;
    private final Scaling scaling;
    private final float dpi;
    private final boolean center;
    private boolean subsamplingAllowed;

    public PDFPrintable(PDDocument document)
    {
        this(document, Scaling.SHRINK_TO_FIT);
    }

    public PDFPrintable(PDDocument document, Scaling scaling)
    {
        this(document, scaling, false);
    }

    public PDFPrintable(PDDocument document, Scaling scaling, boolean showPageBorder)
    {
        this(document, scaling, showPageBorder, RASTERIZE_OFF);
    }

    public PDFPrintable(PDDocument document, Scaling scaling, boolean showPageBorder, float dpi)
    {
        this(document, scaling, showPageBorder, dpi, true);
    }

    public PDFPrintable(PDDocument document, Scaling scaling, boolean showPageBorder, float dpi,
        boolean center)
    {
        this(document, scaling, showPageBorder, dpi, center, new PDFRenderer(document));
    }

    /**
     * @param dpi zero for direct drawing, a positive resolution to rasterize, or
     *            {@link #RASTERIZE_DPI_AUTO} to use the printer resolution
     * @param center center the page when it fits, otherwise align it to the top left
     * @param renderer renderer to use, including any custom annotation filter or page drawer
     */
    public PDFPrintable(PDDocument document, Scaling scaling, boolean showPageBorder, float dpi,
        boolean center, PDFRenderer renderer)
    {
        if (!Float.isFinite(dpi) || dpi < 0 && dpi != RASTERIZE_DPI_AUTO)
        {
            throw new IllegalArgumentException("Invalid raster resolution");
        }
        this.pageTree = document.getPages();
        this.renderer = renderer;
        this.scaling = scaling;
        this.showPageBorder = showPageBorder;
        this.dpi = dpi;
        this.center = center;
    }

    public boolean isSubsamplingAllowed()
    {
        return subsamplingAllowed;
    }

    public void setSubsamplingAllowed(boolean subsamplingAllowed)
    {
        this.subsamplingAllowed = subsamplingAllowed;
    }

    /**
     * Draws one page within the printable area, restoring the original canvas transform and clip.
     * The page index is zero based. For automatic rasterization on a plain canvas, the current
     * canvas transform determines the resolution.
     */
    public int print(Canvas canvas, Rect contentRect, int pageIndex) throws IOException
    {
        float resolution = 72;
        if (dpi == RASTERIZE_DPI_AUTO)
        {
            resolution *= canvas.getMatrix().mapRadius(1);
        }
        return print(canvas, contentRect, pageIndex, resolution);
    }

    int print(Canvas canvas, Rect contentRect, int pageIndex, float resolution) throws IOException
    {
        if (pageIndex < 0 || pageIndex >= pageTree.getCount())
        {
            return NO_SUCH_PAGE;
        }
        PDRectangle crop = getRotatedCropBox(pageTree.get(pageIndex));
        float width = crop.getWidth();
        float height = crop.getHeight();
        if (contentRect.isEmpty() || !(width > 0 && height > 0) ||
            !Float.isFinite(width) || !Float.isFinite(height))
        {
            throw new IOException("Invalid printable area or page dimensions");
        }

        float scale = Math.min(contentRect.width() / width, contentRect.height() / height);
        switch (scaling)
        {
            case ACTUAL_SIZE:
                scale = 1;
                break;
            case SHRINK_TO_FIT:
                scale = Math.min(1, scale);
                break;
            case STRETCH_TO_FIT:
                scale = Math.max(1, scale);
                break;
            case SCALE_TO_FIT:
                break;
        }
        int saved = canvas.save();
        boolean subsample = renderer.isSubsamplingAllowed();
        try
        {
            canvas.clipRect(contentRect);
            canvas.translate(contentRect.left, contentRect.top);
            float dx = (contentRect.width() - width * scale) / 2;
            float dy = (contentRect.height() - height * scale) / 2;
            if (center && dx >= 0 && dy >= 0)
            {
                canvas.translate(dx, dy);
            }
            renderer.setSubsamplingAllowed(subsamplingAllowed);
            float rasterDpi = dpi == RASTERIZE_DPI_AUTO ? resolution : dpi;
            if (rasterDpi > 0)
            {
                Bitmap image = renderer.renderImage(pageIndex, rasterDpi / 72, ImageType.RGB,
                    RenderDestination.PRINT);
                canvas.drawBitmap(image, null, new RectF(0, 0, width * scale, height * scale),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
            }
            else
            {
                renderer.renderPageToGraphics(pageIndex, canvas, scale, scale, RenderDestination.PRINT);
            }
            if (showPageBorder)
            {
                Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
                border.setStyle(Paint.Style.STROKE);
                border.setColor(Color.GRAY);
                border.setStrokeWidth(0.5f * scale);
                canvas.drawRect(0, 0, width * scale, height * scale, border);
            }
            return PAGE_EXISTS;
        }
        finally
        {
            canvas.restoreToCount(saved);
            renderer.setSubsamplingAllowed(subsample);
        }
    }

    static PDRectangle getRotatedCropBox(PDPage page)
    {
        PDRectangle cropBox = page.getCropBox();
        int rotationAngle = page.getRotation();
        if (rotationAngle == 90 || rotationAngle == 270)
        {
            return new PDRectangle(cropBox.getLowerLeftY(), cropBox.getLowerLeftX(),
                                   cropBox.getHeight(), cropBox.getWidth());
        }
        else
        {
            return cropBox;
        }
    }

    /**
     * This will find the MediaBox with rotation applied, for this page by looking up the hierarchy
     * until it finds them.
     *
     * @return The MediaBox at this level in the hierarchy.
     */
    static PDRectangle getRotatedMediaBox(PDPage page)
    {
        PDRectangle mediaBox = page.getMediaBox();
        int rotationAngle = page.getRotation();
        if (rotationAngle == 90 || rotationAngle == 270)
        {
            return new PDRectangle(mediaBox.getLowerLeftY(), mediaBox.getLowerLeftX(),
                                   mediaBox.getHeight(), mediaBox.getWidth());
        }
        else
        {
            return mediaBox;
        }
    }
}
