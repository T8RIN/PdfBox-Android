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
package com.tom_roush.pdfbox.pdfwriter;

import com.tom_roush.pdfbox.Loader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText;
import com.tom_roush.pdfbox.pdfwriter.compress.CompressParameters;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class IncrementalSaveTest
{
    @Test
    public void compressedObjects() throws IOException
    {
        checkRevisions(CompressParameters.DEFAULT_COMPRESSION, 1.6f);
    }

    @Test
    public void classicXrefTable() throws IOException
    {
        checkRevisions(CompressParameters.NO_COMPRESSION, 1.4f);
    }

    private void checkRevisions(CompressParameters compression, float version) throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            document.addPage(new PDPage());
            document.save(output, compression);
        }

        byte[] original = output.toByteArray();
        output.reset();
        try (PDDocument document = Loader.loadPDF(original))
        {
            assertEquals(version, document.getVersion(), 0);
            PDAnnotationText note = new PDAnnotationText();
            note.setContents("Résumé");
            document.getPage(0).getAnnotations().add(note);
            document.saveIncremental(output);
        }

        byte[] annotated = output.toByteArray();
        assertTrue(annotated.length > original.length);
        assertArrayEquals(original, Arrays.copyOf(annotated, original.length));
        output.reset();
        try (PDDocument document = Loader.loadPDF(annotated))
        {
            assertEquals("Résumé", document.getPage(0).getAnnotations().get(0).getContents());
            document.getPage(0).setRotation(90);
            document.getDocumentInformation().setTitle("日本語");
            document.saveIncremental(output);
        }

        byte[] rotated = output.toByteArray();
        assertTrue(rotated.length > annotated.length);
        assertArrayEquals(annotated, Arrays.copyOf(rotated, annotated.length));
        try (PDDocument document = Loader.loadPDF(rotated))
        {
            assertEquals(1, document.getNumberOfPages());
            assertEquals(90, document.getPage(0).getRotation());
            assertEquals("Résumé", document.getPage(0).getAnnotations().get(0).getContents());
            assertEquals("日本語", document.getDocumentInformation().getTitle());
        }
    }
}
