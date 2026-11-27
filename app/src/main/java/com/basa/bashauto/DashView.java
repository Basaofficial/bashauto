package com.basa.bashauto;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;

/** Dash ekran na telefonu – isti izgled kao u autu. */
public class DashView extends View {
    final DashRenderer r = new DashRenderer(true);
    Actions.Phone phone;
    private float downY, lastY;
    private boolean drag;
    private final int slop;

    public DashView(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setBackgroundColor(0xFF000000);
    }

    @Override
    protected void onDraw(Canvas c) {
        Rect area = new Rect(0, 0, getWidth(), getHeight());
        WindowInsets wi = getRootWindowInsets();
        if (wi != null) {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets in = wi.getInsets(WindowInsets.Type.displayCutout() | WindowInsets.Type.systemBars());
                area.set(in.left, in.top, getWidth() - in.right, getHeight() - in.bottom);
            } else if (Build.VERSION.SDK_INT >= 28 && wi.getDisplayCutout() != null) {
                android.view.DisplayCutout dc = wi.getDisplayCutout();
                area.set(dc.getSafeInsetLeft(), dc.getSafeInsetTop(),
                        getWidth() - dc.getSafeInsetRight(), getHeight() - dc.getSafeInsetBottom());
            }
        }
        r.draw(c, getWidth(), getHeight(), area);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = lastY = e.getY();
                drag = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!drag && Math.abs(e.getY() - downY) > slop && r.inList(e.getX(), downY)) drag = true;
                if (drag) {
                    r.scrollBy(lastY - e.getY());
                    lastY = e.getY();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!drag) {
                    Actions.handle(getContext(), r, r.hit(e.getX(), e.getY()), phone);
                    performClick();
                }
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() { return super.performClick(); }
}
