package com.altvos;

import android.content.Intent;
import android.graphics.Bitmap;

// Lite build: Top Shelf / Watch Next recommendations are removed for the
// Sony X8500G. This stub only keeps the JNI surface Rust still references;
// it never queries TV providers and always returns no cards.
final class Shelf {
    static final class Card {
        final String title = "";
        final String link = "";
        final String video = "";
        final String poster = "";
        String section = "";
        String detail = "";
        boolean continuation;
        boolean refreshing;
        float progress = -1f;
        Bitmap pixels;

        boolean copyPoster(java.nio.ByteBuffer out) {
            pixels = null;
            return false;
        }
    }

    void prepare(LauncherActivity host, String packages) { }
    void request(android.content.ContentResolver resolver, String pkg, boolean haveModel, boolean force) { }
    Card[] cards() { return new Card[0]; }
    void background() { }
    void trim() { }
    void close() { }

    static Intent cardIntent(String link, String pkg) { return null; }
}
