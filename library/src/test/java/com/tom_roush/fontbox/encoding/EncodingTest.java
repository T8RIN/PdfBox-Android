/*
 * Copyright 2017 The Apache Software Foundation.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.tom_roush.fontbox.encoding;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class EncodingTest
{
    @Test
    public void testStandardEncoding()
    {
        StandardEncoding standardEncoding = StandardEncoding.INSTANCE;
        // check some randomly chosen mappings
        assertEquals(".notdef", standardEncoding.getName(0));
        assertEquals("space", standardEncoding.getName(32));
        assertEquals("p", standardEncoding.getName(112));
        assertEquals("guilsinglleft", standardEncoding.getName(172));
        assertEquals(Integer.valueOf(32), standardEncoding.getCode("space"));
        assertEquals(Integer.valueOf(112), standardEncoding.getCode("p"));
        assertEquals(Integer.valueOf(172), standardEncoding.getCode("guilsinglleft"));
    }

    @Test
    public void testMacRomanEncoding()
    {
        MacRomanEncoding macRomanEncoding = MacRomanEncoding.INSTANCE;
        // check some randomly chosen mappings
        assertEquals(".notdef", macRomanEncoding.getName(0));
        assertEquals("space", macRomanEncoding.getName(32));
        assertEquals("p", macRomanEncoding.getName(112));
        assertEquals("germandbls", macRomanEncoding.getName(167));
        assertEquals(Integer.valueOf(32), macRomanEncoding.getCode("space"));
        assertEquals(Integer.valueOf(112), macRomanEncoding.getCode("p"));
        assertEquals(Integer.valueOf(167), macRomanEncoding.getCode("germandbls"));
    }

}
