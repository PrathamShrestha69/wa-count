package com.pratham.wanotify;

import android.content.Context;
import android.content.SharedPreferences;

/** The WhatsApp summary switch. (The panel is on exactly when Root's accessibility service is on.) */
final class Prefs {
    static final String SUMMARY = "summary";

    private Prefs() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("root", Context.MODE_PRIVATE);
    }

    static boolean summary(Context c) {
        return prefs(c).getBoolean(SUMMARY, true);
    }

    static void set(Context c, String key, boolean on) {
        prefs(c).edit().putBoolean(key, on).apply();
    }
}
