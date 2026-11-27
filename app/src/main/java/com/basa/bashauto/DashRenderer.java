package com.basa.bashauto;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Crta cijeli "dash" ekran na Canvas: lijevo mini navigacija, centar player, desno pjesme.
 * Isti kod crta i na telefonu i na ekranu auta. Sve se računa iz veličine ekrana (responsivno).
 */
public class DashRenderer {
    public static class Hit {
        public final RectF r;
        public final String a;
        public final int i;
        public float fx;

        Hit(RectF r, String a, int i) { this.r = r; this.a = a; this.i = i; }

        public static Hit of(String a) { return new Hit(new RectF(), a, 0); }
    }

    static final int BG = 0xFF000000;
    static final int G = 0xFF00E676;
    static final int G_DIM = 0x5500E676;
    static final int G_SOFT = 0x1F00E676;
    static final int LINE = 0xFF0F2A1A;
    static final int CARD = 0xFF040806;
    static final int T = 0xFFF1F5F2;
    static final int M = 0xFF7C8A82;
    static final int RED = 0xFFFF3B30;
    static final int RED_SOFT = 0x33FF3B30;
    static final String[] DAYS = {"NED", "PON", "UTO", "SRI", "ČET", "PET", "SUB"};

    final boolean phone;
    final List<Hit> hits = new ArrayList<>();
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    final Typeface reg = Typeface.create("sans-serif-condensed", Typeface.NORMAL);
    final Typeface bold = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    final Typeface mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
    final SimpleDateFormat hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault());
    final SimpleDateFormat dm = new SimpleDateFormat("dd.MM.", Locale.getDefault());

    float u = 1f;
    float rowH = 34f;
    int visibleRows = 1;
    float scrollAcc;
    RectF listRect = new RectF();

    public DashRenderer(boolean phone) {
        this.phone = phone;
        stroke.setStyle(Paint.Style.STROKE);
        fill.setStyle(Paint.Style.FILL);
    }

    // ================= ulaz =================

    public Hit hit(float x, float y) {
        for (int k = hits.size() - 1; k >= 0; k--) {
            Hit h = hits.get(k);
            if (h.r.contains(x, y)) {
                h.fx = h.r.width() > 0 ? (x - h.r.left) / h.r.width() : 0;
                return h;
            }
        }
        return null;
    }

    public boolean inList(float x, float y) { return listRect.contains(x, y); }

    /** dy > 0 = lista ide prema dolje. */
    public void scrollBy(float dy) {
        scrollAcc += dy;
        int step = 0;
        while (scrollAcc > rowH) { scrollAcc -= rowH; step++; }
        while (scrollAcc < -rowH) { scrollAcc += rowH; step--; }
        if (step != 0) scrollRows(step);
    }

    public void scrollRows(int n) {
        State s = State.I;
        int t = s.tab.ordinal();
        int max = Math.max(0, s.list(s.tab).size() - visibleRows);
        s.scroll[t] = Math.max(0, Math.min(max, s.scroll[t] + n));
        s.changed();
    }

    public int page() { return Math.max(1, visibleRows - 1); }

    /** Skrolaj listu da se vidi pjesma koja svira. */
    public void reveal() {
        State s = State.I;
        List<Track> l = s.list(s.tab);
        int idx = currentIndex(s, l);
        if (idx < 0) return;
        int t = s.tab.ordinal();
        if (idx < s.scroll[t] || idx >= s.scroll[t] + visibleRows) {
            s.scroll[t] = Math.max(0, Math.min(Math.max(0, l.size() - visibleRows), idx - visibleRows / 2));
        }
    }

    // ================= crtanje =================

    public void draw(Canvas c, int W, int H, Rect area) {
        hits.clear();
        State s = State.I;
        c.drawColor(BG);
        Rect a = (area == null || area.isEmpty()) ? new Rect(0, 0, W, H) : area;
        float x0 = a.left, y0 = a.top, w = a.width(), h = a.height();
        boolean land = w > h * 1.15f;
        u = land ? Math.min(w / 820f, h / 440f) : Math.min(w / 400f, h / 760f);
        u = Math.max(0.6f, u);
        float p = 8 * u;

        grid(c, a);

        float hh = 30 * u;
        header(c, new RectF(x0 + p, y0 + p * 0.6f, x0 + w - p, y0 + p * 0.6f + hh), s);
        float top = y0 + p * 0.6f + hh + p * 0.7f;
        float bottom = y0 + h - p;

        RectF L, C, R;
        if (land) {
            float lw = w * 0.25f, rw = w * 0.31f;
            float cw = w - lw - rw - 4 * p;
            L = new RectF(x0 + p, top, x0 + p + lw, bottom);
            C = new RectF(L.right + p, top, L.right + p + cw, bottom);
            R = new RectF(C.right + p, top, x0 + w - p, bottom);
        } else {
            float av = bottom - top - 2 * p;
            L = new RectF(x0 + p, top, x0 + w - p, top + av * 0.22f);
            C = new RectF(L.left, L.bottom + p, L.right, L.bottom + p + av * 0.40f);
            R = new RectF(L.left, C.bottom + p, L.right, bottom);
        }
        nav(c, L, s);
        player(c, C, s);
        list(c, R, s);
        toast(c, a, s);
    }

    void grid(Canvas c, Rect a) {
        stroke.setStrokeWidth(1);
        stroke.setColor(0x0A00E676);
        float step = 24 * u;
        for (float x = a.left; x < a.right; x += step) c.drawLine(x, a.top, x, a.bottom, stroke);
        for (float y = a.top; y < a.bottom; y += step) c.drawLine(a.left, y, a.right, y, stroke);
    }

    void header(Canvas c, RectF r, State s) {
        float cy = r.centerY();
        // logo
        float ls = r.height() * 0.62f;
        RectF lr = new RectF(r.left, cy - ls / 2, r.left + ls, cy + ls / 2);
        stroke.setStrokeWidth(1);
        stroke.setColor(G);
        c.drawRoundRect(lr, 4 * u, 4 * u, stroke);
        arrow(c, lr.centerX(), lr.centerY(), ls * 0.62f, 0, G);
        float x = lr.right + 8 * u;
        x += text(c, "#BASH", x, cy + 5 * u, 14 * u, G, bold, 0.18f, Paint.Align.LEFT) + 5 * u;
        x += text(c, "AUTO", x, cy + 5 * u, 14 * u, T, reg, 0.18f, Paint.Align.LEFT) + 14 * u;
        float cw = 74 * u;
        if (x + cw < r.centerX() - 40 * u) {
            RectF dr = new RectF(x, r.top + 2 * u, x + cw, r.bottom - 2 * u);
            button(c, dr, false, "dest", 0);
            pin(c, dr.left + 13 * u, dr.centerY(), dr.height() * 0.55f, G);
            text(c, "CILJ", dr.left + 24 * u, dr.centerY() + 4 * u, 11 * u, G, bold, 0.2f, Paint.Align.LEFT, cw - 26 * u);
        }

        // sat u sredini
        Date now = new Date();
        text(c, hhmm.format(now), r.centerX(), cy + 7 * u, 20 * u, T, mono, 0.05f, Paint.Align.CENTER);

        // desno: datum, GPS, postavke
        float rx = r.right;
        if (phone) {
            float gs = r.height();
            RectF gr = new RectF(rx - gs, r.top, rx, r.bottom);
            button(c, gr, false, "settings", 0);
            gear(c, gr.centerX(), gr.centerY(), gs * 0.5f, G);
            rx = gr.left - 10 * u;
        }
        if (s.updateVer != null) {
            tp.setTextSize(9.5f * u);
            tp.setTypeface(bold);
            tp.setLetterSpacing(0.15f);
            String ul = "UPDATE " + s.updateVer;
            float uw = tp.measureText(ul) + 16 * u;
            RectF ur = new RectF(rx - uw, r.top + 4 * u, rx, r.bottom - 4 * u);
            button(c, ur, true, "update", 0);
            text(c, ul, ur.centerX(), ur.centerY() + 3.5f * u, 9.5f * u, BG, bold, 0.15f, Paint.Align.CENTER);
            rx = ur.left - 10 * u;
        }
        Calendar cal = Calendar.getInstance();
        String d = DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1] + "  " + dm.format(now);
        float dw = text(c, d, rx, cy + 4 * u, 11 * u, M, bold, 0.1f, Paint.Align.RIGHT);
        rx -= dw + 12 * u;
        fill.setColor(s.gpsOk ? G : 0xFF5A2A2A);
        c.drawCircle(rx - 3 * u, cy, 3.5f * u, fill);
        text(c, "GPS", rx - 10 * u, cy + 4 * u, 10 * u, s.gpsOk ? G : M, bold, 0.15f, Paint.Align.RIGHT);

        stroke.setColor(G_DIM);
        c.drawLine(r.left, r.bottom + 4 * u, r.right, r.bottom + 4 * u, stroke);
    }

    void panel(Canvas c, RectF r, String label) {
        float rad = 7 * u;
        fill.setColor(CARD);
        c.drawRoundRect(r, rad, rad, fill);
        stroke.setStrokeWidth(1);
        stroke.setColor(G_DIM);
        c.drawRoundRect(r, rad, rad, stroke);
        // svijetli uglovi kao na instrument tabli
        stroke.setColor(G);
        float k = 12 * u;
        c.drawLine(r.left + rad, r.top, r.left + rad + k, r.top, stroke);
        c.drawLine(r.right - rad - k, r.bottom, r.right - rad, r.bottom, stroke);
        if (label != null) text(c, label, r.left + 10 * u, r.top + 16 * u, 9 * u, M, bold, 0.22f, Paint.Align.LEFT);
    }

    // ---------------- NAVIGACIJA ----------------
    void nav(Canvas c, RectF r, State s) {
        panel(c, r, s.navActive() ? (s.navApp == null ? "NAVIGACIJA" : s.navApp.toUpperCase(Locale.ROOT)) : "NAVIGACIJA");
        boolean wide = r.width() > r.height() * 1.6f;
        boolean radar = s.radarDist >= 0;
        if (wide) {
            float pad = 10 * u;
            float gs = Math.min(r.height() - 2 * pad, r.width() * 0.28f);
            RectF ir = new RectF(r.left + pad, r.top + 22 * u, r.left + pad + gs * 0.8f, r.top + 22 * u + gs * 0.8f);
            if (ir.bottom > r.bottom - pad) ir.bottom = r.bottom - pad;
            navIcon(c, ir, s);
            RectF info = new RectF(ir.right + 12 * u, r.top + 22 * u, r.right - gs - 2 * pad, r.bottom - pad);
            navInfo(c, info, s, false);
            float gr = gs / 2f;
            gauge(c, r.right - pad - gr, r.centerY() + 6 * u, gr * 0.9f, s.speed);
            tripBox(c, new RectF(info.left, r.bottom - pad - 22 * u, info.right, r.bottom - pad), s);
            if (radar) radarBanner(c, new RectF(info.left, r.top + 4 * u, info.right, r.top + 4 * u + 30 * u), s);
            return;
        }
        float pad = 10 * u;
        float statsH = 40 * u;
        float gaugeR = Math.min(r.width() * 0.34f, (r.height() - statsH) * 0.2f);
        float iconTop = r.top + (radar ? 62 * u : 26 * u);
        float iconS = Math.min(r.width() * 0.5f, r.height() * (radar ? 0.18f : 0.24f));
        RectF ir = new RectF(r.centerX() - iconS / 2, iconTop, r.centerX() + iconS / 2, iconTop + iconS);
        if (radar) radarBanner(c, new RectF(r.left + pad, r.top + 22 * u, r.right - pad, r.top + 56 * u), s);
        navIcon(c, ir, s);
        float gcy = r.bottom - pad - statsH - 6 * u - gaugeR * 0.75f;
        RectF info = new RectF(r.left + pad, ir.bottom + 8 * u, r.right - pad, gcy - gaugeR - 6 * u);
        navInfo(c, info, s, true);
        gauge(c, r.centerX(), gcy, gaugeR, s.speed);
        tripBox(c, new RectF(r.left + pad, r.bottom - pad - statsH, r.right - pad, r.bottom - pad), s);
    }

    void navIcon(Canvas c, RectF ir, State s) {
        if (s.navActive() && s.navIcon != null) {
            Bitmap b = s.navIcon;
            float sc = Math.min(ir.width() / b.getWidth(), ir.height() / b.getHeight());
            float bw = b.getWidth() * sc, bh = b.getHeight() * sc;
            RectF dst = new RectF(ir.centerX() - bw / 2, ir.centerY() - bh / 2, ir.centerX() + bw / 2, ir.centerY() + bh / 2);
            bmp.setColorFilter(new PorterDuffColorFilter(G, PorterDuff.Mode.SRC_IN));
            c.drawBitmap(b, null, dst, bmp);
            bmp.setColorFilter(null);
        } else if (s.navActive()) {
            arrow(c, ir.centerX(), ir.centerY(), Math.min(ir.width(), ir.height()) * 0.8f, 0, G);
        } else {
            compass(c, ir.centerX(), ir.centerY(), Math.min(ir.width(), ir.height()) / 2f, s);
        }
    }

    void navInfo(Canvas c, RectF r, State s, boolean center) {
        Paint.Align al = center ? Paint.Align.CENTER : Paint.Align.LEFT;
        float x = center ? r.centerX() : r.left;
        if (r.height() < 14 * u) return;
        if (s.navActive()) {
            float y = r.top + 18 * u;
            text(c, s.navTitle == null ? "" : s.navTitle, x, y, 18 * u, T, bold, 0, al, r.width());
            y += 6 * u;
            if (s.navText != null && r.bottom - y > 12 * u) {
                int lines = r.bottom - y > 34 * u ? 2 : 1;
                y += multi(c, s.navText, r.left, y, r.width(), 11 * u, M, reg, lines, center);
            }
            if (s.navSub != null && r.bottom - y > 12 * u)
                text(c, s.navSub, x, y + 13 * u, 10 * u, G, bold, 0.05f, al, r.width());
        } else {
            float y = r.top + 16 * u;
            text(c, "SLOBODNA VOŽNJA", x, y, 13 * u, T, bold, 0.12f, al, r.width());
            String hint = s.radarOn && s.radarTotal > 0
                    ? (s.radarsNear.isEmpty() ? "Nema radara u krugu 2,5 km" : s.radarsNear.size() + " radar(a) u krugu 2,5 km")
                    : "Pritisni CILJ i upiši gdje ideš";
            if (r.bottom - y > 14 * u)
                multi(c, hint, r.left, y + 6 * u, r.width(), 9.5f * u, s.radarsNear.isEmpty() ? M : RED, reg, 2, center);
        }
    }

    void tripBox(Canvas c, RectF r, State s) {
        float gap = 6 * u;
        RectF a = new RectF(r.left, r.top, r.centerX() - gap / 2, r.bottom);
        RectF b = new RectF(r.centerX() + gap / 2, r.top, r.right, r.bottom);
        button(c, a, false, "trip", 0);
        stroke.setColor(G_DIM);
        c.drawRoundRect(b, 5 * u, 5 * u, stroke);
        boolean tall = r.height() > 30 * u;
        if (tall) {
            text(c, "TRIP", a.centerX(), a.top + 12 * u, 8 * u, M, bold, 0.2f, Paint.Align.CENTER);
            text(c, String.format(Locale.US, "%.1f km", s.trip), a.centerX(), a.bottom - 7 * u, 13 * u, T, mono, 0, Paint.Align.CENTER, a.width() - 4 * u);
            text(c, "SMJER", b.centerX(), b.top + 12 * u, 8 * u, M, bold, 0.2f, Paint.Align.CENTER);
            text(c, s.hasBearing ? Gps.dir(s.bearing) + "  " + Math.round(s.bearing) + "°" : "--",
                    b.centerX(), b.bottom - 7 * u, 13 * u, G, mono, 0, Paint.Align.CENTER, b.width() - 4 * u);
        } else {
            text(c, String.format(Locale.US, "TRIP %.1f km", s.trip), a.centerX(), a.centerY() + 4 * u, 10.5f * u, T, mono, 0, Paint.Align.CENTER, a.width() - 4 * u);
            text(c, s.hasBearing ? Gps.dir(s.bearing) + " " + Math.round(s.bearing) + "°" : "SMJER --",
                    b.centerX(), b.centerY() + 4 * u, 10.5f * u, G, mono, 0, Paint.Align.CENTER, b.width() - 4 * u);
        }
    }

    void gauge(Canvas c, float cx, float cy, float rad, float speed) {
        if (rad < 8) return;
        RectF o = new RectF(cx - rad, cy - rad, cx + rad, cy + rad);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeWidth(Math.max(2f, 5 * u));
        stroke.setColor(LINE);
        c.drawArc(o, 150, 240, false, stroke);
        float f = Math.min(1f, speed / 200f);
        stroke.setColor(G);
        if (f > 0) c.drawArc(o, 150, 240 * f, false, stroke);
        stroke.setStrokeCap(Paint.Cap.BUTT);
        stroke.setStrokeWidth(1);
        stroke.setColor(G_DIM);
        for (int i = 0; i <= 10; i++) {
            double an = Math.toRadians(150 + 24 * i);
            float r1 = rad * 0.72f, r2 = rad * (i % 5 == 0 ? 0.6f : 0.66f);
            c.drawLine(cx + (float) Math.cos(an) * r1, cy + (float) Math.sin(an) * r1,
                    cx + (float) Math.cos(an) * r2, cy + (float) Math.sin(an) * r2, stroke);
        }
        boolean over = State.I.radarDist >= 0 && State.I.radarMax > 0 && speed > State.I.radarMax + 3;
        text(c, String.valueOf(Math.round(speed)), cx, cy + rad * 0.18f, rad * 0.58f, over ? RED : T, mono, 0, Paint.Align.CENTER);
        text(c, "km/h", cx, cy + rad * 0.48f, Math.max(8 * u, rad * 0.17f), G, bold, 0.15f, Paint.Align.CENTER);
    }

    void compass(Canvas c, float cx, float cy, float rad, State s) {
        stroke.setStrokeWidth(1);
        stroke.setColor(G_DIM);
        c.drawCircle(cx, cy, rad, stroke);
        c.drawCircle(cx, cy, rad * 0.78f, stroke);
        for (int i = 0; i < 12; i++) {
            double an = Math.toRadians(i * 30);
            c.drawLine(cx + (float) Math.sin(an) * rad * 0.86f, cy - (float) Math.cos(an) * rad * 0.86f,
                    cx + (float) Math.sin(an) * rad, cy - (float) Math.cos(an) * rad, stroke);
        }
        text(c, "S", cx, cy - rad * 0.55f, rad * 0.22f, M, bold, 0, Paint.Align.CENTER);
        for (Radars.Cam cam : s.radarsNear) {
            double an = Math.toRadians(cam.brg);
            float d = Math.min(1f, cam.dist / Radars.SHOW) * rad * 0.95f;
            float px = cx + (float) Math.sin(an) * d, py = cy - (float) Math.cos(an) * d;
            fill.setColor(cam.ahead ? RED : 0xFFFF8A80);
            c.drawCircle(px, py, Math.max(2.5f, rad * 0.07f), fill);
            stroke.setColor(RED);
            c.drawCircle(px, py, Math.max(4f, rad * 0.13f), stroke);
        }
        stroke.setColor(G_DIM);
        arrow(c, cx, cy + rad * 0.05f, rad * 0.9f, s.hasBearing ? s.bearing : 0, s.gpsOk ? G : M);
    }

    /** Navigaciona strelica (chevron), okrenuta za deg stepeni. */
    void arrow(Canvas c, float cx, float cy, float size, float deg, int col) {
        Path pa = new Path();
        float h = size / 2f;
        pa.moveTo(0, -h);
        pa.lineTo(h * 0.72f, h * 0.8f);
        pa.lineTo(0, h * 0.42f);
        pa.lineTo(-h * 0.72f, h * 0.8f);
        pa.close();
        c.save();
        c.translate(cx, cy);
        c.rotate(deg);
        fill.setColor(col);
        c.drawPath(pa, fill);
        c.restore();
    }

    void radarBanner(Canvas c, RectF r, State s) {
        boolean blink = (SystemClock.elapsedRealtime() / 500) % 2 == 0;
        boolean over = s.radarMax > 0 && s.speed > s.radarMax + 3;
        fill.setColor(over && blink ? 0x66FF3B30 : RED_SOFT);
        c.drawRoundRect(r, 5 * u, 5 * u, fill);
        stroke.setStrokeWidth(1);
        stroke.setColor(RED);
        c.drawRoundRect(r, 5 * u, 5 * u, stroke);
        float sr = r.height() * 0.38f;
        float sx = r.right - 6 * u - sr;
        if (s.radarMax > 0) {
            // znak ograničenja
            fill.setColor(0xFFFFFFFF);
            c.drawCircle(sx, r.centerY(), sr, fill);
            stroke.setStrokeWidth(Math.max(2f, sr * 0.2f));
            c.drawCircle(sx, r.centerY(), sr * 0.9f, stroke);
            stroke.setStrokeWidth(1);
            text(c, String.valueOf(s.radarMax), sx, r.centerY() + sr * 0.35f, sr * 0.95f, BG, bold, 0, Paint.Align.CENTER);
        }
        float tx = r.left + 8 * u;
        float tw = (s.radarMax > 0 ? sx - sr : r.right) - tx - 6 * u;
        String d = s.radarDist < 1000 ? (Math.round(s.radarDist / 10f) * 10) + " m" : String.format(Locale.US, "%.1f km", s.radarDist / 1000f);
        text(c, "RADAR", tx, r.centerY() - 1 * u, 8.5f * u, RED, bold, 0.25f, Paint.Align.LEFT, tw);
        text(c, d, tx, r.centerY() + 11 * u, 13 * u, T, mono, 0, Paint.Align.LEFT, tw);
    }

    void pin(Canvas c, float cx, float cy, float s, int col) {
        Path pa = new Path();
        float rr = s * 0.36f;
        pa.addCircle(cx, cy - s * 0.12f, rr, Path.Direction.CW);
        pa.moveTo(cx - rr * 0.85f, cy - s * 0.02f);
        pa.lineTo(cx, cy + s * 0.5f);
        pa.lineTo(cx + rr * 0.85f, cy - s * 0.02f);
        pa.close();
        fill.setColor(col);
        c.drawPath(pa, fill);
        fill.setColor(BG);
        c.drawCircle(cx, cy - s * 0.12f, rr * 0.4f, fill);
    }

    // ---------------- PLAYER ----------------
    void player(Canvas c, RectF r, State s) {
        panel(c, r, null);
        State.Now n = s.cur();
        boolean wide = r.width() > r.height() * 1.25f;
        float pad = 12 * u;

        // gornja traka: izvor + stanje
        String src = s.playing == State.Src.YM ? (n.app.isEmpty() ? "YMUSIC" : n.app.toUpperCase(Locale.ROOT))
                : s.ownSrc == State.Src.RADIO ? "RADIO" : "MP3";
        float bx = r.left + pad, by = r.top + pad;
        tp.setTextSize(9 * u);
        tp.setTypeface(bold);
        tp.setLetterSpacing(0.2f);
        float bw = tp.measureText(src) + 22 * u;
        RectF badge = new RectF(bx, by, bx + Math.min(bw, r.width() * 0.6f), by + 18 * u);
        stroke.setStrokeWidth(1);
        stroke.setColor(G);
        c.drawRoundRect(badge, 9 * u, 9 * u, stroke);
        fill.setColor(n.playing ? G : M);
        c.drawCircle(badge.left + 9 * u, badge.centerY(), 3 * u, fill);
        text(c, src, badge.left + 16 * u, badge.centerY() + 3.2f * u, 9 * u, G, bold, 0.2f, Paint.Align.LEFT, badge.width() - 20 * u);
        String st = n.buffering ? "UČITAVA…" : n.playing ? "SVIRA" : (n.title.isEmpty() ? "SPREMAN" : "PAUZA");
        text(c, st, r.right - pad, badge.centerY() + 3.2f * u, 9 * u, n.playing ? G : M, bold, 0.22f, Paint.Align.RIGHT);

        float playS = Math.min(58 * u, (wide ? r.width() * 0.5f : r.width()) / 4.2f);
        float infoH = 20 * u + 16 * u + 30 * u + playS + 10 * u;
        RectF art, info;
        if (wide) {
            float s0 = Math.min(r.height() - badge.height() - 3 * pad, r.width() * 0.42f);
            art = new RectF(r.left + pad, badge.bottom + pad, r.left + pad + s0, badge.bottom + pad + s0);
            info = new RectF(art.right + pad * 1.4f, badge.bottom + pad, r.right - pad, r.bottom - pad);
        } else {
            float availH = r.bottom - pad - infoH - (badge.bottom + pad);
            float s0 = Math.max(0, Math.min(r.width() - 2.4f * pad, availH));
            art = new RectF(r.centerX() - s0 / 2, badge.bottom + pad, r.centerX() + s0 / 2, badge.bottom + pad + s0);
            info = new RectF(r.left + pad, art.bottom + 4 * u, r.right - pad, r.bottom - pad);
        }
        if (art.width() > 20 * u) art(c, n, art, s);
        playerInfo(c, info, n, s, playS, wide);
    }

    void art(Canvas c, State.Now n, RectF ar, State s) {
        float rad = 8 * u;
        c.save();
        Path clip = new Path();
        clip.addRoundRect(ar, rad, rad, Path.Direction.CW);
        c.clipPath(clip);
        if (n.art != null && !n.art.isRecycled()) {
            Bitmap b = n.art;
            float sc = Math.max(ar.width() / b.getWidth(), ar.height() / b.getHeight());
            float sw = ar.width() / sc, sh = ar.height() / sc;
            Rect src = new Rect((int) ((b.getWidth() - sw) / 2), (int) ((b.getHeight() - sh) / 2),
                    (int) ((b.getWidth() + sw) / 2), (int) ((b.getHeight() + sh) / 2));
            c.drawBitmap(b, src, ar, bmp);
        } else {
            fill.setColor(0xFF06110B);
            c.drawRect(ar, fill);
            float cx = ar.centerX(), cy = ar.centerY(), rr = ar.width() * 0.4f;
            stroke.setStrokeWidth(1);
            boolean radio = s.playing != State.Src.YM && s.ownSrc == State.Src.RADIO;
            if (radio) {
                for (int i = 1; i <= 4; i++) {
                    stroke.setColor(i == 1 ? G : G_DIM);
                    RectF o = new RectF(cx - rr * i / 4f, cy - rr * i / 4f, cx + rr * i / 4f, cy + rr * i / 4f);
                    c.drawArc(o, -60, 120, false, stroke);
                    c.drawArc(o, 120, 120, false, stroke);
                }
                fill.setColor(G);
                c.drawCircle(cx, cy, rr * 0.1f, fill);
            } else {
                // ploča
                float rot = n.playing ? (SystemClock.elapsedRealtime() % 6000) / 6000f * 360f : 0;
                for (int i = 0; i < 9; i++) {
                    stroke.setColor(i % 3 == 0 ? G_DIM : LINE);
                    c.drawCircle(cx, cy, rr * (1f - i * 0.08f), stroke);
                }
                fill.setColor(G);
                c.drawCircle(cx, cy, rr * 0.24f, fill);
                fill.setColor(BG);
                c.drawCircle(cx, cy, rr * 0.04f, fill);
                c.save();
                c.rotate(rot, cx, cy);
                stroke.setColor(G);
                c.drawArc(new RectF(cx - rr * 0.8f, cy - rr * 0.8f, cx + rr * 0.8f, cy + rr * 0.8f), -40, 30, false, stroke);
                c.restore();
            }
        }
        c.restore();
        stroke.setStrokeWidth(1);
        stroke.setColor(G);
        c.drawRoundRect(ar, rad, rad, stroke);
    }

    void playerInfo(Canvas c, RectF r, State.Now n, State s, float playS, boolean wide) {
        float cx = r.centerX();
        Paint.Align al = wide ? Paint.Align.LEFT : Paint.Align.CENTER;
        float tx = wide ? r.left : cx;
        // dugmad – odozdo
        float by = r.bottom - playS;
        float bs = playS * 0.78f, gap = 14 * u;
        RectF play = new RectF(cx - playS / 2, by, cx + playS / 2, by + playS);
        RectF prev = new RectF(play.left - gap - bs, by + (playS - bs) / 2, play.left - gap, by + (playS + bs) / 2);
        RectF next = new RectF(play.right + gap, prev.top, play.right + gap + bs, prev.bottom);
        button(c, prev, false, "prev", 0);
        icon(c, "prev", prev.centerX(), prev.centerY(), bs * 0.42f, G);
        button(c, play, true, "play", 0);
        icon(c, n.playing ? "pause" : "play", play.centerX(), play.centerY(), playS * 0.42f, BG);
        button(c, next, false, "next", 0);
        icon(c, "next", next.centerX(), next.centerY(), bs * 0.42f, G);

        // traka napretka
        float py = by - 24 * u;
        boolean live = s.playing != State.Src.YM && s.ownSrc == State.Src.RADIO;
        if (live) {
            String l = "●  UŽIVO";
            text(c, l, cx, py + 4 * u, 10 * u, G, bold, 0.25f, Paint.Align.CENTER);
        } else {
            RectF bar = new RectF(r.left, py - 1.5f * u, r.right, py + 1.5f * u);
            fill.setColor(LINE);
            c.drawRoundRect(bar, 2 * u, 2 * u, fill);
            long pos = n.position();
            float f = n.dur > 0 ? Math.min(1f, pos / (float) n.dur) : 0;
            fill.setColor(G);
            c.drawRoundRect(new RectF(bar.left, bar.top, bar.left + bar.width() * f, bar.bottom), 2 * u, 2 * u, fill);
            c.drawCircle(bar.left + bar.width() * f, py, 4 * u, fill);
            text(c, time(pos), r.left, py + 14 * u, 9 * u, M, mono, 0, Paint.Align.LEFT);
            text(c, n.dur > 0 ? time(n.dur) : "--:--", r.right, py + 14 * u, 9 * u, M, mono, 0, Paint.Align.RIGHT);
            hits.add(new Hit(new RectF(bar.left, py - 12 * u, bar.right, py + 8 * u), "seek", 0));
        }

        // naslov i izvođač
        float ay = py - 18 * u;
        float tyy = ay - 18 * u;
        String title = n.title.isEmpty() ? (s.playing == State.Src.YM ? "Pokreni pjesmu u YMusic" : "Izaberi pjesmu desno") : n.title;
        text(c, title, tx, tyy, 17 * u, T, bold, 0, al, r.width());
        text(c, n.artist, tx, ay, 12 * u, G, reg, 0.02f, al, r.width());
    }

    // ---------------- LISTA ----------------
    void list(Canvas c, RectF r, State s) {
        panel(c, r, null);
        float pad = 8 * u;
        // tabovi
        String[] tabs = {"MP3", "RADIO", "YMUSIC"};
        float th = 26 * u, tw = (r.width() - 2 * pad - 2 * 6 * u) / 3f;
        for (int i = 0; i < 3; i++) {
            RectF tr = new RectF(r.left + pad + i * (tw + 6 * u), r.top + pad, r.left + pad + i * (tw + 6 * u) + tw, r.top + pad + th);
            boolean on = s.tab.ordinal() == i;
            button(c, tr, on, "tab", i);
            text(c, tabs[i], tr.centerX(), tr.centerY() + 3.5f * u, 10 * u, on ? BG : G, bold, 0.18f, Paint.Align.CENTER, tr.width() - 4 * u);
        }
        float top = r.top + pad + th + 8 * u;
        float footH = 26 * u;
        float bottom = r.bottom - pad - footH - 6 * u;
        rowH = 36 * u;
        visibleRows = Math.max(1, (int) ((bottom - top) / rowH));
        listRect = new RectF(r.left, top, r.right, bottom);

        List<Track> l = s.list(s.tab);
        int t = s.tab.ordinal();
        int max = Math.max(0, l.size() - visibleRows);
        if (s.scroll[t] > max) s.scroll[t] = max;
        int start = s.scroll[t];
        int cur = currentIndex(s, l);

        if (l.isEmpty()) {
            String msg = s.tab == State.Src.MP3 ? s.mp3Msg
                    : s.tab == State.Src.RADIO ? s.radioMsg
                    : (!s.listenerOn ? "Uključi pristup obavijestima za #Bash Auto (⚙ na telefonu)"
                    : "Pokreni YMusic na telefonu i pusti pjesmu");
            if (msg == null || msg.isEmpty()) msg = "Prazno";
            multi(c, msg, r.left + 14 * u, top + (bottom - top) / 2 - 14 * u, r.width() - 28 * u, 11 * u, M, reg, 4, true);
        }
        for (int i = start; i < Math.min(l.size(), start + visibleRows); i++) {
            Track tr = l.get(i);
            float y = top + (i - start) * rowH;
            RectF row = new RectF(r.left + pad, y, r.right - pad, y + rowH);
            boolean on = i == cur;
            if (on) {
                fill.setColor(G_SOFT);
                c.drawRoundRect(row, 4 * u, 4 * u, fill);
                fill.setColor(G);
                c.drawRect(row.left, row.top + 5 * u, row.left + 2.5f * u, row.bottom - 5 * u, fill);
            }
            float nx = row.left + 8 * u;
            String num = on ? "▶" : String.format(Locale.US, "%02d", (i + 1) % 100);
            text(c, num, nx, row.centerY() + 3.5f * u, 9.5f * u, on ? G : M, mono, 0, Paint.Align.LEFT);
            float lx = nx + 24 * u, lw = row.right - lx - 4 * u;
            text(c, tr.title, lx, row.top + 15 * u, 12 * u, on ? G : T, on ? bold : reg, 0, Paint.Align.LEFT, lw);
            text(c, tr.sub, lx, row.top + 28 * u, 9.5f * u, M, reg, 0, Paint.Align.LEFT, lw);
            stroke.setStrokeWidth(1);
            stroke.setColor(LINE);
            c.drawLine(row.left, row.bottom, row.right, row.bottom, stroke);
            hits.add(new Hit(row, "row", i));
        }

        // donja traka: broj + gore/dolje
        float fy = r.bottom - pad - footH;
        String cnt = l.isEmpty() ? "0" : (start + 1) + "–" + Math.min(l.size(), start + visibleRows) + " / " + l.size();
        text(c, cnt, r.left + pad + 4 * u, fy + footH / 2 + 3.5f * u, 9.5f * u, M, mono, 0, Paint.Align.LEFT);
        float bw = 40 * u;
        RectF down = new RectF(r.right - pad - bw, fy, r.right - pad, fy + footH);
        RectF up = new RectF(down.left - 6 * u - bw, fy, down.left - 6 * u, fy + footH);
        RectF now = new RectF(up.left - 6 * u - bw, fy, up.left - 6 * u, fy + footH);
        button(c, now, false, "reveal", 0);
        fill.setColor(G);
        c.drawCircle(now.centerX(), now.centerY(), 3.5f * u, fill);
        stroke.setColor(G);
        c.drawCircle(now.centerX(), now.centerY(), 7 * u, stroke);
        button(c, up, false, "up", 0);
        icon(c, "up", up.centerX(), up.centerY(), footH * 0.4f, G);
        button(c, down, false, "down", 0);
        icon(c, "down", down.centerX(), down.centerY(), footH * 0.4f, G);
    }

    int currentIndex(State s, List<Track> l) {
        if (s.tab == State.Src.YM) {
            for (int i = 0; i < l.size(); i++) if (l.get(i).qid == s.ext.qid && s.ext.qid >= 0) return i;
            return l.size() == 1 && s.ext.connected ? 0 : -1;
        }
        if (s.ownSrc != s.tab || s.own.id == null) return -1;
        for (int i = 0; i < l.size(); i++) if (s.own.id.equals(l.get(i).id)) return i;
        return -1;
    }

    void toast(Canvas c, Rect a, State s) {
        if (s.toast == null || SystemClock.elapsedRealtime() - s.toastAt > 2500) return;
        float w = Math.min(a.width() * 0.6f, 360 * u), h = 34 * u;
        RectF r = new RectF(a.centerX() - w / 2, a.bottom - h - 18 * u, a.centerX() + w / 2, a.bottom - 18 * u);
        fill.setColor(0xF0000000);
        c.drawRoundRect(r, 6 * u, 6 * u, fill);
        stroke.setStrokeWidth(1);
        stroke.setColor(G);
        c.drawRoundRect(r, 6 * u, 6 * u, stroke);
        text(c, s.toast, r.centerX(), r.centerY() + 4 * u, 11.5f * u, T, bold, 0, Paint.Align.CENTER, r.width() - 16 * u);
    }

    // ================= pomoćno =================

    void button(Canvas c, RectF r, boolean on, String act, int i) {
        float rad = 6 * u;
        fill.setColor(on ? G : 0xFF000000);
        c.drawRoundRect(r, rad, rad, fill);
        stroke.setStrokeWidth(1);
        stroke.setColor(G);
        c.drawRoundRect(r, rad, rad, stroke);
        if (act != null) hits.add(new Hit(new RectF(r), act, i));
    }

    void icon(Canvas c, String k, float cx, float cy, float s, int col) {
        fill.setColor(col);
        Path pa = new Path();
        switch (k) {
            case "play":
                pa.moveTo(cx - s * 0.36f, cy - s * 0.5f);
                pa.lineTo(cx + s * 0.54f, cy);
                pa.lineTo(cx - s * 0.36f, cy + s * 0.5f);
                pa.close();
                c.drawPath(pa, fill);
                break;
            case "pause":
                c.drawRect(cx - s * 0.4f, cy - s * 0.48f, cx - s * 0.12f, cy + s * 0.48f, fill);
                c.drawRect(cx + s * 0.12f, cy - s * 0.48f, cx + s * 0.4f, cy + s * 0.48f, fill);
                break;
            case "next":
                pa.moveTo(cx - s * 0.45f, cy - s * 0.45f);
                pa.lineTo(cx + s * 0.25f, cy);
                pa.lineTo(cx - s * 0.45f, cy + s * 0.45f);
                pa.close();
                c.drawPath(pa, fill);
                c.drawRect(cx + s * 0.28f, cy - s * 0.45f, cx + s * 0.45f, cy + s * 0.45f, fill);
                break;
            case "prev":
                pa.moveTo(cx + s * 0.45f, cy - s * 0.45f);
                pa.lineTo(cx - s * 0.25f, cy);
                pa.lineTo(cx + s * 0.45f, cy + s * 0.45f);
                pa.close();
                c.drawPath(pa, fill);
                c.drawRect(cx - s * 0.45f, cy - s * 0.45f, cx - s * 0.28f, cy + s * 0.45f, fill);
                break;
            case "up":
                pa.moveTo(cx, cy - s * 0.4f);
                pa.lineTo(cx + s * 0.55f, cy + s * 0.3f);
                pa.lineTo(cx - s * 0.55f, cy + s * 0.3f);
                pa.close();
                c.drawPath(pa, fill);
                break;
            case "down":
                pa.moveTo(cx, cy + s * 0.4f);
                pa.lineTo(cx + s * 0.55f, cy - s * 0.3f);
                pa.lineTo(cx - s * 0.55f, cy - s * 0.3f);
                pa.close();
                c.drawPath(pa, fill);
                break;
        }
    }

    void gear(Canvas c, float cx, float cy, float s, int col) {
        stroke.setColor(col);
        stroke.setStrokeWidth(Math.max(1.5f, s * 0.14f));
        c.drawCircle(cx, cy, s * 0.28f, stroke);
        for (int i = 0; i < 8; i++) {
            double an = Math.toRadians(i * 45);
            c.drawLine(cx + (float) Math.cos(an) * s * 0.36f, cy + (float) Math.sin(an) * s * 0.36f,
                    cx + (float) Math.cos(an) * s * 0.5f, cy + (float) Math.sin(an) * s * 0.5f, stroke);
        }
        stroke.setStrokeWidth(1);
    }

    float text(Canvas c, String s, float x, float y, float size, int col, Typeface tf, float ls, Paint.Align al) {
        return text(c, s, x, y, size, col, tf, ls, al, 100000f);
    }

    /** Crta jedan red teksta, skraćuje sa "…" ako ne stane. Vraća širinu. */
    float text(Canvas c, String s, float x, float y, float size, int col, Typeface tf, float ls, Paint.Align al, float maxW) {
        if (s == null) s = "";
        tp.setTextSize(size);
        tp.setColor(col);
        tp.setTypeface(tf);
        tp.setLetterSpacing(ls);
        tp.setTextAlign(al);
        CharSequence e = maxW > 0 ? TextUtils.ellipsize(s, tp, maxW, TextUtils.TruncateAt.END) : s;
        c.drawText(e, 0, e.length(), x, y, tp);
        return tp.measureText(e, 0, e.length());
    }

    /** Više redova (do maxLines). Vraća visinu. */
    float multi(Canvas c, String s, float x, float y, float w, float size, int col, Typeface tf, int maxLines, boolean center) {
        if (s == null || s.isEmpty() || w <= 0) return 0;
        tp.setTextSize(size);
        tp.setColor(col);
        tp.setTypeface(tf);
        tp.setLetterSpacing(0);
        tp.setTextAlign(Paint.Align.LEFT);
        StaticLayout sl = StaticLayout.Builder.obtain(s, 0, s.length(), tp, (int) w)
                .setAlignment(center ? Layout.Alignment.ALIGN_CENTER : Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
        c.save();
        c.translate(x, y);
        sl.draw(c);
        c.restore();
        return sl.getHeight();
    }

    static String time(long ms) {
        long s = ms / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }
}
