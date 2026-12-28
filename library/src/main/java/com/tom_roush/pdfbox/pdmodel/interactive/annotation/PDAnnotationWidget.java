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
package com.tom_roush.pdfbox.pdmodel.interactive.annotation;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import com.tom_roush.pdfbox.android.PDFBoxLog;
import com.tom_roush.pdfbox.cos.COSArray;
import com.tom_roush.pdfbox.cos.COSBase;
import com.tom_roush.pdfbox.cos.COSDictionary;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.cos.COSNumber;
import com.tom_roush.pdfbox.cos.COSStream;
import com.tom_roush.pdfbox.pdmodel.PDAppearanceContentStream;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionFactory;
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDAnnotationAdditionalActions;
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDAction;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTerminalField;

/**
 * This is the class that represents a widget annotation. This represents the
 * appearance of a field and manages user interactions. A field may have several
 * widget annotations, which may be on several pages.
 *
 * @author Ben Litchfield
 */
public class PDAnnotationWidget extends PDAnnotation
{
    /**
     * The type of annotation.
     */
    public static final String SUB_TYPE = "Widget";

    private PDAppearanceStream borderAppearance;

    /**
     * Constructor.
     */
    public PDAnnotationWidget()
    {
        getCOSObject().setName(COSName.SUBTYPE, SUB_TYPE);
    }

    /**
     * Creates a PDWidget from a COSDictionary, expected to be a correct object definition for a field in PDF.
     *
     * @param field the PDF object to represent as a field.
     */
    public PDAnnotationWidget(COSDictionary field)
    {
        super(field);
        getCOSObject().setName(COSName.SUBTYPE, SUB_TYPE);
    }

    @Override
    public PDAppearanceStream getNormalAppearanceStream()
    {
        return getCOSObject().containsKey(COSName.AP) ? super.getNormalAppearanceStream() : borderAppearance;
    }

    /**
     * A button without an appearance may still have a visible border. Keep this fallback on
     * the widget wrapper so rendering never adds an /AP or changes the button's selected state.
     */
    @Override
    public void constructAppearances(PDDocument document)
    {
        borderAppearance = null;
        if (isHidden() || isInvisible() || isNoView() || getCOSObject().containsKey(COSName.AP)
                || !isButton())
        {
            return;
        }
        PDRectangle rect = getRectangle();
        if (rect == null)
        {
            return;
        }
        // ISO 32000-1, 12.5.4: /BS takes precedence over /Border. Draw inside the rectangle.
        PDBorderStyleDictionary style = getBorderStyle();
        COSArray border = getBorder();
        COSBase borderWidth = border.getObject(2);
        float width = borderWidth instanceof COSNumber ? ((COSNumber) borderWidth).floatValue() : 0;
        if (style != null)
        {
            width = style.getWidth();
        }
        if (!(width > 0) || rect.getWidth() <= width || rect.getHeight() <= width
                || !Float.isFinite(rect.getWidth()) || !Float.isFinite(rect.getHeight()))
        {
            return;
        }
        COSDictionary mk = getCOSObject().getCOSDictionary(COSName.MK);
        COSArray color = mk != null ? mk.getCOSArray(COSName.BC) : null;
        if (color != null && color.size() != 1 && color.size() != 3 && color.size() != 4)
        {
            // An empty /BC specifies a transparent border.
            return;
        }

        PDAppearanceStream appearance = new PDAppearanceStream(new COSStream());
        appearance.setBBox(new PDRectangle(rect.getWidth(), rect.getHeight()));
        try (PDAppearanceContentStream stream = new PDAppearanceContentStream(appearance))
        {
            stream.setBorderLine(width, style, border);
            stream.setStrokingColor(color == null ? new float[] { 0 } : color.toFloatArray());
            if (style != null && PDBorderStyleDictionary.STYLE_UNDERLINE.equals(style.getStyle()))
            {
                stream.moveTo(0, width / 2);
                stream.lineTo(rect.getWidth(), width / 2);
            }
            else
            {
                stream.addRect(width / 2, width / 2, rect.getWidth() - width, rect.getHeight() - width);
            }
            stream.stroke();
        }
        catch (IOException e)
        {
            PDFBoxLog.getLog(PDAnnotationWidget.class).warn("Could not draw widget border", e);
            return;
        }
        borderAppearance = appearance;
    }

    private boolean isButton()
    {
        Set<COSDictionary> seen = new HashSet<>();
        COSDictionary field = getCOSObject();
        while (field != null && seen.add(field))
        {
            COSName type = field.getCOSName(COSName.FT);
            if (type != null)
            {
                return COSName.BTN.equals(type);
            }
            field = field.getCOSDictionary(COSName.PARENT);
        }
        return false;
    }

    /**
     * Returns the highlighting mode. Default value: <code>I</code>
     * <dl>
     * <dt><code>N</code></dt>
     * <dd>(None) No highlighting.</dd>
     * <dt><code>I</code></dt>
     * <dd>(Invert) Invert the contents of the annotation rectangle.</dd>
     * <dt><code>O</code></dt>
     * <dd>(Outline) Invert the annotation's border.</dd>
     * <dt><code>P</code></dt>
     * <dd>(Push) Display the annotation's down appearance, if any. If no down appearance is defined, the contents of
     * the annotation rectangle shall be offset to appear as if it were pushed below the surface of the page</dd>
     * <dt><code>T</code></dt>
     * <dd>(Toggle) Same as <code>P</code> (which is preferred).</dd>
     * </dl>
     *
     * @return the highlighting mode
     */
    public String getHighlightingMode()
    {
        return getCOSObject().getNameAsString(COSName.H, "I");
    }

