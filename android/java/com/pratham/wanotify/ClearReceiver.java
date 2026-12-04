package com.pratham.wanotify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The summary was swiped away: start counting from zero again. */
public final class ClearReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Core.init(context);
        Core.clear();
    }
}
