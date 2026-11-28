package home.simple.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int COLUMNS = 5;

    private static class App {
        String pkg, name;
        Intent intent;
        Drawable art;
        boolean banner;
    }

    private SharedPreferences prefs;
    private GridLayout grid;
    private ScrollView scroll;
    private String focused;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("home", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#1C2333"), Color.parseColor("#07080B")}));

        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm a");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(22);
        clock.setTextColor(Color.WHITE);
        clock.setGravity(Gravity.END);
        clock.setPadding(0, dp(24), dp(48), dp(8));
        root.addView(clock, new LinearLayout.LayoutParams(-1, -2));

        grid = new GridLayout(this);
        grid.setColumnCount(COLUMNS);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        grid.setPadding(dp(40), dp(16), dp(40), dp(40));

        scroll = new ScrollView(this);
        scroll.setClipChildren(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(grid, new ViewGroup.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    // Home screen: Back does nothing.
    @Override
    public void onBackPressed() { }

    // Pressing Home while already here returns to the top.
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        focused = null;
        scroll.scrollTo(0, 0);
        if (grid.getChildCount() > 0) grid.getChildAt(0).requestFocus();
    }

    private Set<String> hidden() {
        return new HashSet<>(prefs.getStringSet("hidden", new HashSet<String>()));
    }

    private List<String> order() {
        List<String> list = new ArrayList<>();
        for (String s : prefs.getString("order", "").split(",")) {
            if (!s.isEmpty()) list.add(s);
        }
        return list;
    }

    private List<App> loadApps() {
        PackageManager pm = getPackageManager();
        List<App> apps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        seen.add(getPackageName());
        // TV apps first, then sideloaded phone-style apps.
        String[] categories = {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER};
        for (String category : categories) {
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
                String pkg = info.activityInfo.packageName;
                if (!seen.add(pkg)) continue;
                App app = new App();
                app.pkg = pkg;
                app.name = info.loadLabel(pm).toString();
                app.intent = new Intent(Intent.ACTION_MAIN)
                        .addCategory(category)
                        .setClassName(pkg, info.activityInfo.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                app.art = info.activityInfo.loadBanner(pm);
                app.banner = app.art != null;
                if (!app.banner) app.art = info.loadIcon(pm);
                apps.add(app);
            }
        }
        final List<String> order = order();
        apps.sort((a, b) -> {
            int x = order.indexOf(a.pkg), y = order.indexOf(b.pkg);
            if (x < 0) x = Integer.MAX_VALUE;
            if (y < 0) y = Integer.MAX_VALUE;
            return x != y ? Integer.compare(x, y) : a.name.compareToIgnoreCase(b.name);
        });
        return apps;
    }

    private void refresh() {
        grid.removeAllViews();
        Set<String> hidden = hidden();
        View target = null;
        for (final App app : loadApps()) {
            if (hidden.contains(app.pkg)) continue;
            View tile = tile(app.name, app.art, app.banner);
            tile.setOnClickListener(v -> open(app.intent));
            tile.setOnLongClickListener(v -> { appMenu(app); return true; });
            grid.addView(tile);
            if (app.pkg.equals(focused)) target = tile;
            tile.setTag(app.pkg);
        }
        View settings = tile("Settings", getDrawable(android.R.drawable.ic_menu_preferences), false);
        settings.setOnClickListener(v -> open(new Intent(Settings.ACTION_SETTINGS)));
        settings.setOnLongClickListener(v -> { unhideMenu(); return true; });
        grid.addView(settings);
        (target != null ? target : grid.getChildAt(0)).requestFocus();
    }

    private View tile(String name, Drawable art, boolean banner) {
        int screen = getResources().getDisplayMetrics().widthPixels;
        int cell = (screen - dp(80)) / COLUMNS;
        int width = cell - dp(20);
        int height = width * 9 / 16;

        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setFocusable(true);
        tile.setClickable(true);

        final FrameLayout card = new FrameLayout(this);
        card.setBackgroundColor(Color.parseColor("#2A2F3A"));
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(10));
            }
        });
        card.setClipToOutline(true);
        ImageView image = new ImageView(this);
        image.setImageDrawable(art);
        image.setScaleType(banner ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
        if (!banner) image.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.addView(image, new FrameLayout.LayoutParams(-1, -1));
        tile.addView(card, new LinearLayout.LayoutParams(width, height));

        final TextView label = new TextView(this);
        label.setText(name);
        label.setTextColor(Color.WHITE);
        label.setTextSize(13);
        label.setSingleLine(true);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, dp(12), 0, 0);
        label.setAlpha(0f);
        tile.addView(label, new LinearLayout.LayoutParams(width, -2));

        tile.setOnFocusChangeListener((v, has) -> {
            float scale = has ? 1.1f : 1f;
            v.animate().scaleX(scale).scaleY(scale).setDuration(120).start();
            card.setElevation(has ? dp(12) : 0);
            label.setAlpha(has ? 1f : 0f);
            if (has) focused = (String) v.getTag();
        });

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.setMargins(dp(10), dp(12), dp(10), dp(4));
        tile.setLayoutParams(lp);
        return tile;
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            refresh();
        }
    }

    private void appMenu(final App app) {
        String[] items = {"Move to front", "Hide", "App info / uninstall"};
        new AlertDialog.Builder(this).setTitle(app.name).setItems(items, (d, which) -> {
            if (which == 0) {
                List<String> order = order();
                order.remove(app.pkg);
                order.add(0, app.pkg);
                prefs.edit().putString("order", String.join(",", order)).apply();
                refresh();
            } else if (which == 1) {
                Set<String> hidden = hidden();
                hidden.add(app.pkg);
                prefs.edit().putStringSet("hidden", hidden).apply();
                refresh();
            } else {
                open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + app.pkg)));
            }
        }).show();
    }

    private void unhideMenu() {
        new AlertDialog.Builder(this).setTitle("Hidden apps")
                .setMessage("Show all hidden apps again?")
                .setPositiveButton("Show all", (d, w) -> {
                    prefs.edit().remove("hidden").apply();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
