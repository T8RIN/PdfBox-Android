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
package com.tom_roush.pdfbox.rendering;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.tom_roush.harmony.awt.geom.AffineTransform;
import com.tom_roush.pdfbox.contentstream.PDFGraphicsStreamEngine;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSBase;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.pdmodel.PDResources;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.common.function.PDFunction;
import com.tom_roush.pdfbox.pdmodel.documentinterchange.markedcontent.PDPropertyList;
import com.tom_roush.pdfbox.pdmodel.font.PDCIDFontType0;
import com.tom_roush.pdfbox.pdmodel.font.PDCIDFontType2;
import com.tom_roush.pdfbox.pdmodel.font.PDFont;
import com.tom_roush.pdfbox.pdmodel.font.PDTrueTypeFont;
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font;
import com.tom_roush.pdfbox.pdmodel.font.PDType1CFont;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;
import com.tom_roush.pdfbox.pdmodel.font.PDType3Font;
import com.tom_roush.pdfbox.pdmodel.graphics.PDLineDashPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.PDXObject;
import com.tom_roush.pdfbox.pdmodel.graphics.blend.BlendMode;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColorSpace;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDICCBased;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDSeparation;
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject;
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDTransparencyGroup;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImage;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject;
import com.tom_roush.pdfbox.pdmodel.graphics.optionalcontent.PDOptionalContentGroup;
import com.tom_roush.pdfbox.pdmodel.graphics.optionalcontent.PDOptionalContentGroup.RenderState;
import com.tom_roush.pdfbox.pdmodel.graphics.optionalcontent.PDOptionalContentMembershipDictionary;
import com.tom_roush.pdfbox.pdmodel.graphics.pattern.PDAbstractPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.pattern.PDShadingPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.pattern.PDTilingPattern;
import com.tom_roush.pdfbox.pdmodel.graphics.shading.PDShading;
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDGraphicsState;
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDSoftMask;
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.AnnotationFilter;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationUnknown;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import com.tom_roush.pdfbox.util.GraphicsUtil;
import com.tom_roush.pdfbox.util.Matrix;
import com.tom_roush.pdfbox.util.Vector;

/**
 * Paints a page in a PDF document to a Canvas context. May be subclassed to provide custom
 * rendering.
 *
 * <p>
 * If you want to do custom graphics processing rather than Canvas rendering, then you should
 * subclass {@link PDFGraphicsStreamEngine} instead. Subclassing PageDrawer is only suitable for
 * cases where the goal is to render onto a {@link Canvas} surface. In that case you'll also
 * have to subclass {@link PDFRenderer} and override
 * {@link PDFRenderer#createPageDrawer(PageDrawerParameters)}. See the <i>OpaquePDFRenderer.java</i>
 * example in the source code download on how to do this.
 *
 * @author Ben Litchfield
 */
public class PageDrawer extends PDFGraphicsStreamEngine
{
    // parent document renderer - note: this is needed for not-yet-implemented resource caching
    private final PDFRenderer renderer;

    private final boolean subsamplingAllowed;

    // the graphics device to draw to, xform is the initial transform of the device (i.e. DPI)
    private Paint paint;
    private Canvas canvas;
    private AffineTransform xform;
    private float xformScalingFactorX;
    private float xformScalingFactorY;

    // the page box to draw (usually the crop box but may be another)
    private PDRectangle pageSize;

    // whether image of a transparency group must be flipped
    // needed when in a tiling pattern
    private boolean flipTG = false;

    // clipping winding rule used for the clipping path
    private Path.FillType clipWindingRule = null;
    private Path linePath = new Path();

    // last clipping path
    private List<Path> lastClip;
    private int lastClipSize;
    private int lastStackSize = 0;

    private Path transformedGlyph = new Path();
    private final Set<COSBase> activePatterns = new HashSet<COSBase>();
    private final Map<COSBase, Boolean> blendModeMap = new HashMap<COSBase, Boolean>();

    // shapes of glyphs being drawn to be used for clipping
    private List<Path> textClippings;

    // glyph cache
    private final Map<PDFont, Glyph2D> fontGlyph2D = new HashMap<PDFont, Glyph2D>();

    private PointF currentPoint = new PointF();

    private final Deque<TransparencyGroup> transparencyGroupStack = new ArrayDeque<>();

    // if greater zero the content is hidden and will not be rendered
    private int nestedHiddenOCGCount;

    private final RenderDestination destination;
    private final float imageDownscalingOptimizationThreshold;

    /**
     * Default annotations filter, returns all annotations
     */
    private AnnotationFilter annotationFilter = new AnnotationFilter()
    {
        @Override
        public boolean accept(PDAnnotation annotation)
        {
            return true;
        }
    };

    /**
     * Constructor.
     *
     * @param parameters Parameters for page drawing.
     * @throws IOException If there is an error loading properties from the file.
     */
    public PageDrawer(PageDrawerParameters parameters) throws IOException
    {
        super(parameters.getPage());
        this.renderer = parameters.getRenderer();
        this.subsamplingAllowed = parameters.isSubsamplingAllowed();
        this.destination = parameters.getDestination();
        this.imageDownscalingOptimizationThreshold =
            parameters.getImageDownscalingOptimizationThreshold();
    }

    /**
     * Return the AnnotationFilter.
     *
     * @return the AnnotationFilter
     */
    public AnnotationFilter getAnnotationFilter()
    {
        return annotationFilter;
    }

    /**
     * Set the AnnotationFilter.
     *
     * <p>Allows to only render annotation accepted by the filter.
     *
     * @param annotationFilter the AnnotationFilter
     */
    public void setAnnotationFilter(AnnotationFilter annotationFilter)
    {
        this.annotationFilter = annotationFilter;
    }

    /**
     * Returns the parent renderer.
     */
    public final PDFRenderer getRenderer()
    {
        return renderer;
    }

    /**
     * Returns the underlying Canvas. May be null if drawPage has not yet been called.
     */
    protected final Canvas getCanvas()
    {
        return canvas;
    }

    /**
     * Returns the current line path. This is reset to empty after each fill/stroke.
     */
    protected final Path getLinePath()
    {
        return linePath;
    }

    /**
     * Sets high-quality rendering hints on the current Canvas.
     */
    private void setRenderingHints()
    {
//        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
//            RenderingHints.VALUE_INTERPOLATION_BICUBIC);
//        graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
//            RenderingHints.VALUE_RENDER_QUALITY);
        paint.setAntiAlias(true);
    }

