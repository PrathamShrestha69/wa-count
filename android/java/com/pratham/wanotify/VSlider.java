package com.pratham.wanotify;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;

/** Tall rounded slider (brightness, volume): drag up or down from where you touch. */
final class VSlider extends View {
    interface Listener {
        void onChange(float level);
    }

    boolean dragging;
    private float level;
    private float startY;
    private float startLevel;
    private final Drawable icon;
    private final Listener listener;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF box = new RectF();

    VSlider(Context c, int iconRes, Listener listener) {
        super(c);
        this.icon = c.getDrawable(iconRes).mutate();
        this.listener = listener;
        track.setColor(Ui.CARD);
        fill.setColor(0xFFECEDEF);
    }

    void setLevel(float v) {
        level = Math.max(0f, Math.min(1f, v));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        float radius = Ui.dp(getContext(), 24);
        box.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(box, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        canvas.drawRect(box, track);
        canvas.drawRect(0, h * (1 - level), w, h, fill);
        canvas.restore();

        int size = Ui.dp(getContext(), 24);
        int bottom = h - Ui.dp(getContext(), 18);
        int left = (w - size) / 2;
        boolean covered = h * level > (h - bottom) + size / 2f;
        icon.setTint(covered ? 0xFF374151 : Ui.TEXT);
        icon.setBounds(left, bottom - size, left + size, bottom);
        icon.draw(canvas);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                dragging = true;
                startY = e.getY();
                startLevel = level;
                return true;
            case MotionEvent.ACTION_MOVE:
                setLevel(startLevel + (startY - e.getY()) / getHeight());
                listener.onChange(level);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
            default:
                return true;
        }
    }
}
