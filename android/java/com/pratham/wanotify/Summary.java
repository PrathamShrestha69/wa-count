package com.pratham.wanotify;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.widget.RemoteViews;

/** The one green "WhatsApp / 2 messages, 2 chats" notification. */
final class Summary {
    static final int ID = 1;
    static final int GREEN = 0xFF008069;
    private static final String CHANNEL = "summary";

    private Summary() {}

    static void show(Context ctx, boolean alert) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        String text = Core.summary();
        if (text == null || text.isEmpty()) {
            nm.cancel(ID);
            return;
        }
        ensureChannel(nm);

        RemoteViews view = new RemoteViews(ctx.getPackageName(), R.layout.notif);
        view.setTextViewText(R.id.counts, text);
        Bitmap icon = whatsappIcon(ctx);
        if (icon != null) view.setImageViewBitmap(R.id.icon, icon);

        PendingIntent open = PendingIntent.getActivity(ctx, 0,
                new Intent(ctx, OpenActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent dismissed = PendingIntent.getBroadcast(ctx, 1,
                new Intent(ctx, ClearReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification n = new Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(GREEN)
                .setContentTitle("WhatsApp")
                .setContentText(text)
                // No DecoratedCustomViewStyle: the green card fills the whole notification,
                // without Android's header (extra app icon, expand arrow).
                .setCustomContentView(view)
                .setCustomBigContentView(view)
                .setCustomHeadsUpContentView(view)
                .setContentIntent(open)
                .setDeleteIntent(dismissed)
                .setAutoCancel(true)
                .setOnlyAlertOnce(!alert)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setShowWhen(true)
                .build();
        nm.notify(ID, n);
    }

    static void cancel(Context ctx) {
        ctx.getSystemService(NotificationManager.class).cancel(ID);
    }

    private static void ensureChannel(NotificationManager nm) {
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "WhatsApp summary",
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Message and chat count in place of WhatsApp's message text");
        ch.enableVibration(true);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    /** WhatsApp's own app icon, read from the installed app. */
    private static Bitmap whatsappIcon(Context ctx) {
        try {
            Drawable d = ctx.getPackageManager().getApplicationIcon(WaListener.WHATSAPP);
            int size = (int) (48 * ctx.getResources().getDisplayMetrics().density);
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, size, size);
            d.draw(new Canvas(bmp));
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }
}
