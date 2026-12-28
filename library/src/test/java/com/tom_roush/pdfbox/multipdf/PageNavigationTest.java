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
package com.tom_roush.pdfbox.multipdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.List;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationPopup;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class PageNavigationTest
{
    @Test
    public void appendClonesOpenActionAndBookmarkDestinations() throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument target = new PDDocument())
        {
            addBookmarkedPage(target, "Cover");
            try (PDDocument source = new PDDocument())
            {
                addBookmarkedPage(source, "Chapter");
                PDPage end = addBookmarkedPage(source, "End");
                PDActionGoTo action = new PDActionGoTo();
                action.setDestination(destination(end));
                source.getDocumentCatalog().setOpenAction(action);

                new PDFMergerUtility().appendDocument(target, source);
                assertEquals(end, ((PDPageDestination) action.getDestination()).getPage());
            }
            target.save(output);
        }
        try (PDDocument document = Loader.loadPDF(output.toByteArray()))
        {
            PDActionGoTo action = (PDActionGoTo) document.getDocumentCatalog().getOpenAction();
            assertEquals(document.getPage(2), ((PDPageDestination) action.getDestination()).getPage());
            PDDocumentOutline outline = document.getDocumentCatalog().getDocumentOutline();
            PDOutlineItem chapter = outline.getFirstChild().getNextSibling();
            assertEquals("Chapter", chapter.getTitle());
            assertEquals(document.getPage(1), chapter.findDestinationPage(document));
            assertEquals(document.getPage(2), outline.getLastChild().findDestinationPage(document));
        }
    }

    @Test
    public void repeatedSiblingEndsBookmarkIteration() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            addBookmarkedPage(document, "Cover");
            addBookmarkedPage(document, "Chapter");
            addBookmarkedPage(document, "End");
            PDDocumentOutline outline = document.getDocumentCatalog().getDocumentOutline();
            PDOutlineItem chapter = outline.getFirstChild().getNextSibling();
            outline.getLastChild().getCOSObject().setItem(COSName.NEXT, chapter);

            Iterator<PDOutlineItem> children = outline.children().iterator();
            assertEquals("Cover", children.next().getTitle());
            assertEquals("Chapter", children.next().getTitle());
            assertEquals("End", children.next().getTitle());
            assertFalse(children.hasNext());
        }
    }

    @Test
    public void splitKeepsOnlyDestinationsWithinTheSelectedPages() throws IOException
    {
        // PDFBOX-5928
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument source = new PDDocument())
        {
            PDPage first = new PDPage();
            PDPage second = new PDPage();
            PDPage third = new PDPage();
            source.addPage(first);
            source.addPage(second);
            source.addPage(third);

            PDAnnotationLink internal = new PDAnnotationLink();
            internal.setPage(first);
            internal.setDestination(destination(second));
            first.getAnnotations().add(internal);
            PDActionGoTo action = new PDActionGoTo();
            action.setDestination(destination(third));
            PDAnnotationLink outside = new PDAnnotationLink();
            outside.setAction(action);
            first.getAnnotations().add(outside);

            Splitter splitter = new Splitter();
            splitter.setSplitAtPage(2);
            splitter.setEndPage(2);
            try (PDDocument part = splitter.split(source).get(0))
            {
                part.save(output);
            }
            assertEquals(first, internal.getPage());
            assertEquals(second, ((PDPageDestination) internal.getDestination()).getPage());
            assertEquals(third, ((PDPageDestination) action.getDestination()).getPage());
        }
        try (PDDocument part = Loader.loadPDF(output.toByteArray()))
        {
            assertEquals(2, part.getNumberOfPages());
            List<PDAnnotation> links = part.getPage(0).getAnnotations();
            PDAnnotationLink internal = (PDAnnotationLink) links.get(0);
            assertEquals(part.getPage(0), internal.getPage());
            assertEquals(part.getPage(1), ((PDPageDestination) internal.getDestination()).getPage());
            PDActionGoTo action = (PDActionGoTo) ((PDAnnotationLink) links.get(1)).getAction();
            assertNull(((PDPageDestination) action.getDestination()).getPage());
        }
    }

    @Test
    public void splitRelinksPopupToTheCopiedNote() throws IOException
    {
        try (PDDocument source = new PDDocument())
        {
            PDPage page = new PDPage();
            source.addPage(page);
            PDAnnotationText note = new PDAnnotationText();
            PDAnnotationPopup popup = new PDAnnotationPopup();
            popup.setPage(page);
            popup.setParent(note);
            note.setPopup(popup);
            page.getAnnotations().add(note);

            // Some files reference the popup only from its parent, outside /Annots.
            try (PDDocument part = new Splitter().split(source).get(0))
            {
                PDAnnotationText copy = (PDAnnotationText) part.getPage(0).getAnnotations().get(0);
                assertNotSame(note.getCOSObject(), copy.getCOSObject());
                assertSame(copy.getCOSObject(), copy.getPopup().getParent().getCOSObject());
                assertEquals(part.getPage(0), copy.getPopup().getPage());
                assertEquals(page, popup.getPage());
            }
        }
    }

    private PDPage addBookmarkedPage(PDDocument document, String title)
    {
        PDDocumentOutline outline = document.getDocumentCatalog().getDocumentOutline();
        if (outline == null)
        {
            outline = new PDDocumentOutline();
            document.getDocumentCatalog().setDocumentOutline(outline);
        }
        PDPage page = new PDPage();
        document.addPage(page);
        PDOutlineItem item = new PDOutlineItem();
        item.setTitle(title);
        item.setDestination(page);
        outline.addLast(item);
        return page;
    }

    private PDPageFitDestination destination(PDPage page)
    {
        PDPageFitDestination destination = new PDPageFitDestination();
        destination.setPage(page);
        return destination;
    }
}
