package com.newtube.mobile.crash;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/** Crashes and playback errors kept on the device, read from Settings > Advanced > Error log. */
public final class ErrorLog {
    private static final String FILE = "error_log.txt";
    private static final int MAX_BYTES = 80_000;

    private ErrorLog() {
    }

    public static synchronized void add(Context context, String entry) {
        try {
            File file = new File(context.getFilesDir(), FILE);
            String old = file.length() > MAX_BYTES ? read(context) : null;
            try (FileOutputStream out = new FileOutputStream(file, old == null)) {
                if (old != null) {
                    out.write(old.substring(old.length() / 2).getBytes(StandardCharsets.UTF_8));
                }
                out.write(("\n----- " + new Date() + " -----\n" + entry + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // Logging must never be the thing that breaks the app.
        }
    }

    static synchronized String read(Context context) {
        File file = new File(context.getFilesDir(), FILE);
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            byte[] bytes = new byte[(int) in.length()];
            in.readFully(bytes);
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    static synchronized void clear(Context context) {
        new File(context.getFilesDir(), FILE).delete();
    }
}
