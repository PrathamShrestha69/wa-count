package com.pratham.wanotify;

import android.content.Context;
import android.content.SharedPreferences;

/** The two on/off switches in the Root app. Both start on. */
final class Prefs {
    static final String SUMMARY = "summary";
    static final String PANEL = "panel";

    private Prefs() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("root", Context.MODE_PRIVATE);
    }

    static boolean summary(Context c) {
        return prefs(c).getBoolean(SUMMARY, true);
    }

    static boolean panel(Context c) {
        return prefs(c).getBoolean(PANEL, true);
    }

    static void set(Context c, String key, boolean on) {
        prefs(c).edit().putBoolean(key, on).apply();
    }
}
