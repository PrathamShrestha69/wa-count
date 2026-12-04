package com.pratham.wanotify;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Root's screen: the two feature switches and the permissions they need. */
public final class MainActivity extends Activity {
    private TextView listenerStatus;
    private TextView panelStatus;
    private TextView writeStatus;
    private Switch panelSwitch;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int pad = Ui.dp(this, 22);
        LinearLayout root = Ui.col(this);
        root.setPadding(pad, 0, pad, pad);

        section(root, "Features");
        feature(root, "WhatsApp summary",
                "Shows WhatsApp messages as one \"5 messages, 1 chat\" notification.",
                Prefs.summary(this), (b, on) -> {
                    Prefs.set(this, Prefs.SUMMARY, on);
                    if (!on) {
                        Summary.cancel(this);
                        Core.init(this);
                        Core.clear();
                    }
                });
        panelSwitch = feature(root, "Root panel",
                "Swipe down from the top: right side for controls, left side for notifications. "
                        + "Switching it off turns Root's accessibility service fully off (good before "
                        + "playing games). To switch it back on, turn on Root in Accessibility.",
                panelOn(), null);

        section(root, "Permissions");
        listenerStatus = permission(root, "Notification access",
                "For the WhatsApp summary, the notification list and music controls.",
                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        panelStatus = permission(root, "Accessibility: Root panel",
                "Lets Root catch the swipe down and draw its panel.",
                new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        writeStatus = permission(root, "Change system settings",
                "For the brightness slider and auto-rotate.",
                new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName())));

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    private void section(LinearLayout root, String name) {
        TextView t = new TextView(this);
        t.setText(name.toUpperCase());
        t.setTextSize(12);
        t.setTextColor(Ui.ON);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams p = Ui.top(this, 28);
        root.addView(t, p);
    }

    private Switch feature(LinearLayout root, String name, String desc, boolean on,
                           CompoundButton.OnCheckedChangeListener change) {
        Switch s = new Switch(this);
        s.setText(name);
        s.setTextSize(17);
        s.setChecked(on);
        s.setOnCheckedChangeListener(change);
        root.addView(s, Ui.top(this, 14));
        root.addView(small(desc));
        return s;
    }

    private boolean panelOn() {
        return contains(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, PanelService.class);
    }

    private final CompoundButton.OnCheckedChangeListener panelChange = (b, on) -> {
        if (!on) {
            if (PanelService.live != null) PanelService.live.turnOff();
            b.postDelayed(this::onResume, 500);
        } else {
            android.widget.Toast.makeText(this, "Turn on Root under Installed apps / Installed services",
                    android.widget.Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        }
    };

    private TextView permission(LinearLayout root, String name, String desc, Intent open) {
        LinearLayout row = Ui.row(this);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout c = Ui.col(this);
        TextView n = new TextView(this);
        n.setText(name);
        n.setTextSize(16);
        c.addView(n);
        c.addView(small(desc));
        TextView status = new TextView(this);
        status.setTextSize(13);
        c.addView(status);
        row.addView(c, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        Button b = new Button(this);
        b.setText("Open");
        b.setOnClickListener(v -> startActivity(open));
        row.addView(b);
        root.addView(row, Ui.top(this, 14));
        return status;
    }

    private TextView small(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setAlpha(0.7f);
        return t;
    }

    @Override
    protected void onResume() {
        super.onResume();
        show(listenerStatus, contains("enabled_notification_listeners", WaListener.class));
        boolean panel = panelOn();
        show(panelStatus, panel);
        panelSwitch.setOnCheckedChangeListener(null);
        panelSwitch.setChecked(panel);
        panelSwitch.setOnCheckedChangeListener(panelChange);
        show(writeStatus, Settings.System.canWrite(this));
    }

    private boolean contains(String key, Class<?> cls) {
        String list = Settings.Secure.getString(getContentResolver(), key);
        return list != null && list.contains(new ComponentName(this, cls).flattenToString());
    }

    private static void show(TextView t, boolean on) {
        t.setText(on ? "Allowed" : "Not allowed: tap Open");
        t.setTextColor(on ? 0xFF22C55E : 0xFFEF4444);
    }
}
