package com.pratham.wanotify;

import android.content.Context;

/** Bridge to the Rust core (rust/src/lib.rs), which holds the counts and the summary text. */
final class Core {
    static {
        System.loadLibrary("wanotify");
    }

    private Core() {}

    private static native void init(String dir);

    /** Records WhatsApp's unread count for one chat; true when a new message arrived. */
    static native boolean onMessage(String chat, int count);

    /** "2 messages, 2 chats", or empty when nothing is unread. */
    static native String summary();

    static native void clear();

    static void init(Context context) {
        init(context.getFilesDir().getAbsolutePath());
    }
}
