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
package com.tom_roush.fontbox.ttf;

import static java.util.Arrays.asList;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;

import com.tom_roush.fontbox.ttf.model.GsubData;
import com.tom_roush.fontbox.ttf.model.Language;
import com.tom_roush.pdfbox.io.RandomAccessRead;
import com.tom_roush.pdfbox.io.RandomAccessReadBufferedFile;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * A bunch of tests on {@link GlyphSubstitutionTable} for {@code LiberationSans-Regular} font
 *
 * @author Vladimir Plizga
 */
public class GlyphSubstitutionTableLiberationFontTest
{

    private OpenTypeFont font;

    @Before
    public void setUp() throws IOException
    {
        OTFParser otfParser = new OTFParser();
        String fontPath = "src/test/resources/fontbox/ttf/LiberationSans-Regular.ttf";
        try (RandomAccessRead fontFile = new RandomAccessReadBufferedFile(fontPath))
        {
            font = otfParser.parse(fontFile);
        }
    }

    @After
    public void tearDown() throws IOException
    {
        font.close();
    }

    @Test
    public void getGsubDataDefault() throws IOException
    {
        // given

        // when
        GsubData gsubData = font.getGsubData();

        // then
        assertEquals("latn", gsubData.getActiveScriptName());
    }

    @Test
    public void getGsubDataForUnsupportedScriptTag() throws IOException
    {
        // given
        GlyphSubstitutionTable gsub = font.getGsub();

        // when
        GsubData gsubData = gsub.getGsubData("<some_non_existent_script_tag>");

        // then
        assertNull(gsubData);
    }

    @Test
    public void testGetGsubDataForCyrillic() throws IOException
    {
        // given
        GlyphSubstitutionTable gsub = font.getGsub();
        String cyrillicScriptTag = "cyrl";
        List<String> expectedFeatures = asList("subs", "sups");

        // when
        GsubData cyrillicGsubData = gsub.getGsubData(cyrillicScriptTag);

        // then
        assertNotNull(cyrillicGsubData);
        assertEquals(cyrillicScriptTag, cyrillicGsubData.getActiveScriptName());
        assertEquals(new HashSet<>(expectedFeatures), cyrillicGsubData.getSupportedFeatures());
    }

    @Test
    public void getSupportedScriptTags() throws IOException
    {
        // given
        GlyphSubstitutionTable gsub = font.getGsub();
        List<String> expectedSet = asList("DFLT", "bopo", "copt", "cyrl", "grek", "hebr", "latn");

        // when
        Set<String> supportedScriptTags = gsub.getSupportedScriptTags();

        // then
        assertEquals(new HashSet<>(expectedSet), supportedScriptTags);
    }

    @Test
    public void checkGsubDataLoadingForAllSupportedScripts() throws IOException
    {
        for (String scriptTag : font.getGsub().getSupportedScriptTags())
        {
            checkGsubData(scriptTag);
        }
    }

    private void checkGsubData(String scriptTag) throws IOException
    {
        // given
        GlyphSubstitutionTable gsub = font.getGsub();

        // when
        GsubData gsubData = gsub.getGsubData(scriptTag);

        // then
        assertNotNull(gsubData);
        assertNotSame(GsubData.NO_DATA_FOUND, gsubData);

        assertEquals(Language.UNSPECIFIED, gsubData.getLanguage());
        assertEquals(scriptTag, gsubData.getActiveScriptName());
    }

}
