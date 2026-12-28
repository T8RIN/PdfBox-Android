package com.tom_roush.pdfbox.android;

import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;

import com.tom_roush.pdfbox.io.IOUtils;

public class TestResourceGenerator
{
    public static File downloadTestResource(File targetDir, String targetName, String url)
    {
        File resourceFile = new File(targetDir, targetName);
        if (!resourceFile.exists())
        {
            try
            {
                URLConnection connection = new URL(url).openConnection();
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(10000);
                return copyStreamToFile(targetDir, targetName, connection.getInputStream());
            }
            catch (IOException e)
            {
                Log.w("PdfBox-Android", "Cannot download " + targetName, e);
            }
        }
        return resourceFile;
    }

    public static File copyStreamToFile(File targetDir, String targetName, InputStream is)
        throws IOException
    {
        File resourceFile = new File(targetDir, targetName);
        try (InputStream input = is; FileOutputStream output = new FileOutputStream(resourceFile))
        {
            IOUtils.copy(input, output);
        }
        catch (IOException e)
        {
            resourceFile.delete();
            throw e;
        }
        return resourceFile;
    }
}
