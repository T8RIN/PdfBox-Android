/**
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

// Adapted from Apache PDFBox JBIG2 ImageIO 3.0.5 for Android.
package com.tom_roush.pdfbox.jbig2;

import java.io.IOException;
import java.lang.ref.Reference;
import java.lang.ref.SoftReference;

import com.tom_roush.harmony.javax.imageio.stream.ImageInputStream;

import com.tom_roush.pdfbox.jbig2.io.SubInputStream;
import com.tom_roush.pdfbox.jbig2.segments.EndOfStripe;
import com.tom_roush.pdfbox.jbig2.segments.GenericRefinementRegion;
import com.tom_roush.pdfbox.jbig2.segments.GenericRegion;
import com.tom_roush.pdfbox.jbig2.segments.HalftoneRegion;
import com.tom_roush.pdfbox.jbig2.segments.PageInformation;
import com.tom_roush.pdfbox.jbig2.segments.PatternDictionary;
import com.tom_roush.pdfbox.jbig2.segments.Profiles;
import com.tom_roush.pdfbox.jbig2.segments.SymbolDictionary;
import com.tom_roush.pdfbox.jbig2.segments.Table;
import com.tom_roush.pdfbox.jbig2.segments.TextRegion;

/**
 * The basic class for all JBIG2 segments.
 */
public class SegmentHeader
{
    private static SegmentData newSegment(int type)
    {
        switch (type)
        {
            case 0: return new SymbolDictionary();
            case 4: return new TextRegion();
            case 6: return new TextRegion();
            case 7: return new TextRegion();
            case 16: return new PatternDictionary();
            case 20: return new HalftoneRegion();
            case 22: return new HalftoneRegion();
            case 23: return new HalftoneRegion();
            case 36: return new GenericRegion();
            case 38: return new GenericRegion();
            case 39: return new GenericRegion();
            case 40: return new GenericRefinementRegion();
            case 42: return new GenericRefinementRegion();
            case 43: return new GenericRefinementRegion();
            case 48: return new PageInformation();
            case 50: return new EndOfStripe();
            case 52: return new Profiles();
            case 53: return new Table();
            default: throw new IllegalArgumentException("Unsupported JBIG2 segment " + type);
        }
    }

    private int segmentNr;
    private int segmentType;
    private byte retainFlag;
    private int pageAssociation;
    private byte pageAssociationFieldSize;
    private SegmentHeader[] rtSegments;
    private long segmentHeaderLength;
    private long segmentDataLength;
    private long segmentDataStartOffset;
    private final SubInputStream subInputStream;

    private Reference<SegmentData> segmentData;

    SegmentHeader(JBIG2Document document, SubInputStream sis, long offset, int organisationType)
            throws IOException
    {
        this.subInputStream = sis;
        parse(document, sis, offset, organisationType);
    }

    /**
     *
     *
     * @param document
     * @param subInputStream
     * @param organisationType
     * @param offset - The offset where the segment header starts
     * @throws IOException
     */
    private void parse(JBIG2Document document, ImageInputStream subInputStream, long offset,
            int organisationType) throws IOException
    {
        subInputStream.seek(offset);

        /* 7.2.2 Segment number */
        readSegmentNumber(subInputStream);

        /* 7.2.3 Segment header flags */
        readSegmentHeaderFlag(subInputStream);

        /* 7.2.4 Amount of referred-to segments */
        int countOfRTS = readAmountOfReferredToSegments(subInputStream);

        /* 7.2.5 Referred-to segments numbers */
        int[] rtsNumbers = readReferredToSegmentsNumbers(subInputStream, countOfRTS);

        /* 7.2.6 Segment page association (Checks how big the page association field is.) */
        readSegmentPageAssociation(document, subInputStream, countOfRTS, rtsNumbers);

        /* 7.2.7 Segment data length (Contains the length of the data part (in bytes).) */
        readSegmentDataLength(subInputStream);

        readDataStartOffset(subInputStream, organisationType);
        readSegmentHeaderLength(subInputStream, offset);
    }

