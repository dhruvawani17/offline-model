package org.saath.app;

import ai.saath.lid.SaathLid;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import java.io.*;
import java.nio.channels.FileChannel;

final class LanguageAssets {
    private LanguageAssets() {}

    static SaathLid open(AssetManager assets) throws Exception {
        // Map the uncompressed APK entry directly. Use the raw descriptor so
        // the absolute APK offset is applied exactly once on all Android versions.
        try (AssetFileDescriptor fd = assets.openFd(SaathLid.MODEL);
             FileInputStream file = new FileInputStream(fd.getFileDescriptor());
             InputStream labels = assets.open(SaathLid.LABELS)) {
            return new SaathLid(file.getChannel().map(FileChannel.MapMode.READ_ONLY,
                fd.getStartOffset(), fd.getLength()), labels);
        }
    }
}