    /**
     * Draws the page to the requested Canvas.
     *
     * @param p The paint.
     * @param c The canvas to draw onto.
     * @param pageSize The size of the page to draw.
     * @throws IOException If there is an IO error while drawing the page.
     */
    public void drawPage(Paint p, Canvas c, PDRectangle pageSize) throws IOException
    {
        paint = p;
        canvas = c;
        xform = new AffineTransform(canvas.getMatrix());
        Matrix m = new Matrix(xform);
        xformScalingFactorX = Math.abs(m.getScalingFactorX());
        xformScalingFactorY = Math.abs(m.getScalingFactorY());
        int saveCount = canvas.save();
        this.pageSize = pageSize;

        setRenderingHints();

        try
        {
            canvas.translate(0, pageSize.getHeight());
            canvas.scale(1, -1);

            // adjust for non-(0,0) crop box
            canvas.translate(-pageSize.getLowerLeftX(), -pageSize.getLowerLeftY());

            processPage(getPage());

            for (PDAnnotation annotation : getPage().getAnnotations(annotationFilter))
            {
                showAnnotation(annotation);
            }
        }
        finally
        {
            canvas.restoreToCount(saveCount);
            lastStackSize = 0;
            lastClip = null;
        }
    }

    private Shader createTilingShader(PDTilingPattern pattern, PDColor color,
        PDColorSpace underlying, Matrix matrix) throws IOException
    {
        PDRectangle box = pattern.getBBox();
        float stepX = Math.abs(pattern.getXStep());
        float stepY = Math.abs(pattern.getYStep());
        if (box == null || stepX == 0 || stepY == 0 || !(pattern.getCOSObject() instanceof COSStream))
        {
            throw new IOException("Invalid tiling pattern");
        }
        int width = Math.max(1, Math.round(stepX * matrix.getScalingFactorX() * xformScalingFactorX));
        int height = Math.max(1, Math.round(stepY * matrix.getScalingFactorY() * xformScalingFactorY));
        GraphicsUtil.checkBitmapDimensions(width, height);
        if (activePatterns.size() >= 16 || !activePatterns.add(pattern.getCOSObject()))
        {
            throw new IOException("Recursive tiling pattern");
        }

        Canvas parentCanvas = canvas;
        Paint parentPaint = paint;
        Path parentPath = linePath;
        Path parentGlyph = transformedGlyph;
        PointF parentPoint = currentPoint;
        List<Path> parentText = textClippings;
        Path.FillType parentClipRule = clipWindingRule;
        List<Path> parentClip = lastClip;
        int parentClipSize = lastClipSize;
        int parentStackSize = lastStackSize;
        try
        {
            Bitmap tile = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            canvas = new Canvas(tile);
            canvas.scale(width / stepX, height / stepY);
            canvas.translate(-box.getLowerLeftX(), -box.getLowerLeftY());
            paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            linePath = new Path();
            transformedGlyph = new Path();
            currentPoint = new PointF();
            clipWindingRule = null;
            lastClip = null;
            lastStackSize = 0;
            processTilingPattern(pattern, color, underlying, new Matrix());

            BitmapShader shader = new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            matrix.translate(box.getLowerLeftX(), box.getLowerLeftY());
            matrix.scale(stepX / width, stepY / height);
            shader.setLocalMatrix(matrix.createAffineTransform().toMatrix());
            return shader;
        }
        finally
        {
            canvas = parentCanvas;
            paint = parentPaint;
            linePath = parentPath;
            transformedGlyph = parentGlyph;
            currentPoint = parentPoint;
            textClippings = parentText;
            clipWindingRule = parentClipRule;
            lastClip = parentClip;
            lastClipSize = parentClipSize;
            lastStackSize = parentStackSize;
            activePatterns.remove(pattern.getCOSObject());
        }
    }

    private float clampColor(float color)
    {
        return color < 0 ? 0 : (color > 1 ? 1 : color);
    }

    private void setPaintColor(Paint target, PDColor color, double alpha) throws IOException
    {
        if (!(color.getColorSpace() instanceof PDPattern))
        {
            target.setShader(null);
            target.setColor(getColor(color, alpha));
            return;
        }

        PDPattern space = (PDPattern) color.getColorSpace();
        PDAbstractPattern pattern = space.getPattern(color);
        Matrix matrix = Matrix.concatenate(getInitialMatrix(), pattern.getMatrix());
        Shader shader;
        if (pattern instanceof PDTilingPattern)
        {
            PDTilingPattern tiling = (PDTilingPattern) pattern;
            PDColorSpace underlying = tiling.getPaintType() == PDTilingPattern.PAINT_UNCOLORED ?
                space.getUnderlyingColorSpace() : null;
            shader = createTilingShader(tiling, color, underlying, matrix);
        }
        else
        {
            setClip();
            shader = ShadingShader.create(((PDShadingPattern) pattern).getShading(), matrix, canvas, true);
        }
        target.setShader(shader);
        target.setAlpha(shader == null ? 0 : Math.round(clampColor((float) alpha) * 255));
    }

    private int getColor(PDColor color, double alphaConstant) throws IOException
    {
        PDColorSpace colorSpace = color.getColorSpace();
        if (colorSpace == null || colorSpace instanceof PDPattern || colorSpace instanceof PDSeparation &&
            "None".equals(((PDSeparation) colorSpace).getColorantName()))
        {
            return Color.TRANSPARENT;
        }
        float[] rgb = colorSpace.toRGB(color.getComponents());
        return Color.argb(Math.round(clampColor((float) alphaConstant) * 255),
            Math.round(clampColor(rgb[0]) * 255), Math.round(clampColor(rgb[1]) * 255),
            Math.round(clampColor(rgb[2]) * 255));
    }

    /**
     * Apply the clipping paths directly so subpixel edges survive the page transform.
     */
    protected final void setClip()
    {
        List<Path> paths = getGraphicsState().getCurrentClippingPaths();
        if (paths != lastClip || paths.size() != lastClipSize)
        {
            if (lastStackSize >= 1)
            {
                canvas.restoreToCount(lastStackSize);
            }
            lastStackSize = canvas.save();
            for (Path path : paths)
            {
                canvas.clipPath(path);
            }
            lastClip = paths;
            lastClipSize = paths.size();
        }
    }

    @Override
    public void beginText() throws IOException
    {
        setClip();
        beginTextClip();
    }

    @Override
    public void endText() throws IOException
    {
        endTextClip();
    }