    /**
     * 7.2.2 Segment number
     *
     * @param subInputStream
     * @throws IOException
     */
    private void readSegmentNumber(ImageInputStream subInputStream) throws IOException
    {
        segmentNr = (int) (subInputStream.readBits(32) & 0xffffffff);
    }

    /**
     * 7.2.3 Segment header flags
     *
     * @param subInputStream
     * @throws IOException
     */
    private void readSegmentHeaderFlag(ImageInputStream subInputStream) throws IOException
    {
        // Bit 7: Retain Flag, if 1, this segment is flagged as retained
        retainFlag = (byte) subInputStream.readBit();

        // Bit 6: Size of the page association field. One byte if 0, four bytes if 1
        pageAssociationFieldSize = (byte) subInputStream.readBit();

        // Bit 5-0: Contains the values (between 0 and 62 with gaps) for segment types, specified in 7.3
        segmentType = (int) (subInputStream.readBits(6) & 0xff);
    }

    /**
     * 7.2.4 Amount of referred-to segments
     *
     * @param subInputStream
     * @return The amount of referred-to segments.
     * @throws IOException
     */
    private int readAmountOfReferredToSegments(ImageInputStream subInputStream) throws IOException
    {
        int countOfRTS = (int) (subInputStream.readBits(3) & 0xf);

        if (countOfRTS <= 4)
        {
            subInputStream.readBits(5);
        }
        else
        {
            countOfRTS = (int) subInputStream.readBits(29);
            if (countOfRTS > subInputStream.length() - subInputStream.getStreamPosition() ||
                countOfRTS > Runtime.getRuntime().maxMemory() / 16)
            {
                throw new IOException("Invalid JBIG2 segment reference count");
            }
            // Retention flags do not affect decoding in a random access stream.
            subInputStream.skipBytes((countOfRTS + 8) >> 3);
        }
        return countOfRTS;
    }

    /**
     * 7.2.5 Referred-to segments numbers
     * <p>
     * Gathers all segment numbers of referred-to segments. The segments itself are stored in the {@link #rtSegments}
     * array.
     *
     * @param subInputStream - Wrapped source data input stream.
     * @param countOfRTS - The amount of referred-to segments.
     *
     * @return An array with the segment number of all referred-to segments.
     *
     * @throws IOException
     */
    private int[] readReferredToSegmentsNumbers(ImageInputStream subInputStream, int countOfRTS)
            throws IOException
    {
        int[] rtsNumbers = new int[countOfRTS];

        if (countOfRTS > 0)
        {
            short rtsSize = 1;
            if (segmentNr > 256)
            {
                rtsSize = 2;
                if (segmentNr > 65536)
                {
                    rtsSize = 4;
                }
            }

            rtSegments = new SegmentHeader[countOfRTS];

            for (int i = 0; i < countOfRTS; i++)
            {
                rtsNumbers[i] = (int) (subInputStream.readBits(rtsSize << 3) & 0xffffffff);
            }
        }

        return rtsNumbers;
    }

    /**
     * 7.2.6 Segment page association
     *
     * @param document
     * @param subInputStream
     * @param countOfRTS
     * @param rtsNumbers
     * @throws IOException
     */
    private void readSegmentPageAssociation(JBIG2Document document, ImageInputStream subInputStream,
            int countOfRTS, int[] rtsNumbers) throws IOException
    {
        if (pageAssociationFieldSize == 0)
        {
            // Short format
            pageAssociation = (short) (subInputStream.readBits(8) & 0xff);
        }
        else
        {
            // Long format
            pageAssociation = (int) (subInputStream.readBits(32) & 0xffffffff);
        }

        if (countOfRTS > 0)
        {
            final JBIG2Page page = document.getPage(pageAssociation);
            for (int i = 0; i < countOfRTS; i++)
            {
                rtSegments[i] = (null != page ? page.getSegment(rtsNumbers[i])
                        : document.getGlobalSegment(rtsNumbers[i]));
            }
        }
    }