    /**
     * Sets the highlighting mode.
     * <dl>
     * <dt><code>N</code></dt>
     * <dd>(None) No highlighting.</dd>
     * <dt><code>I</code></dt>
     * <dd>(Invert) Invert the contents of the annotation rectangle.</dd>
     * <dt><code>O</code></dt>
     * <dd>(Outline) Invert the annotation's border.</dd>
     * <dt><code>P</code></dt>
     * <dd>(Push) Display the annotation's down appearance, if any. If no down appearance is defined, the contents of
     * the annotation rectangle shall be offset to appear as if it were pushed below the surface of the page</dd>
     * <dt><code>T</code></dt>
     * <dd>(Toggle) Same as <code>P</code> (which is preferred).</dd>
     * </dl>
     *
     * @param highlightingMode the highlighting mode the defined values
     */
    public void setHighlightingMode(String highlightingMode)
    {
        if ((highlightingMode == null) || "N".equals(highlightingMode)
                || "I".equals(highlightingMode) || "O".equals(highlightingMode)
                || "P".equals(highlightingMode) || "T".equals(highlightingMode))
        {
            this.getCOSObject().setName(COSName.H, highlightingMode);
        }
        else
        {
            throw new IllegalArgumentException("Valid values for highlighting mode are "
                    + "'N', 'N', 'O', 'P' or 'T'");
        }
    }

    /**
     * Returns the appearance characteristics dictionary.
     *
     * @return the appearance characteristics dictionary
     */
    public PDAppearanceCharacteristicsDictionary getAppearanceCharacteristics()
    {
        COSDictionary mk = getCOSObject().getCOSDictionary(COSName.MK);
        return mk != null ? new PDAppearanceCharacteristicsDictionary(mk) : null;
    }

    /**
     * Sets the appearance characteristics dictionary.
     *
     * @param appearanceCharacteristics the appearance characteristics dictionary
     */
    public void setAppearanceCharacteristics(
            PDAppearanceCharacteristicsDictionary appearanceCharacteristics)
    {
        getCOSObject().setItem(COSName.MK, appearanceCharacteristics);
    }

    /**
     * Get the action to be performed when this annotation is to be activated.
     *
     * @return The action to be performed when this annotation is activated.
     */
    public PDAction getAction()
    {
        COSDictionary action = getCOSObject().getCOSDictionary(COSName.A);
        return action != null ? PDActionFactory.createAction(action) : null;
    }

    /**
     * Set the annotation action. As of PDF 1.6 this is only used for Widget Annotations
     *
     * @param action The annotation action.
     */
    public void setAction(PDAction action)
    {
        this.getCOSObject().setItem(COSName.A, action);
    }

    /**
     * Get the additional actions for this field. This will return null if there are no additional actions for this
     * field. As of PDF 1.6 this is only used for Widget Annotations.
     *
     * @return The actions of the field.
     */
    public PDAnnotationAdditionalActions getActions()
    {
        COSDictionary actions = getCOSObject().getCOSDictionary(COSName.AA);
        return actions != null ? new PDAnnotationAdditionalActions(actions) : null;
    }

    /**
     * Set the actions of the field.
     *
     * @param actions The field actions.
     */
    public void setActions(PDAnnotationAdditionalActions actions)
    {
        this.getCOSObject().setItem(COSName.AA, actions);
    }

    /**
     * This will set the border style dictionary, specifying the width and dash pattern used in drawing the line.
     *
     * @param bs the border style dictionary to set.
     *
     */
    public void setBorderStyle(PDBorderStyleDictionary bs)
    {
        getCOSObject().setItem(COSName.BS, bs);
    }

    /**
     * This will retrieve the border style dictionary, specifying the width and dash pattern used in drawing the line.
     *
     * @return the border style dictionary.
     */
    public PDBorderStyleDictionary getBorderStyle()
    {
        COSDictionary bs = getCOSObject().getCOSDictionary(COSName.BS);
        return bs != null ? new PDBorderStyleDictionary(bs) : null;
    }

    // TODO where to get acroForm from?
    // public PDField getParent() throws IOException
    // {
    // COSBase parent = this.getCOSObject().getDictionaryObject(COSName.PARENT);
    // if (parent instanceof COSDictionary)
    // {
    // PDAcroForm acroForm = null;
    // return PDFieldFactory.createField(acroForm, (COSDictionary) parent);
    // }
    // return null;
    // }

    /**
     * Set the parent field of a widget annotation. This is only required if this widget annotation
     * is one of multiple children in a field, and not to be set otherwise. You will usually not
     * need this, because in most cases, fields have only one widget and share a common dictionary.
     * A usage can be found in the CreateMultiWidgetsForm example.
     *
     * @param field the parent field.
     * @throws IllegalArgumentException if setParent() was called for a field that shares a
     * dictionary with its only widget.
     */
    public void setParent(PDTerminalField field)
    {
        if (getCOSObject().equals(field.getCOSObject()))
        {
            throw new IllegalArgumentException("setParent() is not to be called for a field that shares a dictionary with its only widget");
        }
        getCOSObject().setItem(COSName.PARENT, field);
    }
}