    /**
     * Begin buffering the text clipping path, if any.
     */
    private void beginTextClip()
    {
        // buffer the text clippings because they represents a single clipping area
        textClippings = new ArrayList<Path>();
    }

    /**
     * End buffering the text clipping path, if any.
     */
    private void endTextClip()
    {
        PDGraphicsState state = getGraphicsState();
        RenderingMode renderingMode = state.getTextState().getRenderingMode();

        // apply the buffered clip as one area
        if (renderingMode.isClip() && !textClippings.isEmpty())
        {
            // PDFBOX-4150: this is much faster than using textClippingArea.add(new Area(glyph))
            // https://stackoverflow.com/questions/21519007/fast-union-of-shapes-in-java
            Path path = new Path();
            path.setFillType(Path.FillType.WINDING);
            for (Path shape : textClippings)
            {
                path.addPath(shape);
            }
            state.intersectClippingPath(path);
            textClippings = new ArrayList<Path>();

            // PDFBOX-3681: lastClip needs to be reset, because after intersection it is still the same
            // object, thus setClip() would believe that it is cached.
            lastClip = null;
        }
    }

    @Override
    protected void showFontGlyph(Matrix textRenderingMatrix, PDFont font, int code,
        Vector displacement) throws IOException
    {
        AffineTransform at = textRenderingMatrix.createAffineTransform();
        at.concatenate(font.getFontMatrix().createAffineTransform());

        Glyph2D glyph2D = createGlyph2D(font);
        try
        {
            drawGlyph2D(glyph2D, font, code, displacement, at);
        }
        catch (IOException ex)
        {
            Log.e("PdfBox-Android", "Could not draw glyph for code " + code + " at position (" +
                at.getTranslateX() + "," + at.getTranslateY() + ")", ex);
        }
    }

    /**
     * Render the font using the Glyph2D interface.
     *
     * @param glyph2D the Glyph2D implementation provided a Path for each glyph
     * @param font the font
     * @param code character code
     * @param displacement the glyph's displacement (advance)
     * @param at the transformation
     * @throws IOException if something went wrong
     */
    private void drawGlyph2D(Glyph2D glyph2D, PDFont font, int code, Vector displacement,
        AffineTransform at) throws IOException
    {
        PDGraphicsState state = getGraphicsState();
        RenderingMode renderingMode = state.getTextState().getRenderingMode();

        Path path = glyph2D.getPathForCharacterCode(code);
        if (path != null)
        {
            // Stretch non-embedded glyph if it does not match the height/width contained in the PDF.
            // Vertical fonts have zero X displacement, so the following code scales to 0 if we don't skip it.
            // TODO: How should vertical fonts be handled?
            if (!font.isEmbedded() && !font.isVertical() && !font.isStandard14() && font.hasExplicitWidth(code))
            {
                float fontWidth = font.getWidthFromFont(code);
                if (displacement.getX() > 0 && fontWidth > 0 && // ignore zero widths and spaces
                    Math.abs(fontWidth - displacement.getX() * 1000) > 0.0001)
                {
                    float pdfWidth = displacement.getX() * 1000;
                    at.scale(pdfWidth / fontWidth, 1);
                }
            }

            // Glyph paths may belong to the font cache.
            path.transform(at.toMatrix(), transformedGlyph);

            if (isContentRendered())
            {
                if (renderingMode.isFill())
                {
                    setNonStrokingColor(paint);
                    setClip();
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawPath(transformedGlyph, paint);
                }

                if (renderingMode.isStroke())
                {
                    setStrokingColor();
                    setStroke();
                    setClip();
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawPath(transformedGlyph, paint);
                }
            }

            if (renderingMode.isClip())
            {
                textClippings.add(new Path(transformedGlyph));
            }
        }
    }

    @Override
    protected void showType3Glyph(Matrix textRenderingMatrix, PDType3Font font, int code,
        Vector displacement) throws IOException
    {
        PDGraphicsState state = getGraphicsState();
        RenderingMode renderingMode = state.getTextState().getRenderingMode();
        if (!RenderingMode.NEITHER.equals(renderingMode))
        {
            super.showType3Glyph(textRenderingMatrix, font, code, displacement);
        }
    }

    /**
     * Provide a Glyph2D for the given font.
     *
     * @param font the font
     * @return the implementation of the Glyph2D interface for the given font
     * @throws IOException if something went wrong
     */
    private Glyph2D createGlyph2D(PDFont font) throws IOException
    {
        Glyph2D glyph2D = fontGlyph2D.get(font);
        // Is there already a Glyph2D for the given font?
        if (glyph2D != null)
        {
            return glyph2D;
        }

        if (font instanceof PDTrueTypeFont)
        {
            PDTrueTypeFont ttfFont = (PDTrueTypeFont)font;
            glyph2D = new TTFGlyph2D(ttfFont);  // TTF is never null
        }
        else if (font instanceof PDType1Font)
        {
            PDType1Font pdType1Font = (PDType1Font)font;
            glyph2D = new Type1Glyph2D(pdType1Font); // T1 is never null
        }
        else if (font instanceof PDType1CFont)
        {
            PDType1CFont type1CFont = (PDType1CFont)font;
            glyph2D = new Type1Glyph2D(type1CFont);
        }
        else if (font instanceof PDType0Font)
        {
            PDType0Font type0Font = (PDType0Font) font;
            if (type0Font.getDescendantFont() instanceof PDCIDFontType2)
            {
                glyph2D = new TTFGlyph2D(type0Font); // TTF is never null
            }
            else if (type0Font.getDescendantFont() instanceof PDCIDFontType0)
            {
                // a Type0 CIDFont contains CFF font
                PDCIDFontType0 cidType0Font = (PDCIDFontType0)type0Font.getDescendantFont();
                glyph2D = new CIDType0Glyph2D(cidType0Font); // todo: could be null (need incorporate fallback)
            }
        }
        else
        {
            throw new IllegalStateException("Bad font type: " + font.getClass().getSimpleName());
        }

        // cache the Glyph2D instance
        if (glyph2D != null)
        {
            fontGlyph2D.put(font, glyph2D);
        }

        if (glyph2D == null)
        {
            // todo: make sure this never happens
            throw new UnsupportedOperationException("No font for " + font.getName());
        }

        return glyph2D;
    }

