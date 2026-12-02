package com.antik.utils;

import android.content.Context;
import android.content.res.AssetManager;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import net.lingala.zip4j.util.InternalZipConstants;

/* JADX INFO: loaded from: classes3.dex */
public final class EmbeddedResources {
    private static volatile AssetManager assetManager;

    private EmbeddedResources() {
    }

    public static void init(Context context) {
        if (context != null) {
            assetManager = context.getApplicationContext().getAssets();
        }
    }

    public static InputStream open(String name) throws IOException {
        AssetManager manager = assetManager;
        if (manager != null) {
            return manager.open(name);
        }
        InputStream input = EmbeddedResources.class.getClassLoader().getResourceAsStream(name);
        if (input == null) {
            InputStream input2 = EmbeddedResources.class.getResourceAsStream(InternalZipConstants.ZIP_FILE_SEPARATOR + name);
            if (input2 != null) {
                return input2;
            }
            throw new FileNotFoundException("Missing embedded resource: " + name);
        }
        return input;
    }
}
