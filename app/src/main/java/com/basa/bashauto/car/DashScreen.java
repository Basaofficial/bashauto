package com.basa.bashauto.car;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.car.app.AppManager;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.Template;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.core.graphics.drawable.IconCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.basa.bashauto.Actions;
import com.basa.bashauto.DashRenderer;
import com.basa.bashauto.Gps;
import com.basa.bashauto.Music;
import com.basa.bashauto.R;
import com.basa.bashauto.State;

/**
 * Ekran u autu. Prijavljen kao navigaciona aplikacija, pa smije sam crtati po cijelom ekranu
 * (isti dash dizajn kao na telefonu). Dodir i skrol idu kroz SurfaceCallback.
 */
public class DashScreen extends Screen implements DefaultLifecycleObserver {
    private final DashRenderer r = new DashRenderer(false);
    private final Handler h = new Handler(Looper.getMainLooper());
    private Surface surface;
    private int w, hgt;
    private Rect visible;
    private boolean lastPlaying;

    private final Actions.Phone host = new Actions.Phone() {
        @Override public void openSettings() { }
        @Override public void openDest() { openDestination(); }
        @Override public void openUpdate() { State.I.toast("Nova verzija – otvori #Bash Auto na telefonu"); }
    };

    private void openDestination() {
        getScreenManager().push(new DestScreen(getCarContext()));
    }

    private final Runnable onState = () -> {
        render();
        boolean p = State.I.cur().playing;
        if (p != lastPlaying) { lastPlaying = p; invalidate(); }
    };

    private final Runnable tick = new Runnable() {
        @Override public void run() { render(); h.postDelayed(this, 1000); }
    };

    private final SurfaceCallback cb = new SurfaceCallback() {
        @Override
        public void onSurfaceAvailable(@NonNull SurfaceContainer sc) {
            surface = sc.getSurface();
            w = sc.getWidth();
            hgt = sc.getHeight();
            render();
        }

        @Override
        public void onVisibleAreaChanged(@NonNull Rect area) {
            visible = new Rect(area);
            render();
        }

        @Override
        public void onStableAreaChanged(@NonNull Rect area) { }

        @Override
        public void onSurfaceDestroyed(@NonNull SurfaceContainer sc) {
            surface = null;
        }

        @Override
        public void onScroll(float dx, float dy) {
            r.scrollBy(dy);
            render();
        }

        @Override
        public void onFling(float vx, float vy) {
            r.scrollRows(vy < 0 ? r.page() : -r.page());
            render();
        }

        @Override
        public void onClick(float x, float y) {
            Actions.handle(getCarContext(), r, r.hit(x, y), host);
            render();
        }
    };

    public DashScreen(@NonNull CarContext c) {
        super(c);
        getLifecycle().addObserver(this);
    }

    @Override
    public void onCreate(@NonNull LifecycleOwner owner) {
        getCarContext().getCarService(AppManager.class).setSurfaceCallback(cb);
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        State.I.add(onState);
        Music.connect(getCarContext());
        Gps.acquire(getCarContext());
        h.post(tick);
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        h.removeCallbacks(tick);
        State.I.remove(onState);
        Gps.release(getCarContext());
    }

    private void render() {
        Surface s = surface;
        if (s == null || !s.isValid() || w <= 0 || hgt <= 0) return;
        Canvas c = null;
        try {
            c = s.lockCanvas(null);
            r.draw(c, w, hgt, visible);
        } catch (Exception ignored) {
        } finally {
            if (c != null) {
                try { s.unlockCanvasAndPost(c); } catch (Exception ignored) { }
            }
        }
    }

    private CarIcon icon(int res) {
        return new CarIcon.Builder(IconCompat.createWithResource(getCarContext(), res)).build();
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        boolean playing = State.I.cur().playing;
        lastPlaying = playing;
        ActionStrip strip = new ActionStrip.Builder()
                .addAction(new Action.Builder().setIcon(icon(R.drawable.ic_search))
                        .setOnClickListener(this::openDestination).build())
                .addAction(new Action.Builder().setIcon(icon(R.drawable.ic_prev))
                        .setOnClickListener(() -> Actions.handle(getCarContext(), r, fake("prev"), null)).build())
                .addAction(new Action.Builder().setIcon(icon(playing ? R.drawable.ic_pause : R.drawable.ic_play))
                        .setOnClickListener(() -> Actions.handle(getCarContext(), r, fake("play"), null)).build())
                .addAction(new Action.Builder().setIcon(icon(R.drawable.ic_next))
                        .setOnClickListener(() -> Actions.handle(getCarContext(), r, fake("next"), null)).build())
                .build();
        return new NavigationTemplate.Builder().setActionStrip(strip).build();
    }

    private DashRenderer.Hit fake(String a) {
        return DashRenderer.Hit.of(a);
    }
}
