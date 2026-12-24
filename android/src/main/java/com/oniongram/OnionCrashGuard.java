package com.oniongram;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Lightweight UncaughtExceptionHandler wrapper that records the exact stack trace
 * of any Java crash to internal & external app storage so crashes are never a black box.
 */
public final class OnionCrashGuard {

    private static final String FILE_NAME = "oniongram_last_crash.txt";
    private static volatile boolean installed = false;

    private OnionCrashGuard() {}

    public static synchronized void install(final Context ctx) {
        if (installed || ctx == null) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    writeCrash(app, t, e);
                } catch (Throwable ignored) {}
                if (prev != null) {
                    prev.uncaughtException(t, e);
                }
            }
        });
        installed = true;
    }

    private static void writeCrash(Context app, Thread t, Throwable e) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        pw.println("onionGram " + OnionConfig.VERSION_LABEL + " Crash Report");
        pw.println("Time: " + ts);
        pw.println("Device: " + Build.MANUFACTURER + " " + Build.MODEL + " (Android " + Build.VERSION.RELEASE + " / API " + Build.VERSION.SDK_INT + ")");
        pw.println("Thread: " + (t != null ? t.getName() : "unknown"));
        pw.println("----------------------------------------");
        if (e != null) {
            e.printStackTrace(pw);
        }
        pw.flush();
        byte[] bytes = sw.toString().getBytes(StandardCharsets.UTF_8);

        writeQuiet(new File(app.getFilesDir(), FILE_NAME), bytes);
        try {
            File ext = app.getExternalFilesDir(null);
            if (ext != null) writeQuiet(new File(ext, FILE_NAME), bytes);
        } catch (Throwable ignored) {}
    }

    private static void writeQuiet(File f, byte[] data) {
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(f, false);
            fos.write(data);
            fos.flush();
        } catch (Throwable ignored) {
        } finally {
            if (fos != null) {
                try { fos.close(); } catch (Throwable ignored) {}
            }
        }
    }

    public static String readLastCrash(Context ctx) {
        if (ctx == null) return null;
        Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        File f = new File(app.getFilesDir(), FILE_NAME);
        if (!f.exists() || f.length() <= 0) return null;
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(f);
            byte[] buf = new byte[(int) Math.min(f.length(), 32768L)];
            int n = fis.read(buf);
            if (n > 0) return new String(buf, 0, n, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
        } finally {
            if (fis != null) {
                try { fis.close(); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    public static void clearLastCrash(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        try { new File(app.getFilesDir(), FILE_NAME).delete(); } catch (Throwable ignored) {}
        try {
            File ext = app.getExternalFilesDir(null);
            if (ext != null) new File(ext, FILE_NAME).delete();
        } catch (Throwable ignored) {}
    }
}
