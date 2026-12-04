package com.pratham.wanotify;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Tapping the summary: reset the count and open WhatsApp. Shows no screen of its own. */
public final class OpenActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Core.init(this);
        Core.clear();
        Summary.cancel(this);
        Intent wa = getPackageManager().getLaunchIntentForPackage(WaListener.WHATSAPP);
        if (wa != null) startActivity(wa);
        finish();
    }
}