    /**
     * 7.2.7 Segment data length
     * <p>
     * Contains the length of the data part in bytes.
     *
     * @param subInputStream
     * @throws IOException
     */
    private void readSegmentDataLength(ImageInputStream subInputStream) throws IOException
    {
        segmentDataLength = (subInputStream.readBits(32) & 0xffffffff);
    }

    /**
     * Sets the offset only if organization type is SEQUENTIAL. If random, data starts after segment headers and can be
     * determined when all segment headers are parsed and allocated.
     *
     * @param subInputStream
     * @param organisationType
     * @throws IOException
     */
    private void readDataStartOffset(ImageInputStream subInputStream, int organisationType)
            throws IOException
    {
        if (organisationType == JBIG2Document.SEQUENTIAL)
        {
            segmentDataStartOffset = subInputStream.getStreamPosition();
        }
    }

    private void readSegmentHeaderLength(ImageInputStream subInputStream, long offset)
            throws IOException
    {
        segmentHeaderLength = subInputStream.getStreamPosition() - offset;
    }

    public int getSegmentNr()
    {
        return segmentNr;
    }

    public int getSegmentType()
    {
        return segmentType;
    }

    public long getSegmentHeaderLength()
    {
        return segmentHeaderLength;
    }

    public long getSegmentDataLength()
    {
        return segmentDataLength;
    }

    public long getSegmentDataStartOffset()
    {
        return segmentDataStartOffset;
    }

    public void setSegmentDataStartOffset(long segmentDataStartOffset)
    {
        this.segmentDataStartOffset = segmentDataStartOffset;
    }

    public SegmentHeader[] getRtSegments()
    {
        return rtSegments;
    }

    public int getPageAssociation()
    {
        return pageAssociation;
    }

    public short getRetainFlag()
    {
        return retainFlag;
    }

    /**
     * Creates and returns a new {@link SubInputStream} that provides the data part of this segment. It is a clipped
     * view of the source input stream.
     *
     * @return The {@link SubInputStream} that represents the data part of the segment.
     */
    public SubInputStream getDataInputStream()
    {
        return new SubInputStream(subInputStream, segmentDataStartOffset, segmentDataLength);
    }

    /**
     * Retrieves the segments' data part.
     *
     * @return Retrieved {@link SegmentData} instance.
     */
    public SegmentData getSegmentData()
    {
        SegmentData segmentDataPart = null;

        if (null != segmentData)
        {
            segmentDataPart = segmentData.get();
        }

        if (null == segmentDataPart)
        {
            segmentDataPart = newSegment(segmentType);
            try
            {
                segmentDataPart.init(this, getDataInputStream());

                segmentData = new SoftReference<SegmentData>(segmentDataPart);
            }
            catch (Exception e)
            {
                throw new RuntimeException("Cannot decode segment " + segmentDataPart.getClass().getSimpleName() +
                        " because of " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
            }
        }

        return segmentDataPart;
    }

    public void cleanSegmentData()
    {
        if (segmentData != null)
        {
            segmentData = null;
        }
    }

    @Override
    public String toString()
    {
        StringBuilder stringBuilder = new StringBuilder();

        if (rtSegments != null)
        {
            for (SegmentHeader s : rtSegments)
            {
                stringBuilder.append(s.segmentNr).append(" ");
            }
        }
        else
        {
            stringBuilder.append("none");
        }

        return "\n#SegmentNr: " + segmentNr //
                + "\n SegmentType: " + segmentType //
                + "\n PageAssociation: " + pageAssociation //
                + "\n Referred-to segments: " + stringBuilder.toString() //
                + "\n"; //
    }
}
