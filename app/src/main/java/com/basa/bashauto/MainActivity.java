package com.basa.bashauto;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity implements Updater.Ui {
    static volatile boolean visible;
    private AlertDialog updDialog;
    private DashView v;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable redraw = () -> { if (v != null) v.invalidate(); };
    private final Runnable tick = new Runnable() {
        @Override public void run() { if (v != null) v.invalidate(); h.postDelayed(this, 1000); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            getWindow().getAttributes().layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        v = new DashView(this);
        v.phone = new Actions.Phone() {
            @Override public void openSettings() { settings(); }
            @Override public void openDest() { dest(); }
            @Override public void openUpdate() { showUpdate(true); }
        };
        setContentView(v);
        immersive();
        askPerms();
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handleIntent(i);
    }

    private void handleIntent(Intent i) {
        if (i != null && i.getBooleanExtra("openUpdate", false)) {
            i.removeExtra("openUpdate");
            if (Updater.latest != null) showUpdate(true); else Updater.checkAsync(this, true);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        State.I.add(redraw);
        Music.connect(this);
        Gps.acquire(this);
        h.post(tick);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        Updater.ui = this;
        Updater.maybeCheck(this, 30 * 60_000L);
        if (Music.audioPerm(this) && State.I.mp3.isEmpty()) Music.loadMp3(this);
    }

    @Override
    protected void onPause() {
        visible = false;
        if (Updater.ui == this) Updater.ui = null;
        super.onPause();
    }

    @Override
    protected void onStop() {
        h.removeCallbacks(tick);
        State.I.remove(redraw);
        Gps.release(this);
        super.onStop();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    @SuppressWarnings("deprecation")
    private void immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void askPerms() {
        List<String> need = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            need.add(Manifest.permission.READ_MEDIA_AUDIO);
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            need.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        need.add(Manifest.permission.ACCESS_FINE_LOCATION);
        need.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        List<String> ask = new ArrayList<>();
        for (String p : need) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) ask.add(p);
        if (!ask.isEmpty()) requestPermissions(ask.toArray(new String[0]), 1);
        else if (!BashListener.enabled(this)) askListener();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        Music.loadMp3(this);
        Gps.I.retry(this);
        if (!BashListener.enabled(this)) askListener();
    }

    private void askListener() {
        dialog().setTitle("Pristup obavijestima")
                .setMessage("Da bi #Bash Auto pokazivao i kontrolisao pjesme iz YMusica i strelice iz Google Maps navigacije, "
                        + "uključi #Bash Auto na sljedećem ekranu.")
                .setPositiveButton("Otvori", (d, w) -> openListener())
                .setNegativeButton("Kasnije", null)
                .show();
    }

    private void openListener() {
        try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception ignored) { }
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }

    void settings() {
        String lis = BashListener.enabled(this) ? "✓ " : "✗ ";
        String gps = Gps.perm(this) ? "✓ " : "✗ ";
        String aud = Music.audioPerm(this) ? "✓ " : "✗ ";
        String[] items = {
                lis + "Pristup obavijestima (YMusic + Maps strelice)",
                aud + gps + "Dozvole: muzika i GPS",
                "Osvježi radio stanice",
                "Ponovo učitaj MP3",
                "Resetuj trip kilometre",
                (State.I.radarOn ? "✓ " : "✗ ") + "Upozorenje na radare",
                "Obriši nedavne ciljeve",
                "Provjeri update  (verzija " + Updater.currentName(this) + ")",
                "Ažuriranja: " + modeName(Updater.mode(this)),
                "Kako ga staviti na Android Auto",
                "Zatvori aplikaciju"
        };
        dialog().setTitle("#Bash Auto ⚙").setItems(items, (d, w) -> {
            switch (w) {
                case 0: openListener(); break;
                case 1:
                    askPerms();
                    try {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) { }
                    break;
                case 2: Radio.load(this, true); State.I.toast("Učitavam radio stanice…"); break;
                case 3: Music.loadMp3(this); break;
                case 4: Gps.I.resetTrip(); State.I.toast("Trip vraćen na 0 km"); break;
                case 5:
                    State.I.radarOn = !State.I.radarOn;
                    App.prefs(this).edit().putBoolean("radar", State.I.radarOn).apply();
                    if (!State.I.radarOn) Radars.reset();
                    State.I.toast(State.I.radarOn ? "Radari uključeni" : "Radari isključeni");
                    break;
                case 6: App.prefs(this).edit().remove("recents").apply(); State.I.toast("Nedavni ciljevi obrisani"); break;
                case 7: Updater.checkAsync(this, true); break;
                case 8: chooseMode(); break;
                case 9: help(); break;
                case 10: Music.pause(); finishAndRemoveTask(); break;
            }
        }).show();
    }

    // ---------------- ažuriranja ----------------
    static String modeName(String m) {
        return "off".equals(m) ? "isključena" : "ask".equals(m) ? "pitaj prije" : "automatski";
    }

    private void chooseMode() {
        final String[] keys = {"auto", "ask", "off"};
        String[] names = {"Automatski (preuzmi i instaliraj sam)", "Pitaj prije instalacije", "Isključeno"};
        int cur = java.util.Arrays.asList(keys).indexOf(Updater.mode(this));
        dialog().setTitle("Ažuriranja").setSingleChoiceItems(names, Math.max(cur, 0), (d, w) -> {
            Updater.setMode(this, keys[w]);
            State.I.toast("Ažuriranja: " + modeName(keys[w]));
            d.dismiss();
        }).show();
    }

    @Override
    public void onUpdate(String state, JSONObject info) {
        switch (state) {
            case "checking": State.I.toast("Provjeravam ima li nova verzija…"); break;
            case "offline": State.I.toast("Nema interneta"); break;
            case "none": State.I.toast("Imaš najnoviju verziju " + Updater.currentName(this)); break;
            case "available": showUpdate(false); break;
            case "downloading": State.I.toast("Preuzimam update…"); break;
            case "progress": State.I.toast("Preuzimam update… " + info.optInt("pct") + "%"); break;
            case "installing": State.I.toast("Instaliram update…"); break;
            case "perm":
                dialog().setTitle("Dozvola za ažuriranje")
                        .setMessage("Da bi se #Bash Auto sam ažurirao, dozvoli mu instaliranje aplikacija. Nakon toga se vrati ovdje.")
                        .setPositiveButton("Otvori", (d, w) -> {
                            try {
                                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + getPackageName())));
                            } catch (Exception ignored) { }
                        })
                        .setNegativeButton("Kasnije", null).show();
                break;
            case "error": State.I.toast("Update: " + info.optString("msg", "greška")); break;
        }
    }

    void showUpdate(boolean manual) {
        JSONObject l = Updater.latest;
        if (l == null) { Updater.checkAsync(this, true); return; }
        if (updDialog != null && updDialog.isShowing()) return;
        boolean aa = Updater.playMarked(this);
        String notes = l.optString("notes", "");
        StringBuilder msg = new StringBuilder();
        msg.append("Tvoja verzija: ").append(Updater.currentName(this)).append("\nNova verzija: ").append(l.optString("ver"));
        if (!notes.isEmpty()) msg.append("\n\n").append(notes);
        if (aa) {
            msg.append("\n\n⚠️ Android Auto: ako instaliraš ovdje, na telefonu sve radi, ali ekran auta ga više neće "
                    + "prikazivati dok ga ponovo ne instaliraš s računara:\n\nadb install -r -i com.android.vending BashAuto.apk\n\n"
                    + "Zato je ovdje automatsko ažuriranje pauzirano.");
        }
        AlertDialog.Builder b = dialog().setTitle("🆕 #Bash Auto " + l.optString("ver")).setMessage(msg.toString())
                .setPositiveButton(aa ? "Instaliraj ipak" : "Instaliraj", (d, w) -> {
                    if (!Updater.canInstall(this)) { onUpdate("perm", new JSONObject()); return; }
                    Updater.installReady(this);
                })
                .setNegativeButton("Kasnije", (d, w) -> { if (!manual) Updater.snooze(this); });
        if (aa) b.setNeutralButton("Preuzmi APK", (d, w) -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(l.optString("page")))); } catch (Exception ignored) { }
        });
        updDialog = b.show();
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    /** Upis cilja + nedavni ciljevi. */
    void dest() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        EditText et = new EditText(this);
        et.setHint("Adresa, mjesto ili firma…");
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS);
        et.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        row.addView(et, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button go = new Button(this);
        go.setText("Traži");
        row.addView(go);
        box.addView(row);

        TextView head = new TextView(this);
        head.setPadding(0, dp(10), 0, dp(4));
        head.setTextColor(0xFF00E676);
        head.setLetterSpacing(0.15f);
        box.addView(head);

        ListView lv = new ListView(this);
        box.addView(lv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(300)));

        final List<Places.Place> shown = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        final ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels);
        lv.setAdapter(ad);
        final boolean[] isRecent = {true};

        Runnable showRecent = () -> {
            shown.clear(); labels.clear();
            shown.addAll(Places.recents(this));
            for (Places.Place p : shown) labels.add("🕘  " + p.name + "\n" + p.addr + (p.km().isEmpty() ? "" : "  ·  " + p.km()));
            head.setText(shown.isEmpty() ? "NEMA NEDAVNIH – UPIŠI CILJ GORE" : "NEDAVNO  (dugo drži za brisanje)");
            isRecent[0] = true;
            ad.notifyDataSetChanged();
        };
        showRecent.run();

        Runnable search = () -> {
            String q = et.getText().toString().trim();
            if (q.isEmpty()) { showRecent.run(); return; }
            head.setText("TRAŽIM…");
            Places.search(this, q, res -> {
                shown.clear(); labels.clear();
                shown.addAll(res);
                for (Places.Place p : res) labels.add("📍  " + p.name + "\n" + p.addr + (p.km().isEmpty() ? "" : "  ·  " + p.km()));
                head.setText(res.isEmpty() ? "NIŠTA NIJE NAĐENO" : "REZULTATI");
                isRecent[0] = false;
                ad.notifyDataSetChanged();
            });
        };
        go.setOnClickListener(x -> search.run());
        et.setOnEditorActionListener((tv, a, e) -> {
            if (a == EditorInfo.IME_ACTION_SEARCH || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                search.run();
                return true;
            }
            return false;
        });

        AlertDialog d = dialog().setTitle("📍 Cilj").setView(box).setNegativeButton("Zatvori", null).create();
        lv.setOnItemClickListener((p, view, i, id) -> {
            if (i < shown.size()) { Places.go(this, shown.get(i)); d.dismiss(); }
        });
        lv.setOnItemLongClickListener((p, view, i, id) -> {
            if (!isRecent[0] || i >= shown.size()) return false;
            Places.removeRecent(this, i);
            showRecent.run();
            return true;
        });
        d.show();
    }

    private void help() {
        dialog().setTitle("Android Auto")
                .setMessage("1) Android Auto → Postavke → 10× tapni na Verzija → ⋮ → Postavke za programere → uključi „Nepoznati izvori“.\n\n"
                        + "2) Android Auto prikazuje samo aplikacije instalirane „s Play Storea“. Zato APK instaliraj s računara ovom komandom:\n\n"
                        + "adb install -r -i com.android.vending BashAuto.apk\n\n"
                        + "3) Spoji telefon s autom – #Bash Auto se pojavi među aplikacijama na ekranu auta.\n\n"
                        + "Na telefonu sve radi i bez ovoga (drži telefon položeno u držaču).")
                .setPositiveButton("OK", null)
                .show();
    }
}
