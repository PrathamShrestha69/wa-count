package com.pratham.wanotify;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ScrollView;

/**
 * Root panel. A thin invisible strip over the status bar catches the swipe down before
 * Samsung does: the right half opens Root's controls, the left half Root's notifications.
 * The strip is removed on the lock screen, so there Samsung's panel works as usual.
 */
public final class PanelService extends AccessibilityService {
    static PanelService live;

    final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private View strip;
    private FrameLayout panel;
    private ControlPanel controls;
    private NotifPanel notifs;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (controls == null) return;
            controls.refresh();
            h.postDelayed(this, 1000);
        }
    };

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) closeNow();
            updateStrip();
        }
    };

    @Override
    protected void onServiceConnected() {
        live = this;
        wm = getSystemService(WindowManager.class);
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screen, f);
        updateStrip();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        shutdown();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        shutdown();
        super.onDestroy();
    }

    /**
     * Root panel switched off: turn the whole accessibility service off, so while you play
     * a game nothing of Root is running or listed. Only the user can turn it back on.
     */
    void turnOff() {
        shutdown();
        disableSelf();
    }

    private void shutdown() {
        if (live != this) return;
        closeNow();
        removeStrip();
        try {
            unregisterReceiver(screen);
        } catch (Exception ignored) {
        }
        live = null;
    }

    // ---- the strip over the status bar ----

    /** Shows the strip when the Root panel switch is on and the phone is unlocked. */
    void updateStrip() {
        KeyguardManager km = getSystemService(KeyguardManager.class);
        PowerManager pm = getSystemService(PowerManager.class);
        boolean want = pm.isInteractive() && !km.isKeyguardLocked();
        if (want && strip == null) addStrip();
        else if (!want) {
            removeStrip();
            closeNow();
        }
    }

    private void addStrip() {
        View v = new View(this);
        WindowManager.LayoutParams p = overlay(WindowManager.LayoutParams.MATCH_PARENT, statusBarHeight(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        p.gravity = Gravity.TOP | Gravity.START;
        v.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            boolean fired;

            @Override
            public boolean onTouch(View view, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    x0 = e.getRawX();
                    y0 = e.getRawY();
                    fired = false;
                } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && !fired
                        && e.getRawY() - y0 > Ui.dp(PanelService.this, 10)) {
                    fired = true;
                    open(x0 > view.getWidth() / 2f);
                }
                return true;
            }
        });
        wm.addView(v, p);
        strip = v;
    }

    private void removeStrip() {
        if (strip == null) return;
        try {
            wm.removeView(strip);
        } catch (Exception ignored) {
        }
        strip = null;
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : Ui.dp(this, 28);
    }

    private WindowManager.LayoutParams overlay(int w, int hgt, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, hgt,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 30) {
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return p;
    }

    // ---- the panels ----

    /** right = controls, left = notifications. */
    void open(boolean right) {
        if (panel != null) return;
        FrameLayout root = new FrameLayout(this) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    if (e.getAction() == KeyEvent.ACTION_UP) close();
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        root.setBackgroundColor(Ui.BACKDROP);

        View content;
        if (right) {
            controls = new ControlPanel(this);
            content = controls.view;
            h.postDelayed(tick, 1000);
        } else {
            notifs = new NotifPanel(this);
            content = notifs.view;
            WaListener.onChange = () -> {
                if (notifs != null) notifs.refresh();
            };
        }
        content.setClickable(true);
        int side = Ui.dp(this, 16);
        content.setPadding(side, statusBarHeight() + Ui.dp(this, 12), side, Ui.dp(this, 64));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(content);
        root.addView(sv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP));

        View handle = new View(this);
        handle.setBackground(Ui.round(this, 0x66FFFFFF, 2));
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 4),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hp.bottomMargin = Ui.dp(this, 34);
        root.addView(handle, hp);

        // Tap or swipe up on the empty area closes the panel.
        root.setOnTouchListener(new View.OnTouchListener() {
            float y0;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) y0 = e.getRawY();
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    float dy = e.getRawY() - y0;
                    if (dy < -Ui.dp(PanelService.this, 30) || Math.abs(dy) < Ui.dp(PanelService.this, 10)) close();
                }
                return true;
            }
        });

        WindowManager.LayoutParams p = overlay(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        wm.addView(root, p);
        panel = root;
        // Samsung's panel can start opening from the same swipe; close it under ours.
        if (Build.VERSION.SDK_INT >= 31) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
            h.postDelayed(() -> performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE), 250);
        }

        root.setAlpha(0f);
        sv.setTranslationY(-Ui.dp(this, 48));
        root.animate().alpha(1f).setDuration(170).start();
        sv.animate().translationY(0).setDuration(240).setInterpolator(new DecelerateInterpolator()).start();
    }

    /** From one panel straight to the other. */
    void switchTo(boolean right) {
        closeNow();
        open(right);
    }

    void close() {
        if (panel == null) return;
        View p = panel;
        detach();
        p.animate().alpha(0f).setDuration(150).withEndAction(() -> remove(p)).start();
    }

    private void closeNow() {
        if (panel == null) return;
        View p = panel;
        detach();
        remove(p);
    }

    private void detach() {
        panel = null;
        h.removeCallbacks(tick);
        if (controls != null) controls.destroy();
        controls = null;
        notifs = null;
        WaListener.onChange = null;
    }

    private void remove(View v) {
        try {
            wm.removeView(v);
        } catch (Exception ignored) {
        }
    }

    /** Closes the panel and opens a screen; false if nothing can open it. */
    boolean launch(Intent i) {
        close();
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Samsung's own panel, for anything Root's panel can't do (replies, all tiles). */
    void openSamsung(boolean notifications) {
        closeNow();
        h.postDelayed(() -> performGlobalAction(notifications
                ? GLOBAL_ACTION_NOTIFICATIONS : GLOBAL_ACTION_QUICK_SETTINGS), 150);
    }
}
