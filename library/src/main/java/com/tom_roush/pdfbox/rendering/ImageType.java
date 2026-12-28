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

/**
 * Image type for rendering.
 */
public enum ImageType
{
    /** Black or white, stored as opaque pixels. */
    BINARY,
    /** Shades of gray, stored as opaque pixels. */
    GRAY,
    /** Red, green, blue. */
    RGB,
    /** Alpha, red, green, blue. */
    ARGB,
    /** Android bitmaps expose RGB and BGR in the same packed pixel format. */
    BGR
}
