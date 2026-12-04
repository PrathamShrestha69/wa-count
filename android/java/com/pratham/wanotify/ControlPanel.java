package com.pratham.wanotify;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Intent;
import android.graphics.Bitmap;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.telephony.SubscriptionManager;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.Supplier;

/**
 * Right-side panel: Wi-Fi and mobile data tiles, round toggles, tall brightness and
 * volume sliders, and a music card. Mobile data, airplane mode and hotspot can't be
 * switched by an app on an unrooted phone, so those open Samsung's own setting.
 */
final class ControlPanel {
    /** What a tile shows: on (blue) or off, its text, and an icon when it changes. */
    private static final class State {
        final boolean on;
        final String text;
        final int icon;

        State(boolean on, String text, int icon) {
            this.on = on;
            this.text = text;
            this.icon = icon;
        }
    }

    final LinearLayout view;
    private final PanelService svc;
    private final ContentResolver cr;
    private final AudioManager audio;
    private final CameraManager cameras;
    private final List<Runnable> refreshers = new ArrayList<>();
    private String torchId;
    private boolean torchOn;
    private boolean askedWrite;

    private final CameraManager.TorchCallback torchCallback = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeChanged(String id, boolean enabled) {
            if (id.equals(torchId)) {
                torchOn = enabled;
                refresh();
            }
        }
    };

    ControlPanel(PanelService svc) {
        this.svc = svc;
        cr = svc.getContentResolver();
        audio = svc.getSystemService(AudioManager.class);
        cameras = svc.getSystemService(CameraManager.class);
        torchId = findTorch();
        if (torchId != null) cameras.registerTorchCallback(torchCallback, svc.h);

        view = Ui.col(svc);
        view.addView(header());
        view.addView(wideTiles(), Ui.top(svc, 18));
        view.addView(middle(), Ui.top(svc, 14));
        view.addView(bottomRow(), Ui.top(svc, 14));
        view.addView(media(), Ui.top(svc, 14));
        refresh();
    }

    void refresh() {
        for (Runnable r : refreshers) r.run();
    }

    void destroy() {
        if (torchId != null) cameras.unregisterTorchCallback(torchCallback);
    }

    // ---- layout ----

    private LinearLayout header() {
        LinearLayout h = Ui.row(svc);
        h.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout c = Ui.col(svc);
        TextView time = Ui.text(svc, "", 30, Ui.TEXT, false);
        TextView date = Ui.text(svc, "", 13, Ui.SUB, false);
        c.addView(time);
        c.addView(date);
        h.addView(c, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        h.addView(headerButton(R.drawable.qs_grid, () -> svc.openSamsung(false)));
        h.addView(headerButton(R.drawable.qs_settings, () -> svc.launch(new Intent(Settings.ACTION_SETTINGS))));
        refreshers.add(() -> {
            Date now = new Date();
            time.setText(DateFormat.getTimeFormat(svc).format(now));
            date.setText(DateFormat.format("EEE, d MMMM", now));
        });
        return h;
    }

    private ImageView headerButton(int icon, Runnable action) {
        ImageView b = new ImageView(svc);
        b.setImageResource(icon);
        b.setColorFilter(Ui.TEXT);
        int pad = Ui.dp(svc, 10);
        b.setPadding(pad, pad, pad, pad);
        b.setBackground(Ui.circle(Ui.CARD));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(svc, 42), Ui.dp(svc, 42));
        p.setMarginStart(Ui.dp(svc, 10));
        b.setLayoutParams(p);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private LinearLayout wideTiles() {
        LinearLayout r = Ui.row(svc);
        r.addView(wide(R.drawable.qs_wifi, "Wi-Fi", this::wifi,
                () -> svc.launch(new Intent(Settings.ACTION_WIFI_SETTINGS))), Ui.weight(svc, 0, 6));
        r.addView(wide(R.drawable.qs_data, "Mobile data", this::data,
                () -> svc.launch(new Intent(Settings.ACTION_DATA_USAGE_SETTINGS))), Ui.weight(svc, 6, 0));
        return r;
    }

    private LinearLayout wide(int icon, String label, Supplier<State> state, Runnable action) {
        LinearLayout t = Ui.row(svc);
        t.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(svc, 16);
        t.setPadding(pad, pad, pad, pad);
        t.setMinimumHeight(Ui.dp(svc, 72));
        t.addView(Ui.icon(svc, icon, 26, Ui.TEXT));
        LinearLayout c = Ui.col(svc);
        c.addView(Ui.text(svc, label, 15, Ui.TEXT, true));
        TextView sub = Ui.text(svc, "", 12, Ui.SUB, false);
        c.addView(sub);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, Ui.WRAP, 1);
        cp.setMarginStart(Ui.dp(svc, 12));
        t.addView(c, cp);
        t.setOnClickListener(v -> action.run());
        refreshers.add(() -> {
            State s = state.get();
            t.setBackground(Ui.round(svc, s.on ? Ui.ON : Ui.CARD, 24));
            sub.setText(s.text);
            sub.setTextColor(s.on ? 0xE6FFFFFF : Ui.SUB);
        });
        return t;
    }

    private LinearLayout middle() {
        LinearLayout m = Ui.row(svc);
        LinearLayout grid = Ui.col(svc);
        grid.addView(pair(
                round(R.drawable.qs_bt, this::bluetooth, this::toggleBluetooth),
                round(R.drawable.qs_torch, () -> new State(torchOn, "Flashlight", 0), this::toggleTorch)));
        grid.addView(pair(
                round(R.drawable.qs_volume, this::sound, this::cycleSound),
                round(R.drawable.qs_rotate, this::rotation, this::toggleRotation)), Ui.top(svc, 12));
        m.addView(grid, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));

        VSlider bright = new VSlider(svc, R.drawable.qs_brightness, this::setBrightness);
        VSlider vol = new VSlider(svc, R.drawable.qs_volume, this::setVolume);
        m.addView(bright, slider());
        m.addView(vol, slider());
        refreshers.add(() -> {
            if (!bright.dragging) bright.setLevel(brightness());
            if (!vol.dragging) vol.setLevel(volume());
        });
        return m;
    }

    private LinearLayout.LayoutParams slider() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(svc, 74), Ui.dp(svc, 186));
        p.setMarginStart(Ui.dp(svc, 12));
        return p;
    }

    private LinearLayout pair(LinearLayout a, LinearLayout b) {
        LinearLayout r = Ui.row(svc);
        r.addView(a, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        r.addView(b, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        return r;
    }

    private LinearLayout bottomRow() {
        LinearLayout r = Ui.row(svc);
        LinearLayout[] items = {
                round(R.drawable.qs_plane, () -> new State(global(Settings.Global.AIRPLANE_MODE_ON), "Airplane", 0),
                        () -> svc.launch(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))),
                round(R.drawable.qs_hotspot, () -> new State(false, "Hotspot", 0), this::openHotspot),
                round(R.drawable.qs_location, () -> new State(locationOn(), "Location", 0),
                        () -> svc.launch(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))),
                round(R.drawable.qs_bell, () -> new State(false, "Notifications", 0), () -> svc.switchTo(false)),
        };
        for (LinearLayout item : items) r.addView(item, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        return r;
    }

    /** Round button with its label under it. */
    private LinearLayout round(int icon, Supplier<State> state, Runnable action) {
        LinearLayout b = Ui.col(svc);
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout circle = new FrameLayout(svc);
        ImageView ic = Ui.icon(svc, icon, 26, Ui.TEXT);
        circle.addView(ic, new FrameLayout.LayoutParams(Ui.dp(svc, 26), Ui.dp(svc, 26), Gravity.CENTER));
        b.addView(circle, new LinearLayout.LayoutParams(Ui.dp(svc, 62), Ui.dp(svc, 62)));
        TextView label = Ui.text(svc, "", 12, Ui.TEXT, false);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
        lp.topMargin = Ui.dp(svc, 6);
        b.addView(label, lp);
        circle.setOnClickListener(v -> {
            action.run();
            svc.h.postDelayed(this::refresh, 400);
            svc.h.postDelayed(this::refresh, 1500);
        });
        refreshers.add(() -> {
            State s = state.get();
            circle.setBackground(Ui.circle(s.on ? Ui.ON : Ui.CARD));
            ic.setImageResource(s.icon != 0 ? s.icon : icon);
            label.setText(s.text);
        });
        return b;
    }

    private LinearLayout media() {
        LinearLayout card = Ui.row(svc);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.round(svc, Ui.CARD, 24));
        int pad = Ui.dp(svc, 14);
        card.setPadding(pad, pad, pad, pad);
        ImageView art = new ImageView(svc);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(art, new LinearLayout.LayoutParams(Ui.dp(svc, 52), Ui.dp(svc, 52)));
        LinearLayout c = Ui.col(svc);
        TextView title = Ui.text(svc, "", 15, Ui.TEXT, true);
        TextView artist = Ui.text(svc, "", 12, Ui.SUB, false);
        c.addView(title);
        c.addView(artist);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, Ui.WRAP, 1);
        cp.setMarginStart(Ui.dp(svc, 12));
        card.addView(c, cp);
        ImageView prev = mediaButton(R.drawable.qs_prev);
        ImageView play = mediaButton(R.drawable.qs_play);
        ImageView next = mediaButton(R.drawable.qs_next);
        card.addView(prev);
        card.addView(play);
        card.addView(next);

        prev.setOnClickListener(v -> media(c2 -> c2.getTransportControls().skipToPrevious()));
        next.setOnClickListener(v -> media(c2 -> c2.getTransportControls().skipToNext()));
        play.setOnClickListener(v -> media(c2 -> {
            if (playing(c2)) c2.getTransportControls().pause();
            else c2.getTransportControls().play();
        }));
        refreshers.add(() -> {
            MediaController mc = controller();
            MediaMetadata md = mc == null ? null : mc.getMetadata();
            if (md == null) {
                card.setVisibility(android.view.View.GONE);
                return;
            }
            card.setVisibility(android.view.View.VISIBLE);
            CharSequence t = md.getText(MediaMetadata.METADATA_KEY_TITLE);
            CharSequence a = md.getText(MediaMetadata.METADATA_KEY_ARTIST);
            title.setText(t != null ? t : "Playing");
            artist.setText(a != null ? a : appName(mc.getPackageName()));
            Bitmap bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (bmp == null) bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (bmp != null) art.setImageBitmap(bmp);
            else {
                try {
                    art.setImageDrawable(svc.getPackageManager().getApplicationIcon(mc.getPackageName()));
                } catch (Exception e) {
                    art.setImageDrawable(null);
                }
            }
            play.setImageResource(playing(mc) ? R.drawable.qs_pause : R.drawable.qs_play);
        });
        return card;
    }

    private ImageView mediaButton(int icon) {
        ImageView b = new ImageView(svc);
        b.setImageResource(icon);
        b.setColorFilter(Ui.TEXT);
        int pad = Ui.dp(svc, 8);
        b.setPadding(pad, pad, pad, pad);
        b.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(svc, 42), Ui.dp(svc, 42)));
        return b;
    }

    private interface MediaAction {
        void run(MediaController c);
    }

    private void media(MediaAction a) {
        MediaController c = controller();
        if (c != null) a.run(c);
        svc.h.postDelayed(this::refresh, 300);
    }

    private static boolean playing(MediaController c) {
        PlaybackState ps = c.getPlaybackState();
        return ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
    }

    private MediaController controller() {
        try {
            MediaSessionManager msm = svc.getSystemService(MediaSessionManager.class);
            List<MediaController> list = msm.getActiveSessions(new ComponentName(svc, WaListener.class));
            MediaController first = null;
            for (MediaController c : list) {
                if (playing(c)) return c;
                if (first == null) first = c;
            }
            return first;
        } catch (SecurityException e) {
            return null; // notification access is off
        }
    }

    private String appName(String pkg) {
        try {
            return svc.getPackageManager()
                    .getApplicationLabel(svc.getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return "";
        }
    }

    // ---- states and actions ----

    private State wifi() {
        WifiManager wm = svc.getApplicationContext().getSystemService(WifiManager.class);
        if (wm == null || !wm.isWifiEnabled()) return new State(false, "Off", 0);
        ConnectivityManager cm = svc.getSystemService(ConnectivityManager.class);
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return new State(true, "Connected", 0);
            }
        }
        return new State(true, "On", 0);
    }

    private State data() {
        int sub = SubscriptionManager.getDefaultDataSubscriptionId();
        int on = Settings.Global.getInt(cr, "mobile_data" + sub, -1);
        if (on < 0) on = Settings.Global.getInt(cr, "mobile_data", 0);
        return new State(on == 1, on == 1 ? "On" : "Off", 0);
    }

    private State bluetooth() {
        BluetoothAdapter a = svc.getSystemService(BluetoothManager.class).getAdapter();
        boolean on = a != null && a.isEnabled();
        return new State(on, "Bluetooth", 0);
    }

    @SuppressWarnings("deprecation")
    private void toggleBluetooth() {
        BluetoothAdapter a = svc.getSystemService(BluetoothManager.class).getAdapter();
        boolean done;
        try {
            done = a != null && (a.isEnabled() ? a.disable() : a.enable());
        } catch (SecurityException e) {
            done = false;
        }
        if (!done) svc.launch(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    private String findTorch() {
        try {
            for (String id : cameras.getCameraIdList()) {
                CameraCharacteristics ch = cameras.getCameraCharacteristics(id);
                Boolean flash = ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = ch.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(flash) && facing != null
                        && facing == CameraCharacteristics.LENS_FACING_BACK) return id;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void toggleTorch() {
        if (torchId == null) return;
        try {
            cameras.setTorchMode(torchId, !torchOn);
        } catch (Exception ignored) {
        }
    }

    private State sound() {
        switch (audio.getRingerMode()) {
            case AudioManager.RINGER_MODE_VIBRATE:
                return new State(true, "Vibrate", R.drawable.qs_vibrate);
            case AudioManager.RINGER_MODE_SILENT:
                return new State(true, "Mute", R.drawable.qs_mute);
            default:
                return new State(false, "Sound", R.drawable.qs_volume);
        }
    }

    /** Sound → Vibrate → Mute → Sound. */
    private void cycleSound() {
        int mode = audio.getRingerMode();
        int next = mode == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE
                : mode == AudioManager.RINGER_MODE_VIBRATE ? AudioManager.RINGER_MODE_SILENT
                : AudioManager.RINGER_MODE_NORMAL;
        try {
            audio.setRingerMode(next);
        } catch (SecurityException e) {
            audio.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
        }
    }

    private State rotation() {
        boolean auto = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
        return new State(auto, auto ? "Auto rotate" : "Portrait", 0);
    }

    private void toggleRotation() {
        if (!canWrite()) return;
        boolean auto = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
        Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, auto ? 0 : 1);
    }

    private float brightness() {
        return Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f;
    }

    private void setBrightness(float level) {
        if (!canWrite()) return;
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.max(1, Math.round(level * 255)));
    }

    private float volume() {
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        return max == 0 ? 0 : audio.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) max;
    }

    private void setVolume(float level) {
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(level * max), 0);
    }

    /** Brightness and rotation need "Change system settings"; ask once per panel if it's off. */
    private boolean canWrite() {
        if (Settings.System.canWrite(svc)) return true;
        if (!askedWrite) {
            askedWrite = true;
            svc.launch(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + svc.getPackageName())));
        }
        return false;
    }

    private boolean global(String key) {
        return Settings.Global.getInt(cr, key, 0) == 1;
    }

    private boolean locationOn() {
        LocationManager lm = svc.getSystemService(LocationManager.class);
        return lm != null && lm.isLocationEnabled();
    }

    private void openHotspot() {
        Intent tether = new Intent().setComponent(
                new ComponentName("com.android.settings", "com.android.settings.TetherSettings"));
        if (!svc.launch(tether)) svc.launch(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
    }
}
