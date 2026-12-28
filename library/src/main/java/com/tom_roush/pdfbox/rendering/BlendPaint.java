package com.tom_roush.pdfbox.rendering;

import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.os.Build;

import com.tom_roush.pdfbox.pdmodel.graphics.blend.BlendMode;

/** Maps the PDF blend mode to the available Canvas compositor. */
final class BlendPaint
{
    private BlendPaint()
    {
    }

    static void apply(Paint paint, BlendMode mode)
    {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        {
            paint.setBlendMode(mode == BlendMode.NORMAL ? null : toAndroid(mode));
        }
        else if (mode == BlendMode.NORMAL)
        {
            paint.setXfermode(null);
        }
        else
        {
            PorterDuff.Mode porterDuff;
            if (mode == BlendMode.MULTIPLY)
            {
                porterDuff = PorterDuff.Mode.MULTIPLY;
            }
            else if (mode == BlendMode.SCREEN)
            {
                porterDuff = PorterDuff.Mode.SCREEN;
            }
            else if (mode == BlendMode.OVERLAY)
            {
                porterDuff = PorterDuff.Mode.OVERLAY;
            }
            else if (mode == BlendMode.DARKEN)
            {
                porterDuff = PorterDuff.Mode.DARKEN;
            }
            else if (mode == BlendMode.LIGHTEN)
            {
                porterDuff = PorterDuff.Mode.LIGHTEN;
            }
            else
            {
                porterDuff = PorterDuff.Mode.SRC_OVER;
            }
            paint.setXfermode(new PorterDuffXfermode(porterDuff));
        }
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.Q)
    private static android.graphics.BlendMode toAndroid(BlendMode mode)
    {
        switch (mode.getCOSName().getName())
        {
            case "Multiply": return android.graphics.BlendMode.MULTIPLY;
            case "Screen": return android.graphics.BlendMode.SCREEN;
            case "Overlay": return android.graphics.BlendMode.OVERLAY;
            case "Darken": return android.graphics.BlendMode.DARKEN;
            case "Lighten": return android.graphics.BlendMode.LIGHTEN;
            case "ColorDodge": return android.graphics.BlendMode.COLOR_DODGE;
            case "ColorBurn": return android.graphics.BlendMode.COLOR_BURN;
            case "HardLight": return android.graphics.BlendMode.HARD_LIGHT;
            case "SoftLight": return android.graphics.BlendMode.SOFT_LIGHT;
            case "Difference": return android.graphics.BlendMode.DIFFERENCE;
            case "Exclusion": return android.graphics.BlendMode.EXCLUSION;
            case "Hue": return android.graphics.BlendMode.HUE;
            case "Saturation": return android.graphics.BlendMode.SATURATION;
            case "Color": return android.graphics.BlendMode.COLOR;
            case "Luminosity": return android.graphics.BlendMode.LUMINOSITY;
            default: return android.graphics.BlendMode.SRC_OVER;
        }
    }
}
