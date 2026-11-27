package com.basa.bashauto.car;

import android.content.Intent;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.Row;
import androidx.car.app.model.SearchTemplate;
import androidx.car.app.model.Template;

import com.basa.bashauto.Places;
import com.basa.bashauto.State;

import java.util.ArrayList;
import java.util.List;

/** Cilj u autu: nedavni ciljevi + pretraga (tastatura radi samo kad auto stoji – pravilo Android Autoa). */
public class DestScreen extends Screen {
    private List<Places.Place> shown = new ArrayList<>();
    private boolean results, loading;
    private String query = "";

    public DestScreen(@NonNull CarContext c) {
        super(c);
        shown = Places.recents(c);
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        SearchTemplate.Builder b = new SearchTemplate.Builder(new SearchTemplate.SearchCallback() {
            @Override
            public void onSearchTextChanged(@NonNull String text) {
                if (text.trim().isEmpty() && results) {
                    results = false;
                    query = "";
                    shown = Places.recents(getCarContext());
                    invalidate();
                }
            }

            @Override
            public void onSearchSubmitted(@NonNull String text) {
                query = text;
                if (text.trim().isEmpty()) return;
                loading = true;
                invalidate();
                Places.search(getCarContext(), text, res -> {
                    loading = false;
                    results = true;
                    shown = res;
                    invalidate();
                });
            }
        })
                .setHeaderAction(Action.BACK)
                .setSearchHint("Gdje ideš?")
                .setShowKeyboardByDefault(false);
        if (!query.isEmpty()) b.setInitialSearchText(query);

        if (loading) {
            b.setLoading(true);
        } else {
            ItemList.Builder list = new ItemList.Builder()
                    .setNoItemsMessage(results ? "Ništa nije nađeno" : "Nema nedavnih ciljeva – upiši cilj kad auto stoji");
            int n = Math.min(shown.size(), 8);
            for (int i = 0; i < n; i++) {
                final Places.Place p = shown.get(i);
                String km = p.km();
                Row.Builder r = new Row.Builder()
                        .setTitle((results ? "" : "🕘 ") + (p.name.isEmpty() ? p.addr : p.name))
                        .setOnClickListener(() -> go(p));
                String sub = p.addr + (km.isEmpty() ? "" : "  ·  " + km);
                if (!sub.trim().isEmpty()) r.addText(sub);
                list.addItem(r.build());
            }
            b.setItemList(list.build());
        }
        return b.build();
    }

    private void go(Places.Place p) {
        Places.addRecent(getCarContext(), p);
        State.I.navDest = p.name;
        try {
            getCarContext().startCarApp(new Intent(CarContext.ACTION_NAVIGATE,
                    Uri.parse("geo:" + p.lat + "," + p.lng + "?q=" + p.lat + "," + p.lng)));
        } catch (Exception e) {
            State.I.toast("Navigacija se nije pokrenula");
        }
        getScreenManager().pop();
    }
}
