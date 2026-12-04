package com.pratham.wanotify;

import android.app.Notification;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Sees every WhatsApp message notification, hands its unread count to the Rust core,
 * removes WhatsApp's own notification (the one with the message text) and shows the summary.
 * Calls and ongoing notifications (WhatsApp Web, backups) are left alone.
 */
public final class WaListener extends NotificationListenerService {
    static final String WHATSAPP = "com.whatsapp";

    /** The connected listener, so Root's notification panel can list and clear notifications. */
    static WaListener live;
    /** Set while Root's notification panel is open; runs on every change. */
    static Runnable onChange;

    @Override
    public void onListenerConnected() {
        live = this;
        Core.init(this);
        StatusBarNotification[] active = getActiveNotifications();
        if (active != null) for (StatusBarNotification sbn : active) handle(sbn, false);
        changed();
    }

    @Override
    public void onListenerDisconnected() {
        if (live == this) live = null;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        handle(sbn, true);
        changed();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        changed();
    }

    private static void changed() {
        if (onChange != null) onChange.run();
    }

    private void handle(StatusBarNotification sbn, boolean live) {
        if (!WHATSAPP.equals(sbn.getPackageName())) return;
        if (!Prefs.summary(this)) return; // WhatsApp summary switched off in the Root app
        Notification n = sbn.getNotification();
        if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;
        boolean groupSummary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
        Parcelable[] messages = n.extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        boolean isMessage = Notification.CATEGORY_MESSAGE.equals(n.category) || messages != null;
        if (!isMessage && !groupSummary) return;

        Core.init(this);
        boolean alert = false;
        if (!groupSummary) {
            int count = messages == null ? 1 : messages.length;
            alert = Core.onMessage(chatId(sbn, n), count) && live;
        }
        cancelNotification(sbn.getKey());
        if (!groupSummary) Summary.show(this, alert);
    }

    private static String chatId(StatusBarNotification sbn, Notification n) {
        String shortcut = n.getShortcutId();
        if (shortcut != null) return shortcut;
        return sbn.getTag() + "#" + sbn.getId();
    }
}
