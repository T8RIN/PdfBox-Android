/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class WGL4NamesTest
{

    @Test
    public void testAllNames()
    {
        String[] allNames = WGL4Names.getAllNames();
        assertNotNull(allNames);
        assertEquals(WGL4Names.NUMBER_OF_MAC_GLYPHS, allNames.length);
    }

    @Test
    public void testGetGlyphName()
    {
        assertEquals(".notdef", WGL4Names.getGlyphName(0));
        assertEquals("equal", WGL4Names.getGlyphName(32));
        assertEquals("h", WGL4Names.getGlyphName(75));
        assertEquals("Aacute", WGL4Names.getGlyphName(201));
        assertEquals("Ocircumflex", WGL4Names.getGlyphName(209));
        assertEquals("ccaron", WGL4Names.getGlyphName(256));
        assertNull(WGL4Names.getGlyphName(WGL4Names.NUMBER_OF_MAC_GLYPHS + 1));
        assertNull(WGL4Names.getGlyphName(-1));
    }

    @Test
    public void testGlyphIndices()
    {
        assertEquals(Integer.valueOf(0), WGL4Names.getGlyphIndex(".notdef"));
        assertEquals(Integer.valueOf(32), WGL4Names.getGlyphIndex("equal"));
        assertEquals(Integer.valueOf(75), WGL4Names.getGlyphIndex("h"));
        assertEquals(Integer.valueOf(201), WGL4Names.getGlyphIndex("Aacute"));
        assertEquals(Integer.valueOf(209), WGL4Names.getGlyphIndex("Ocircumflex"));
        assertEquals(Integer.valueOf(256), WGL4Names.getGlyphIndex("ccaron"));
        assertNull(WGL4Names.getGlyphIndex("INVALID"));
    }
}
