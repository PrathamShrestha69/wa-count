package com.pratham.wanotify;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Left-side panel: only the notifications, as cards. Tap to open, swipe sideways or ✕ to clear. */
final class NotifPanel {
    final LinearLayout view;
    private final PanelService svc;
    private final LinearLayout list;
    private final TextView title;

    NotifPanel(PanelService svc) {
        this.svc = svc;
        view = Ui.col(svc);

        LinearLayout h = Ui.row(svc);
        h.setGravity(Gravity.CENTER_VERTICAL);
        title = Ui.text(svc, "Notifications", 22, Ui.TEXT, true);
        h.addView(title, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        TextView samsung = pill("Samsung");
        samsung.setOnClickListener(v -> svc.openSamsung(true));
        h.addView(samsung);
        TextView clear = pill("Clear all");
        clear.setOnClickListener(v -> {
            WaListener l = WaListener.live;
            if (l != null) l.cancelAllNotifications();
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        cp.setMarginStart(Ui.dp(svc, 8));
        h.addView(clear, cp);
        view.addView(h);

        list = Ui.col(svc);
        view.addView(list, Ui.top(svc, 14));
        refresh();
    }

    private TextView pill(String s) {
        TextView t = Ui.text(svc, s, 13, Ui.TEXT, false);
        int px = Ui.dp(svc, 14), py = Ui.dp(svc, 8);
        t.setPadding(px, py, px, py);
        t.setBackground(Ui.round(svc, Ui.CARD, 18));
        return t;
    }

    void refresh() {
        list.removeAllViews();
        WaListener l = WaListener.live;
        List<StatusBarNotification> items = new ArrayList<>();
        if (l != null) {
            StatusBarNotification[] all = null;
            try {
                all = l.getActiveNotifications();
            } catch (Exception ignored) {
            }
            if (all != null) for (StatusBarNotification sbn : all) if (worthShowing(sbn)) items.add(sbn);
        }
        items.sort((a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        title.setText(items.isEmpty() ? "Notifications" : "Notifications · " + items.size());
        if (l == null) list.addView(empty("Turn on notification access for Root to see notifications here."));
        else if (items.isEmpty()) list.addView(empty("No notifications"));
        for (StatusBarNotification sbn : items) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
            p.bottomMargin = Ui.dp(svc, 8);
            list.addView(card(sbn), p);
        }
    }

    private TextView empty(String s) {
        TextView t = Ui.text(svc, s, 14, Ui.SUB, false);
        t.setSingleLine(false);
        t.setGravity(Gravity.CENTER);
        int pad = Ui.dp(svc, 32);
        t.setPadding(pad, pad, pad, pad);
        return t;
    }

    private static boolean worthShowing(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return false;
        return !TextUtils.isEmpty(title(n)) || !TextUtils.isEmpty(body(n));
    }

    private static CharSequence title(Notification n) {
        Bundle e = n.extras;
        CharSequence t = e.getCharSequence(Notification.EXTRA_TITLE);
        if (TextUtils.isEmpty(t)) t = e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
        return t;
    }

    private static CharSequence body(Notification n) {
        Bundle e = n.extras;
        CharSequence t = e.getCharSequence(Notification.EXTRA_TEXT);
        if (TextUtils.isEmpty(t)) t = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (TextUtils.isEmpty(t)) t = e.getCharSequence(Notification.EXTRA_SUB_TEXT);
        return t;
    }

    private View card(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        boolean mine = sbn.getPackageName().equals(svc.getPackageName());
        String pkg = mine ? WaListener.WHATSAPP : sbn.getPackageName(); // our summary stands for WhatsApp

        LinearLayout c = Ui.row(svc);
        c.setBackground(Ui.round(svc, Ui.CARD, 22));
        int pad = Ui.dp(svc, 14);
        c.setPadding(pad, pad, pad, pad);

        ImageView icon = new ImageView(svc);
        icon.setImageDrawable(appIcon(pkg, sbn));
        c.addView(icon, new LinearLayout.LayoutParams(Ui.dp(svc, 38), Ui.dp(svc, 38)));

        LinearLayout text = Ui.col(svc);
        String when = DateUtils.getRelativeTimeSpanString(sbn.getPostTime(), System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString();
        text.addView(Ui.text(svc, appName(pkg) + " · " + when, 12, Ui.SUB, false));
        CharSequence t = title(n), b = body(n);
        if (!TextUtils.isEmpty(t)) text.addView(Ui.text(svc, t, 15, Ui.TEXT, true));
        if (!TextUtils.isEmpty(b)) {
            TextView body = Ui.text(svc, b, 13, 0xFFC9CDD3, false);
            body.setSingleLine(false);
            body.setMaxLines(2);
            text.addView(body);
        }
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, Ui.WRAP, 1);
        tp.setMarginStart(Ui.dp(svc, 12));
        c.addView(text, tp);

        boolean clearable = sbn.isClearable();
        if (clearable) {
            ImageView x = Ui.icon(svc, R.drawable.qs_close, 30, Ui.SUB);
            int xp = Ui.dp(svc, 6);
            x.setPadding(xp, xp, xp, xp);
            x.setOnClickListener(v -> dismiss(sbn));
            c.addView(x);
        }
        swipe(c, clearable, () -> open(sbn), () -> dismiss(sbn));
        return c;
    }

    private Drawable appIcon(String pkg, StatusBarNotification sbn) {
        try {
            return svc.getPackageManager().getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            android.graphics.drawable.Icon small = sbn.getNotification().getSmallIcon();
            return small == null ? null : small.loadDrawable(svc);
        }
    }

    private String appName(String pkg) {
        try {
            PackageManager pm = svc.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    private void open(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        svc.close();
        if (n.contentIntent != null) {
            try {
                n.contentIntent.send();
            } catch (PendingIntent.CanceledException ignored) {
            }
        }
        if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0) dismiss(sbn);
    }

    private void dismiss(StatusBarNotification sbn) {
        WaListener l = WaListener.live;
        if (l != null) l.cancelNotification(sbn.getKey());
    }

    /** Sideways drag clears the card; a short tap opens it; vertical drags scroll the list. */
    private void swipe(View card, boolean clearable, Runnable tap, Runnable dismiss) {
        int slop = ViewConfiguration.get(svc).getScaledTouchSlop();
        card.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            boolean swiping, moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x0 = e.getRawX();
                        y0 = e.getRawY();
                        swiping = moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!swiping && !moved) {
                            if (clearable && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
                                swiping = true;
                                v.getParent().requestDisallowInterceptTouchEvent(true);
                            } else if (Math.abs(dx) > slop || Math.abs(dy) > slop) {
                                moved = true;
                            }
                        }
                        if (swiping) {
                            v.setTranslationX(dx);
                            v.setAlpha(1 - Math.min(1f, Math.abs(dx) / v.getWidth()));
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (swiping) {
                            if (Math.abs(dx) > v.getWidth() / 3f) {
                                v.animate().translationX(Math.signum(dx) * v.getWidth()).alpha(0)
                                        .setDuration(150).withEndAction(dismiss).start();
                            } else {
                                v.animate().translationX(0).alpha(1).setDuration(150).start();
                            }
                        } else if (!moved) {
                            tap.run();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().translationX(0).alpha(1).setDuration(150).start();
                        return true;
                    default:
                        return true;
                }
            }
        });
    }
}
