package com.tom_roush.pdfbox.pdmodel.graphics.image;

import java.io.IOException;

import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColorSpace;

/**
 * Interleaved image samples before color conversion, masking or PDF Decode mapping.
 * Pixels are stored left to right, starting at the top. Each row starts on a byte boundary.
 * Samples smaller than a byte are packed most significant bit first. Sixteen-bit samples
 * are unsigned big-endian values. Component order follows the PDF color space.
 */
public final class RawImageRaster
{
    private final int width;
    private final int height;
    private final PDColorSpace colorSpace;
    private final int components;
    private final int bits;
    private final int stride;
    private final byte[] data;

    RawImageRaster(int width, int height, PDColorSpace colorSpace, int bits) throws IOException
    {
        this.width = width;
        this.height = height;
        this.colorSpace = colorSpace;
        this.components = colorSpace.getNumberOfComponents();
        this.bits = bits;
        if (width <= 0 || height <= 0 || components <= 0 || components > 32 ||
            bits != 1 && bits != 2 && bits != 4 && bits != 8 && bits != 16)
        {
            throw new IOException("Invalid raster dimensions or sample format");
        }
        long rowBytes = ((long) width * components * bits + 7) / 8;
        long limit = Math.min(Integer.MAX_VALUE - 8L, Runtime.getRuntime().maxMemory());
        if (rowBytes > limit / height)
        {
            throw new IOException("Image raster too large");
        }
        stride = (int) rowBytes;
        data = new byte[stride * height];
    }

    public int getWidth()
    {
        return width;
    }

    public int getHeight()
    {
        return height;
    }

    public int getNumBands()
    {
        return components;
    }

    public PDColorSpace getColorSpace()
    {
        return colorSpace;
    }

    public int getBitsPerComponent()
    {
        return bits;
    }

    /** Number of bytes between consecutive rows, including padding. */
    public int getRowBytes()
    {
        return stride;
    }

    /** The writable packed samples of this raster. Changes do not modify the PDF. */
    public byte[] getData()
    {
        return data;
    }

    /** Returns one unsigned component in its original bit depth. */
    public int getSample(int x, int y, int band)
    {
        if (x < 0 || x >= width || y < 0 || y >= height || band < 0 || band >= components)
        {
            throw new IndexOutOfBoundsException();
        }
        long bit = ((long) x * components + band) * bits;
        int index = y * stride + (int) (bit >>> 3);
        if (bits == 16)
        {
            return ((data[index] & 255) << 8) | (data[index + 1] & 255);
        }
        return (data[index] >>> (8 - bits - ((int) bit & 7))) & ((1 << bits) - 1);
    }
}
