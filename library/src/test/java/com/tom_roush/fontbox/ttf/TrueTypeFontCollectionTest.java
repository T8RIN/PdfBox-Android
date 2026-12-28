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

import com.tom_roush.pdfbox.io.IOUtils;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;

public class TrueTypeFontCollectionTest
{
    @Test
    public void testNumberOfFonts()
    {
        byte[] payload = { 0x74, 0x74, 0x63, 0x66, 0x00, 0x00, 0x00, 0x00, 0x7F, (byte) 0xFF,
            (byte) 0xFF, (byte) 0xFF };
        assertThrows(IOException.class, () -> new TrueTypeCollection(new ByteArrayInputStream(payload)));
    }

    @Test
    public void testNameLookupDoesNotLoadOutlines() throws IOException
    {
        // A one-face TTC has a 16-byte header. Offsets inside the face are relative to the file.
        byte[] face;
        try (InputStream input = getClass().getResourceAsStream("/fontbox/ttf/LiberationSans-Regular.ttf"))
        {
            face = IOUtils.toByteArray(input);
        }
        int header = 16;
        ByteBuffer data = ByteBuffer.allocate(header + face.length);
        data.putInt(0x74746366).putInt(0x00010000).putInt(1).putInt(header).put(face);
        int tables = data.getShort(header + 4);
        for (int i = 0; i < tables; i++)
        {
            int offset = header + 12 + i * 16 + 8;
            data.putInt(offset, data.getInt(offset) + header);
        }

        try (TrueTypeCollection ttc = new TrueTypeCollection(new ByteArrayInputStream(data.array())))
        {
            ttc.processAllFonts(font -> {
                assertEquals("LiberationSans", font.getName());
                assertFalse(font.getTableMap().get(GlyphTable.TAG).getInitialized());
            });
            TrueTypeFont font = ttc.getFontByName("LiberationSans");
            assertNotNull(font);
            assertFalse(font.getTableMap().get(GlyphTable.TAG).getInitialized());
            assertNotNull(font.getGlyph().getGlyph(font.getUnicodeCmapLookup().getGlyphId('A')));
        }
    }
}