    @Override
    public void appendRectangle(PointF p0, PointF p1, PointF p2, PointF p3)
    {
        // to ensure that the path is created in the right direction, we have to create
        // it by combining single lines instead of creating a simple rectangle
        linePath.moveTo((float) p0.x, (float) p0.y);
        linePath.lineTo((float) p1.x, (float) p1.y);
        linePath.lineTo((float) p2.x, (float) p2.y);
        linePath.lineTo((float) p3.x, (float) p3.y);

        // close the subpath instead of adding the last line so that a possible set line
        // cap style isn't taken into account at the "beginning" of the rectangle
        linePath.close();
    }

//    private Paint applySoftMaskToPaint(Paint parentPaint, PDSoftMask softMask) throws IOException TODO: Pdfbox-Android

//    private void adjustRectangle(RectF r) TODO: PdfBox-Android

//    private Bitmap adjustImage(Bitmap gray) TODO: PdfBox-Android

//    private Paint getStrokingPaint() throws IOException TODO: PdfBox-Android

    private void setStrokingColor() throws IOException
    {
        PDGraphicsState state = getGraphicsState();
        setPaintColor(paint, state.getStrokingColor(), state.getAlphaConstant());
    }

    private void setNonStrokingColor(Paint target) throws IOException
    {
        PDGraphicsState state = getGraphicsState();
        setPaintColor(target, state.getNonStrokingColor(), state.getNonStrokeAlphaConstant());
    }

//    protected final Paint getNonStrokingPaint() throws IOException TODO: PdfBox-Android

    protected final int getNonStrokingColor() throws IOException
    {
        return getColor(getGraphicsState().getNonStrokingColor(), getGraphicsState().getNonStrokeAlphaConstant());
    }

    // set stroke based on the current CTM and the current stroke
    private void setStroke()
    {
        PDGraphicsState state = getGraphicsState();

        // apply the CTM
        float lineWidth = transformWidth(state.getLineWidth());

        // minimum line width as used by Adobe Reader
        if (lineWidth < 0.25)
        {
            lineWidth = 0.25f;
        }

        PDLineDashPattern dashPattern = state.getLineDashPattern();
        // PDFBOX-5168: show an all-zero dash array line invisible like Adobe does
        // must do it here because getDashArray() sets minimum width because of JVM bugs
        float[] dashArray = dashPattern.getDashArray();
        if (isAllZeroDash(dashArray))
        {
            return;
        }
        float phaseStart = dashPattern.getPhase();
        dashArray = getDashArray(dashPattern);
        phaseStart = Math.min(transformWidth(phaseStart), Short.MAX_VALUE);

        paint.setStrokeWidth(lineWidth);
        paint.setStrokeCap(state.getLineCap());
        paint.setStrokeJoin(state.getLineJoin());
        float miterLimit = state.getMiterLimit();
        if (miterLimit < 1)
        {
            Log.w("PdfBox-Android", "Miter limit must be >= 1, value " + miterLimit + " is ignored");
            miterLimit = 10;
        }
        paint.setStrokeMiter(miterLimit);
        if (dashArray != null && (dashArray.length & 1) != 0)
        {
            // PDF repeats odd-length arrays. Android requires pairs.
            float[] pairs = new float[dashArray.length * 2];
            System.arraycopy(dashArray, 0, pairs, 0, dashArray.length);
            System.arraycopy(dashArray, 0, pairs, dashArray.length, dashArray.length);
            dashArray = pairs;
        }
        paint.setPathEffect(dashArray == null ? null : new DashPathEffect(dashArray, phaseStart));
    }

