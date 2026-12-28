package com.tom_roush.pdfbox.android;

import android.util.Log;

import java.util.logging.Level;
import java.util.logging.Logger;

/** Android logging for the PDFBox and FontBox components. */
public final class PDFBoxLog
{
    private static final String TAG = "PdfBox-Android";
    // FontBox and the parser can also run on a host JVM, where android.util.Log is a stub.
    private static final boolean ANDROID = "Dalvik".equals(System.getProperty("java.vm.name"));
    private static final Logger JVM_LOG = ANDROID ? null : Logger.getLogger(TAG);
    private final String prefix;

    private PDFBoxLog(Class<?> type)
    {
        prefix = type.getSimpleName() + ": ";
    }

    public static PDFBoxLog getLog(Class<?> type)
    {
        return new PDFBoxLog(type);
    }

    public boolean isTraceEnabled()
    {
        return PDFBoxConfig.isDebugEnabled() && (ANDROID ? Log.isLoggable(TAG, Log.VERBOSE)
                : JVM_LOG.isLoggable(Level.FINEST));
    }

    public boolean isDebugEnabled()
    {
        return PDFBoxConfig.isDebugEnabled() || (ANDROID ? Log.isLoggable(TAG, Log.DEBUG)
                : JVM_LOG.isLoggable(Level.FINE));
    }

    public boolean isWarnEnabled()
    {
        return ANDROID ? Log.isLoggable(TAG, Log.WARN) : JVM_LOG.isLoggable(Level.WARNING);
    }

    public void trace(Object message)
    {
        if (isTraceEnabled())
        {
            if (ANDROID)
            {
                Log.v(TAG, prefix + message, null);
            }
            else
            {
                JVM_LOG.log(Level.FINEST, prefix + message);
            }
        }
    }

    public void debug(Object message)
    {
        debug(message, null);
    }

    public void debug(Object message, Throwable cause)
    {
        if (isDebugEnabled())
        {
            if (ANDROID)
            {
                Log.d(TAG, prefix + message, cause);
            }
            else
            {
                JVM_LOG.log(Level.FINE, prefix + message, cause);
            }
        }
    }

    public void info(Object message)
    {
        if (ANDROID)
        {
            Log.i(TAG, prefix + message, null);
        }
        else
        {
            JVM_LOG.log(Level.INFO, prefix + message);
        }
    }

    public void warn(Object message)
    {
        warn(message, null);
    }

    public void warn(Object message, Throwable cause)
    {
        if (ANDROID)
        {
            Log.w(TAG, prefix + message, cause);
        }
        else
        {
            JVM_LOG.log(Level.WARNING, prefix + message, cause);
        }
    }

    public void error(Object message)
    {
        error(message, null);
    }

    public void error(Object message, Throwable cause)
    {
        if (ANDROID)
        {
            Log.e(TAG, prefix + message, cause);
        }
        else
        {
            JVM_LOG.log(Level.SEVERE, prefix + message, cause);
        }
    }
}