    private boolean isAllZeroDash(float[] dashArray)
    {
        if (dashArray.length > 0)
        {
            for (int i = 0; i < dashArray.length; ++i)
            {
                if (dashArray[i] != 0)
                {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private float[] getDashArray(PDLineDashPattern dashPattern)
    {
        float[] dashArray = dashPattern.getDashArray();
        int phase = dashPattern.getPhase();
        // avoid empty, infinite and NaN values (PDFBOX-3360)
        if (dashArray.length == 0 || Float.isInfinite(phase) || Float.isNaN(phase))
        {
            return null;
        }
        for (int i = 0; i < dashArray.length; ++i)
        {
            if (Float.isInfinite(dashArray[i]) || Float.isNaN(dashArray[i]))
            {
                return null;
            }
        }
        for (int i = 0; i < dashArray.length; ++i)
        {
            // apply the CTM
            float w = transformWidth(dashArray[i]);
            // minimum line dash width avoids JVM crash,
            // see PDFBOX-2373, PDFBOX-2929, PDFBOX-3204, PDFBOX-3813
            // also avoid 0 in array like "[ 0 1000 ] 0 d", see PDFBOX-3724
            if (xformScalingFactorX < 0.5f)
            {
                // PDFBOX-4492
                dashArray[i] = Math.max(w, 0.2f);
            }
            else
            {
                dashArray[i] = Math.max(w, 0.062f);
            }
        }
        return dashArray;
    }

    @Override
    public void strokePath() throws IOException
    {
        if (isContentRendered())
        {
            setStroke();
            paint.setStyle(Paint.Style.STROKE);
            setStrokingColor();
            setClip();
            canvas.drawPath(linePath, paint);
        }
        endPath();
    }

    @Override
    public void fillPath(Path.FillType windingRule) throws IOException
    {
        setNonStrokingColor(paint);
        setClip();
        linePath.setFillType(windingRule);

        // disable anti-aliasing for rectangular paths, this is a workaround to avoid small stripes
        // which occur when solid fills are used to simulate piecewise gradients, see PDFBOX-2302
        // note that we ignore paths with a width/height under 1 as these are fills used as strokes,
        // see PDFBOX-1658 for an example
        RectF bounds = new RectF();
        linePath.computeBounds(bounds, true);
        boolean noAntiAlias = isRectangular(linePath) && bounds.width() > 1 &&
            bounds.height() > 1;
        if (noAntiAlias)
        {
            paint.setAntiAlias(false);
        }

        if (isContentRendered())
        {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(linePath, paint);
        }

        endPath();

        if (noAntiAlias)
        {
            // JDK 1.7 has a bug where rendering hints are reset by the above call to
            // the setRenderingHint method, so we re-set all hints, see PDFBOX-2302
            setRenderingHints();
        }
    }

//    private void intersectShadingBBox(PDColor color, Area area) throws IOException TODO: PdfBox-Android

    /**
     * Returns true if the given path is rectangular.
     */
    private boolean isRectangular(Path path)
    {
        RectF rect = new RectF();
        return path.isRect(rect);
    }

    /**
     * Fills and then strokes the path.
     *
     * @param windingRule The winding rule this path will use.
     * @throws IOException If there is an IO error while filling the path.
     */
    @Override
    public void fillAndStrokePath(Path.FillType windingRule) throws IOException
    {
        // Cloning needed because fillPath() resets linePath
        Path path = new Path(linePath);
        fillPath(windingRule);
        linePath = path;
        strokePath();
    }

    @Override
    public void clip(Path.FillType windingRule)
    {
        // the clipping path will not be updated until the succeeding painting operator is called
        clipWindingRule = windingRule;
    }

    @Override
    public void moveTo(float x, float y)
    {
        currentPoint.set(x, y);
        linePath.moveTo(x, y);
    }

    @Override
    public void lineTo(float x, float y)
    {
        currentPoint.set(x, y);
        linePath.lineTo(x, y);
    }

    @Override
    public void curveTo(float x1, float y1, float x2, float y2, float x3, float y3)
    {
        currentPoint.set(x3, y3);
        linePath.cubicTo(x1, y1, x2, y2, x3, y3); // TODO: PdfBox-Android check if this should be relative
    }

    @Override
    public PointF getCurrentPoint()
    {
        return currentPoint;
    }

    @Override
    public void closePath()
    {
        linePath.close();
    }

    @Override
    public void endPath()
    {
        if (clipWindingRule != null)
        {
            if (!linePath.isEmpty())
            {
                linePath.setFillType(clipWindingRule);
                getGraphicsState().intersectClippingPath(linePath);
                lastClip = null;
            }
            clipWindingRule = null;
        }
        linePath.reset();
    }

    @Override
    public void drawImage(PDImage pdImage) throws IOException
    {
        if (pdImage instanceof PDImageXObject &&
            isHiddenOCG(((PDImageXObject) pdImage).getOptionalContent()))
        {
            return;
        }
        if (!isContentRendered())
        {
            return;
        }
        Matrix ctm = getGraphicsState().getCurrentTransformationMatrix();
        AffineTransform at = ctm.createAffineTransform();

        Bitmap image;
        if (pdImage.isStencil())
        {
            Paint stencilPaint = new Paint();
            setNonStrokingColor(stencilPaint);
            image = pdImage.getStencilImage(stencilPaint);
            paint.setAlpha(255);
        }
        else
        {
            int subsampling = subsamplingAllowed ? getSubsampling(pdImage, at) : 1;
            image = pdImage.getImage(null, subsampling);
            paint.setAlpha(Math.round(clampColor((float) getGraphicsState().getNonStrokeAlphaConstant()) * 255));
        }
        paint.setShader(null);
        paint.setFilterBitmap(pdImage.getInterpolate() ||
            image.getWidth() > Math.abs(ctm.getScalingFactorX() * xformScalingFactorX) ||
            image.getHeight() > Math.abs(ctm.getScalingFactorY() * xformScalingFactorY));
        drawBitmap(image, at);
    }

    /**
     * Calculated the subsampling frequency for a given PDImage based on the current transformation
     * and its calculated transform
     *
     * @param pdImage PDImage to be drawn
     * @param at Transform that will be applied to the image when drawing
     * @return The rounded-down ratio of image pixels to drawn pixels. Returned value will always be
     * >=1.
     */
    private int getSubsampling(PDImage pdImage, AffineTransform at)
    {
        // calculate subsampling according to the resulting image size
        double scale = Math.abs(at.getDeterminant() * xform.getDeterminant());

        int subsampling = (int) Math.floor(Math.sqrt((double) pdImage.getWidth() * pdImage.getHeight() / scale));
        if (subsampling > 8)
        {
            subsampling = 8;
        }
        if (subsampling < 1)
        {
            subsampling = 1;
        }
        if (subsampling > pdImage.getWidth() || subsampling > pdImage.getHeight())
        {
            // For very small images it is possible that the subsampling would imply 0 size.
            // To avoid problems, the subsampling is set to no less than the smallest dimension.
            subsampling = Math.min(pdImage.getWidth(), pdImage.getHeight());
        }
        return subsampling;
    }

    private void drawBitmap(Bitmap image, AffineTransform at) throws IOException
    {
        setClip();
        AffineTransform imageTransform = new AffineTransform(at);
        int width = image.getWidth();
        int height = image.getHeight();
        imageTransform.scale(1.0 / width, -1.0 / height);
        imageTransform.translate(0, -height);

        PDSoftMask softMask = getGraphicsState().getSoftMask();
        if( softMask != null )
        {
            RectF rectangle = new RectF(0, 0, width, height);
//            Paint awtPaint; TODO: PdfBox-Android
        }
        else
        {
            COSBase transfer = getGraphicsState().getTransfer();
            if (transfer instanceof COSArray || transfer instanceof COSDictionary)
            {
                image = applyTransferFunction(image, transfer);
            }

            canvas.drawBitmap(image, imageTransform.toMatrix(), paint);
        }
    }

    private Bitmap applyTransferFunction(Bitmap image, COSBase transfer) throws IOException
    {
        int width = image.getWidth();
        int height = image.getHeight();
        Bitmap bim = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);

        // prepare transfer functions (either one per color or one for all) 
        // and maps (actually arrays[256] to be faster) to avoid calculating values several times
        Integer[] rMap;
        Integer[] gMap;
        Integer[] bMap;
        PDFunction rf;
        PDFunction gf;
        PDFunction bf;
        if (transfer instanceof COSArray)
        {
            COSArray ar = (COSArray) transfer;
            rf = PDFunction.create(ar.getObject(0));
            gf = PDFunction.create(ar.getObject(1));
            bf = PDFunction.create(ar.getObject(2));
            rMap = new Integer[256];
            gMap = new Integer[256];
            bMap = new Integer[256];
        }
        else
        {
            rf = PDFunction.create(transfer);
            gf = rf;
            bf = rf;
            rMap = new Integer[256];
            gMap = rMap;
            bMap = rMap;
        }

        // apply the transfer function to each color, but keep alpha
        float[] input = new float[1];
        int[] row = new int[width];
        for (int y = 0; y < height; ++y)
        {
            image.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; ++x)
            {
                int rgb = row[x];
                int ri = (rgb >> 16) & 0xFF;
                int gi = (rgb >> 8) & 0xFF;
                int bi = rgb & 0xFF;
                int ro;
                int go;
                int bo;
                if (rMap[ri] != null)
                {
                    ro = rMap[ri];
                }
                else
                {
                    input[0] = (ri & 0xFF) / 255f;
                    ro = (int) (rf.eval(input)[0] * 255);
                    rMap[ri] = ro;
                }
                if (gMap[gi] != null)
                {
                    go = gMap[gi];
                }
                else
                {
                    input[0] = (gi & 0xFF) / 255f;
                    go = (int) (gf.eval(input)[0] * 255);
                    gMap[gi] = go;
                }
                if (bMap[bi] != null)
                {
                    bo = bMap[bi];
                }
                else
                {
                    input[0] = (bi & 0xFF) / 255f;
                    bo = (int) (bf.eval(input)[0] * 255);
                    bMap[bi] = bo;
                }
                row[x] = (rgb & 0xFF000000) | (ro << 16) | (go << 8) | bo;
            }
            bim.setPixels(row, 0, width, 0, y, width, 1);
        }
        return bim;
    }

    @Override
    public void shadingFill(COSName shadingName) throws IOException
    {
        if (!isContentRendered())
        {
            return;
        }
        PDShading shading = getResources().getShading(shadingName);
        if (shading == null)
        {
            Log.e("PdfBox-Android", "shading " + shadingName + " does not exist in resources dictionary");
            return;
        }
        PDGraphicsState state = getGraphicsState();
        Matrix ctm = state.getCurrentTransformationMatrix();
        setClip();
        Shader shader = ShadingShader.create(shading, ctm, canvas, false);
        if (shader == null)
        {
            return;
        }
        Paint shadingPaint = new Paint();
        shadingPaint.setShader(shader);
        shadingPaint.setAlpha(Math.round(clampColor((float) state.getNonStrokeAlphaConstant()) * 255));
        PDRectangle bbox = shading.getBBox();
        if (bbox == null)
        {
            canvas.drawPaint(shadingPaint);
        }
        else
        {
            canvas.drawPath(bbox.transform(ctm), shadingPaint);
        }
    }

    @Override
    public void showAnnotation(PDAnnotation annotation) throws IOException
    {
        lastClip = null;
        if (destination == RenderDestination.PRINT ? !annotation.isPrinted() : annotation.isNoView())
        {
            return;
        }
        if (annotation.isHidden())
        {
            return;
        }
        if (annotation.isInvisible() && annotation instanceof PDAnnotationUnknown)
        {
            // "If set, do not display the annotation if it does not belong to one
            // of the standard annotation types and no annotation handler is available."
            return;
        }
        //TODO support NoZoom, example can be found in p5 of PDFBOX-2348

        if (isHiddenOCG(annotation.getOptionalContent()))
        {
            return;
        }

        PDAppearanceDictionary appearance = annotation.getAppearance();
        if (appearance == null || appearance.getNormalAppearance() == null)
        {
            annotation.constructAppearances(renderer.document);
        }

        if (annotation.isNoRotate() && getCurrentPage().getRotation() != 0)
        {
            PDRectangle rect = annotation.getRectangle();
            android.graphics.Matrix savedTransform = canvas.getMatrix();
            // "The upper-left corner of the annotation remains at the same point in
            //  default user space; the annotation pivots around that point."
            canvas.rotate(getCurrentPage().getRotation(),
                rect.getLowerLeftX(), rect.getUpperRightY());
            try
            {
                super.showAnnotation(annotation);
            }
            finally
            {
                canvas.setMatrix(savedTransform);
            }
        }
        else
        {
            super.showAnnotation(annotation);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void showForm(PDFormXObject form) throws IOException
    {
        if (isHiddenOCG(form.getOptionalContent()))
        {
            return;
        }
        if (isContentRendered())
        {
            Path savedLinePath = linePath;
            linePath = new Path();
            try
            {
                super.showForm(form);
            }
            finally
            {
                linePath = savedLinePath;
            }
        }
    }

    public void setStroke(Paint p, float width, Paint.Cap cap, Paint.Join join, float miterLimit, float[] dash, float dash_phase)
    {
        p.setStrokeWidth(width);
        p.setStrokeCap(cap);
        p.setStrokeJoin(join);
        p.setStrokeMiter(miterLimit);
        if(dash != null)
        {
            p.setPathEffect(new DashPathEffect(dash, dash_phase));
        }
    }

    @Override
    public void showTransparencyGroup(PDTransparencyGroup form) throws IOException
    {
        showTransparencyGroupOnCanvas(form, canvas);
    }

    /**
     * For advanced users, to extract the transparency group into a separate graphics device.
     *
     * @param form
     * @param canvas
     * @throws IOException
     */
    protected void showTransparencyGroupOnCanvas(PDTransparencyGroup form, Canvas canvas)
        throws IOException
    {
        if (isHiddenOCG(form.getOptionalContent()))
        {
            return;
        }
        if (!isContentRendered())
        {
            return;
        }
        TransparencyGroup group =
            new TransparencyGroup(form, false, getGraphicsState().getCurrentTransformationMatrix(), null);
//        Bitmap image = group.getImage();
//        if (image == null)
//        {
            // image is empty, don't bother
//            return;
//        }

//        graphics.setComposite(getGraphicsState().getNonStrokingJavaComposite());
        setClip();

        // both the DPI xform and the CTM were already applied to the group, so all we do
        // here is draw it directly onto the Graphics2D device at the appropriate position
//        AffineTransform savedTransform = graphics.getTransform();

        AffineTransform transform = new AffineTransform(xform);
        transform.scale(1.0 / xformScalingFactorX, 1.0 / xformScalingFactorY);
//        graphics.setTransform(transform);

        // adjust bbox (x,y) position at the initial scale + cropbox
//        PDRectangle bbox = group.getBBox();
//        float x = bbox.getLowerLeftX() - pageSize.getLowerLeftX();
//        float y = pageSize.getUpperRightY() - bbox.getUpperRightY();

        if (flipTG)
        {
//            graphics.translate(0, image.getHeight());
//            graphics.scale(1, -1);
        }
        else
        {
//            graphics.translate(x * xformScalingFactorX, y * xformScalingFactorY);
        }

        PDSoftMask softMask = getGraphicsState().getSoftMask();
        if (softMask != null)
        {
//            Paint awtPaint = new TexturePaint(image,
//                new Rectangle2D.Float(0, 0, image.getWidth(), image.getHeight()));
//            awtPaint = applySoftMaskToPaint(awtPaint, softMask);
//            graphics.setPaint(awtPaint);
//            graphics.fill(
//                new Rectangle2D.Float(0, 0, bbox.getWidth() * xformScalingFactorX, bbox.getHeight() * xformScalingFactorY));
        }
        else
        {
//            try
//            {
//                graphics.drawImage(image, null, null);
//            }
//            catch (InternalError ie)
//            {
//                Log.e("PdfBox-Android", "Exception drawing image, see JDK-6689349, " +
//                    "try rendering into a BufferedImage instead", ie);
//            }
        }

//        graphics.setTransform(savedTransform);
    }

    /**
     * Transparency group.
     **/
    private final class TransparencyGroup
    {
//        private final Bitmap image;
//        private final PDRectangle bbox;

//        private final int minX;
//        private final int minY;
//        private final int maxX;
//        private final int maxY;
//        private final int width;
//        private final int height;

        /**
         * Creates a buffered image for a transparency group result.
         *
         * @param form the transparency group of the form or soft mask.
         * @param isSoftMask true if this is a soft mask.
         * @param ctm the relevant current transformation matrix. For soft masks, this is the CTM at
         * the time the soft mask is set (not at the time the soft mask is used for fill/stroke!),
         * for forms, this is the CTM at the time the form is invoked.
         * @param backdropColor the color according to the /bc entry to be used for luminosity soft
         * masks.
         * @throws IOException
         */
        private TransparencyGroup(PDTransparencyGroup form, boolean isSoftMask, Matrix ctm,
            PDColor backdropColor) throws IOException
        {
//            Graphics2D savedGraphics = graphics;
//            Area savedLastClip = lastClip;
//            Shape savedInitialClip = initialClip;

            // get the CTM x Form Matrix transform
            Matrix transform = Matrix.concatenate(ctm, form.getMatrix());

            // transform the bbox
            PDRectangle formBBox = form.getBBox();
            if (formBBox == null)
            {
                // PDFBOX-5471
                // check done here and not in caller to avoid getBBox() creating rectangle twice
                Log.w("PdfBox-Android", "transparency group ignored because BBox is null");
                formBBox = new PDRectangle();
            }
            Path transformedBox = formBBox.transform(transform);

            // clip the bbox to prevent giant bboxes from consuming all memory
//            Area transformed = new Area(transformedBox);
//            transformed.intersect(getGraphicsState().getCurrentClippingPath());
//            Rectangle2D clipRect = transformed.getBounds2D();
//            if (clipRect.isEmpty())
//            {
//                image = null;
//                bbox = null;
//                minX = 0;
//                minY = 0;
//                maxX = 0;
//                maxY = 0;
//                width = 0;
//                height = 0;
//                return;
//            }
//            this.bbox = new PDRectangle((float)clipRect.getX(), (float)clipRect.getY(),
//                (float)clipRect.getWidth(), (float)clipRect.getHeight());

            // apply the underlying Graphics2D device's DPI transform
            AffineTransform xformOriginal = xform;
            xform = AffineTransform.getScaleInstance(xformScalingFactorX, xformScalingFactorY);
//            Rectangle2D bounds = xform.createTransformedShape(clipRect).getBounds2D();

//            minX = (int) Math.floor(bounds.getMinX());
//            minY = (int) Math.floor(bounds.getMinY());
//            maxX = (int) Math.floor(bounds.getMaxX()) + 1;
//            maxY = (int) Math.floor(bounds.getMaxY()) + 1;

//            width = maxX - minX;
//            height = maxY - minY;

            // FIXME - color space
            if (isGray(form.getGroup().getColorSpace(form.getResources())))
            {
//                image = create2ByteGrayAlphaImage(width, height);
            }
            else
            {
//                image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            }
//            Graphics2D g = image.createGraphics();

            boolean needsBackdrop = !isSoftMask && !form.getGroup().isIsolated() &&
                hasBlendMode(form, new HashSet<COSBase>());
            Bitmap backdropImage = null;
            // Position of this group in parent group's coordinates
            int backdropX = 0;
            int backdropY = 0;
            if (needsBackdrop)
            {
                if (transparencyGroupStack.isEmpty())
                {
                    // Use the current page as the parent group.
                    backdropImage = renderer.getPageImage();
                    if (backdropImage == null)
                    {
                        needsBackdrop = false;
                    }
                    else
                    {
//                        backdropX = minX;
//                        backdropY = backdropImage.getHeight() - maxY;
                    }
                }
                else
                {
                    TransparencyGroup parentGroup = transparencyGroupStack.peek();
//                    backdropImage = parentGroup.image;
//                    backdropX = minX - parentGroup.minX;
//                    backdropY = parentGroup.maxY - maxY;
                }
            }

//            Graphics2D g = image.createGraphics();
            if (needsBackdrop)
            {
                // backdropImage must be included in group image but not in group alpha.
//                g.drawImage(backdropImage, 0, 0, width, height,
//                    backdropX, backdropY, backdropX + width, backdropY + height, null);
//                g = new GroupGraphics(image, g);
            }
            if (isSoftMask && backdropColor != null)
            {
                // "If the subtype is Luminosity, the transparency group XObject G shall be
                // composited with a fully opaque backdrop whose colour is everywhere defined
                // by the soft-mask dictionary's BC entry."
//                g.setBackground(new Color(backdropColor.toRGB()));
//                g.clearRect(0, 0, width, height);
            }

            // flip y-axis
//            g.translate(0, image.getHeight());
//            g.scale(1, -1);

            boolean savedFlipTG = flipTG;
            flipTG = false;

            // apply device transform (DPI)
            // the initial translation is ignored, because we're not writing into the initial graphics device
//            g.transform(xform);

            PDRectangle pageSizeOriginal = pageSize;
//            pageSize = new PDRectangle(minX / xformScalingFactorX,
//                minY / xformScalingFactorY,
//                (float) (bounds.getWidth() / xformScalingFactorX),
//                (float) (bounds.getHeight() / xformScalingFactorY));
            Path.FillType clipWindingRuleOriginal = clipWindingRule;
            clipWindingRule = null;
            Path linePathOriginal = linePath;
            linePath = new Path();

            // adjust the origin
//            g.translate(-clipRect.getX(), -clipRect.getY());

//            graphics = g;
            setRenderingHints();
            try
            {
                if (isSoftMask)
                {
                    processSoftMask(form);
                }
                else
                {
                    transparencyGroupStack.push(this);
                    processTransparencyGroup(form);
                    if (!transparencyGroupStack.isEmpty())
                    {
                        transparencyGroupStack.pop();
                    }
                }

                if (needsBackdrop)
                {
//                    ((GroupGraphics) graphics).removeBackdrop(backdropImage, backdropX, backdropY);
                }
            }
            finally
            {
                flipTG = savedFlipTG;
//                lastClip = savedLastClip;
//                graphics.dispose();
//                graphics = savedGraphics;
//                initialClip = savedInitialClip;
                clipWindingRule = clipWindingRuleOriginal;
                linePath = linePathOriginal;
                pageSize = pageSizeOriginal;
                xform = xformOriginal;
            }
        }

        // http://stackoverflow.com/a/21181943/535646
//        private BufferedImage create2ByteGrayAlphaImage(int width, int height) TODO: PdfBox-Android

        private boolean isGray(PDColorSpace colorSpace)
        {
            if (colorSpace instanceof PDDeviceGray)
            {
                return true;
            }
            if (colorSpace instanceof PDICCBased)
            {
                try
                {
                    return ((PDICCBased) colorSpace).getAlternateColorSpace() instanceof PDDeviceGray;
                }
                catch (IOException ex)
                {
                    return false;
                }
            }
            return false;
        }

//        Bitmap getImage()

//        PDRectangle getBBox()

//        RectF getBounds()
    }

    private boolean hasBlendMode(PDTransparencyGroup group, Set<COSBase> groupsDone)
    {
        COSStream groupCOSStream = group.getCOSObject();
        if (groupsDone.contains(groupCOSStream))
        {
            // The group is being processed. Avoid endless recursion.
            return false;
        }
        groupsDone.add(groupCOSStream);

        Boolean val = blendModeMap.get(groupCOSStream);
        if (val != null)
        {
            return val;
        }

        PDResources resources = group.getResources();
        if (resources == null)
        {
            blendModeMap.put(groupCOSStream, false);
            return false;
        }
        for (COSName name : resources.getExtGStateNames())
        {
            PDExtendedGraphicsState extGState = resources.getExtGState(name);
            if (extGState == null)
            {
                continue;
            }
            BlendMode blendMode = extGState.getBlendMode();
            if (blendMode != BlendMode.NORMAL)
            {
                blendModeMap.put(groupCOSStream, true);
                return true;
            }
        }

        // Recursively process nested transparency groups
        for (COSName name : resources.getXObjectNames())
        {
            PDXObject xObject;
            try
            {
                xObject = resources.getXObject(name);
            }
            catch (IOException ex)
            {
                continue;
            }
            if (xObject instanceof PDTransparencyGroup &&
                hasBlendMode((PDTransparencyGroup)xObject, groupsDone))
            {
                blendModeMap.put(groupCOSStream, true);
                return true;
            }
        }

        blendModeMap.put(groupCOSStream, false);
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void beginMarkedContentSequence(COSName tag, COSDictionary properties)
    {
        if (nestedHiddenOCGCount > 0)
        {
            nestedHiddenOCGCount++;
            return;
        }
        if (properties == null)
        {
            return;
        }
        if (isHiddenOCG(PDPropertyList.create(properties)))
        {
            nestedHiddenOCGCount = 1;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void endMarkedContentSequence()
    {
        if (nestedHiddenOCGCount > 0)
        {
            nestedHiddenOCGCount--;
        }
    }

    private boolean isContentRendered()
    {
        return nestedHiddenOCGCount <= 0;
    }

    private boolean isHiddenOCG(PDPropertyList propertyList)
    {
        return isHiddenOCG(propertyList, 0);
    }

    private boolean isHiddenOCG(PDPropertyList propertyList, int depth)
    {
        if (depth > 32)
        {
            return false;
        }
        if (propertyList instanceof PDOptionalContentGroup)
        {
            PDOptionalContentGroup group = (PDOptionalContentGroup) propertyList;
            RenderState printState = group.getRenderState(destination);
            if (printState == null)
            {
                if (!getRenderer().isGroupEnabled(group))
                {
                    return true;
                }
            }
            else if (RenderState.OFF.equals(printState))
            {
                return true;
            }
        }
        else if (propertyList instanceof PDOptionalContentMembershipDictionary)
        {
            return isHiddenOCMD((PDOptionalContentMembershipDictionary) propertyList, depth);
        }
        return false;
    }

    private boolean isHiddenOCMD(PDOptionalContentMembershipDictionary ocmd, int depth)
    {
        COSArray veArray = ocmd.getCOSObject().getCOSArray(COSName.VE);
        if (veArray != null && veArray.size() > 0)
        {
            return isHiddenVisibilityExpression(veArray, depth);
        }
        List<PDPropertyList> oCGs = ocmd.getOCGs();
        if (oCGs.isEmpty())
        {
            return false;
        }
        List<Boolean> visibles = new ArrayList<Boolean>(oCGs.size());
        for (PDPropertyList prop : oCGs)
        {
            visibles.add(!isHiddenOCG(prop, depth + 1));
        }
        COSName visibilityPolicy = ocmd.getVisibilityPolicy();
        // visible if any of the entries in OCGs are OFF
        if (COSName.ANY_OFF.equals(visibilityPolicy))
        {
            for (boolean visible : visibles)
            {
                if (!visible)
                {
                    return false;
                }
            }
            return true;
        }
        // visible only if all of the entries in OCGs are ON
        if (COSName.ALL_ON.equals(visibilityPolicy))
        {
            for (boolean visible : visibles)
            {
                if (!visible)
                {
                    return true;
                }
            }
            return false;
        }
        // visible only if all of the entries in OCGs are OFF
        if (COSName.ALL_OFF.equals(visibilityPolicy))
        {
            for (boolean visible : visibles)
            {
                if (visible)
                {
                    return true;
                }
            }
            return false;
        }
        // visible if any of the entries in OCGs are ON
        // AnyOn is default
        for (boolean visible : visibles)
        {
            if (visible)
            {
                return false;
            }
        }
        return true;
    }

    private boolean isHiddenVisibilityExpression(COSArray expression, int depth)
    {
        if (expression.size() < 2 || depth > 32)
        {
            return false;
        }
        String operator = expression.getName(0);
        boolean and = "And".equals(operator);
        boolean or = "Or".equals(operator);
        if (!and && !or && !("Not".equals(operator) && expression.size() == 2))
        {
            return false;
        }
        for (int i = 1; i < expression.size(); i++)
        {
            COSBase item = expression.getObject(i);
            boolean hidden;
            if (item instanceof COSArray)
            {
                hidden = isHiddenVisibilityExpression((COSArray) item, depth + 1);
            }
            else if (item instanceof COSDictionary)
            {
                hidden = isHiddenOCG(PDPropertyList.create((COSDictionary) item), depth + 1);
            }
            else
            {
                continue;
            }
            if (!and && !or)
            {
                return !hidden;
            }
            if (and && hidden || or && !hidden)
            {
                return hidden;
            }
        }
        return or;
    }
}
