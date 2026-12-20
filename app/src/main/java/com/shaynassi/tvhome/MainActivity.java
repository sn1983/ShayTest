package com.shaynassi.tvhome;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.icu.text.DateFormat;
import android.icu.util.ULocale;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * מסך בית לטלוויזיה (Android TV / Google TV Launcher).
 * שעון, תאריך לועזי ועברי, מזג אוויר, תמונות משפחה מתחלפות ושורת אפליקציות.
 */
public class MainActivity extends Activity {

    // ---- הגדרות שאפשר לשנות ----
    private static final double LAT = 32.78, LON = 35.48;          // גבעת אבני
    private static final String PLACE_NAME = "גבעת אבני";
    private static final String FAMILY_NAME = "משפחת נשיא";
    private static final String PHOTO_FOLDER = "Pictures/FamilyTV"; // תיקיית התמונות במכשיר
    private static final long WEATHER_INTERVAL_MS = 30 * 60_000;
    /** אפליקציות שיופיעו ראשונות בשורה, לפי הסדר הזה */
    private static final List<String> FAVORITES = Arrays.asList(
            "com.google.android.youtube.tv",
            "com.netflix.ninja",
            "com.disney.disneyplus",
            "com.google.android.youtube.tvkids",
            "com.spotify.tv.android",
            "com.google.android.apps.youtube.music");

    private static final int REQ_PHOTOS = 7;
    private boolean askedForPhotos = false;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();

    private ImageView photoA, photoB;
    private boolean showingA = true;
    private final List<Uri> photos = new ArrayList<>();
    private int photoIndex = 0;
    private long intervalMs = 15_000;

    private TextView greeting, gregDate, hebDate, weatherIcon, weatherTemp, weatherDesc, weatherRange, photoHint;
    private LinearLayout appRow;
    private TextView appsLabel;
    private int appTileCount = 0;
    private View movingTile = null; // אפליקציה שנמצאת עכשיו במצב הזזה
    private HorizontalScrollView appScroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        photoA = findViewById(R.id.photo_a);
        photoB = findViewById(R.id.photo_b);
        greeting = findViewById(R.id.greeting);
        gregDate = findViewById(R.id.greg_date);
        hebDate = findViewById(R.id.heb_date);
        weatherIcon = findViewById(R.id.weather_icon);
        weatherTemp = findViewById(R.id.weather_temp);
        weatherDesc = findViewById(R.id.weather_desc);
        weatherRange = findViewById(R.id.weather_range);
        photoHint = findViewById(R.id.photo_hint);
        appRow = findViewById(R.id.app_row);
        appsLabel = findViewById(R.id.apps_label);
        appScroll = findViewById(R.id.app_scroll);
        ((TextView) findViewById(R.id.weather_place)).setText(PLACE_NAME);
        photoB.setAlpha(0f);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadApps();
        updateDates();
        ui.removeCallbacksAndMessages(null);
        ui.post(minuteTick);
        ui.post(weatherTick);
        String mode = Prefs.get(this).getString(Prefs.BG_MODE, Prefs.MODE_ROTATE);
        intervalMs = Prefs.get(this).getInt(Prefs.INTERVAL_SEC, 15) * 1000L;
        photoHint.setVisibility(View.GONE);
        if (Prefs.MODE_NONE.equals(mode)) {
            clearPhotos();
        } else if (hasPhotoPermission()) {
            applyBackground();
        } else if (!askedForPhotos) {
            askedForPhotos = true; // לבקש פעם אחת בלבד, כדי שלא ייווצר לולאת חלונות
            requestPermissions(new String[]{photoPermission()}, REQ_PHOTOS);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (movingTile != null) finishMove();
        ui.removeCallbacksAndMessages(null);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // לחיצה על Home כשכבר במסך הבית: חזרה לאפליקציה הראשונה
        appScroll.smoothScrollTo(appRow.getWidth(), 0);
        if (appRow.getChildCount() > 0) appRow.getChildAt(0).requestFocus();
    }

    @Override
    public void onBackPressed() { /* מסך בית: Back לא סוגר אותו */ }

    // ---------------- שעון ותאריכים ----------------

    private final Runnable minuteTick = new Runnable() {
        @Override public void run() {
            updateDates();
            long now = System.currentTimeMillis();
            ui.postDelayed(this, 60_000 - (now % 60_000) + 50);
        }
    };

    private void updateDates() {
        Date now = new Date();
        Locale he = new Locale("he", "IL");
        gregDate.setText(new SimpleDateFormat("EEEE, d בMMMM yyyy", he).format(now));
        DateFormat hf = DateFormat.getDateInstance(DateFormat.LONG, new ULocale("he_IL@calendar=hebrew"));
        hebDate.setText(hf.format(now));
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String g = h < 5 ? "לילה טוב" : h < 12 ? "בוקר טוב" : h < 17 ? "צהריים טובים" : h < 21 ? "ערב טוב" : "לילה טוב";
        greeting.setText(g + ", " + FAMILY_NAME);
    }

    // ---------------- מזג אוויר (Open-Meteo, בלי מפתח) ----------------

    private final Runnable weatherTick = new Runnable() {
        @Override public void run() {
            bg.execute(MainActivity.this::fetchWeather);
            ui.postDelayed(this, WEATHER_INTERVAL_MS);
        }
    };

    private void fetchWeather() {
        String url = "https://api.open-meteo.com/v1/forecast?latitude=" + LAT + "&longitude=" + LON
                + "&current=temperature_2m,weather_code,is_day"
                + "&daily=temperature_2m_max,temperature_2m_min&timezone=Asia%2FJerusalem&forecast_days=1";
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }
            JSONObject j = new JSONObject(sb.toString());
            JSONObject cur = j.getJSONObject("current");
            JSONObject daily = j.getJSONObject("daily");
            final int temp = (int) Math.round(cur.getDouble("temperature_2m"));
            final int code = cur.getInt("weather_code");
            final boolean day = cur.optInt("is_day", 1) == 1;
            final int max = (int) Math.round(daily.getJSONArray("temperature_2m_max").getDouble(0));
            final int min = (int) Math.round(daily.getJSONArray("temperature_2m_min").getDouble(0));
            ui.post(() -> {
                weatherIcon.setText(weatherEmoji(code, day));
                weatherTemp.setText(temp + "°");
                weatherDesc.setText(weatherText(code));
                weatherRange.setText("↑ " + max + "°   ↓ " + min + "°");
            });
        } catch (Exception e) {
            ui.post(() -> weatherDesc.setText("אין חיבור למזג האוויר"));
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String weatherText(int c) {
        if (c == 0) return "בהיר";
        if (c <= 2) return "מעונן חלקית";
        if (c == 3) return "מעונן";
        if (c == 45 || c == 48) return "ערפל";
        if (c >= 51 && c <= 57) return "טפטוף";
        if (c >= 61 && c <= 67) return "גשם";
        if (c >= 71 && c <= 77) return "שלג";
        if (c >= 80 && c <= 82) return "ממטרים";
        if (c >= 95) return "סופת רעמים";
        return "";
    }

    private static String weatherEmoji(int c, boolean day) {
        if (c == 0) return day ? "☀️" : "🌙";
        if (c <= 2) return day ? "⛅" : "☁️";
        if (c == 3) return "☁️";
        if (c == 45 || c == 48) return "🌫️";
        if (c >= 51 && c <= 67) return "🌧️";
        if (c >= 71 && c <= 77) return "❄️";
        if (c >= 80 && c <= 82) return "🌦️";
        if (c >= 95) return "⛈️";
        return "🌡️";
    }

    // ---------------- תמונות משפחה ----------------

    private String photoPermission() {
        return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasPhotoPermission() {
        return checkSelfPermission(photoPermission()) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == REQ_PHOTOS && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            applyBackground();
        } else {
            photoHint.setText("כדי להציג תמונות משפחה, צריך לאשר גישה לתמונות");
            photoHint.setVisibility(View.VISIBLE);
        }
    }

    private void clearPhotos() {
        photos.clear();
        photoA.animate().cancel();
        photoB.animate().cancel();
        photoA.setImageDrawable(null);
        photoB.setImageDrawable(null);
    }

    /** מציג את הרקע לפי ההגדרה: תמונות מתחלפות או תמונה קבועה */
    private void applyBackground() {
        String mode = Prefs.get(this).getString(Prefs.BG_MODE, Prefs.MODE_ROTATE);
        if (Prefs.MODE_FIXED.equals(mode)) {
            photos.clear();
            String s = Prefs.get(this).getString(Prefs.FIXED_URI, null);
            if (s == null) {
                photoHint.setText("עוד לא נבחרה תמונה. אפשר לבחור אחת ב\"הגדרות המסך\"");
                photoHint.setVisibility(View.VISIBLE);
                return;
            }
            final Uri uri = Uri.parse(s);
            bg.execute(() -> {
                final Bitmap bmp = decodeScaled(uri, 1920, 1080);
                ui.post(() -> {
                    if (bmp != null) {
                        crossfadeTo(bmp, false);
                    } else {
                        photoHint.setText("התמונה שנבחרה לא נמצאה. אפשר לבחור אחרת ב\"הגדרות המסך\"");
                        photoHint.setVisibility(View.VISIBLE);
                    }
                });
            });
        } else {
            loadPhotos();
        }
    }

    private void loadPhotos() {
        bg.execute(() -> {
            List<Uri> found = new ArrayList<>();
            Uri base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            String sel;
            String[] args;
            if (Build.VERSION.SDK_INT >= 29) {
                sel = MediaStore.Images.Media.RELATIVE_PATH + " LIKE ?";
                args = new String[]{PHOTO_FOLDER + "%"};
            } else {
                sel = MediaStore.Images.Media.DATA + " LIKE ?";
                args = new String[]{"%/" + PHOTO_FOLDER + "/%"};
            }
            try (Cursor cur = getContentResolver().query(base,
                    new String[]{MediaStore.Images.Media._ID}, sel, args, null)) {
                if (cur != null) {
                    while (cur.moveToNext()) found.add(ContentUris.withAppendedId(base, cur.getLong(0)));
                }
            } catch (Exception ignored) { }
            Collections.shuffle(found);
            ui.post(() -> {
                photos.clear();
                photos.addAll(found);
                photoIndex = 0;
                if (photos.isEmpty()) {
                    photoHint.setText("אפשר להוסיף תמונות משפחה לתיקייה " + PHOTO_FOLDER);
                    photoHint.setVisibility(View.VISIBLE);
                } else {
                    photoHint.setVisibility(View.GONE);
                    ui.post(photoTick);
                }
            });
        });
    }

    private final Runnable photoTick = new Runnable() {
        @Override public void run() {
            if (photos.isEmpty()) return;
            final Uri uri = photos.get(photoIndex % photos.size());
            photoIndex++;
            bg.execute(() -> {
                final Bitmap bmp = decodeScaled(uri, 1920, 1080);
                if (bmp != null) ui.post(() -> crossfadeTo(bmp, true));
            });
            if (photos.size() > 1) ui.postDelayed(this, intervalMs);
        }
    };

    private void crossfadeTo(Bitmap bmp, boolean zoom) {
        final ImageView in = showingA ? photoB : photoA;
        final ImageView out = showingA ? photoA : photoB;
        in.setImageBitmap(bmp);
        in.setScaleX(1f); in.setScaleY(1f);
        in.animate().alpha(1f).setDuration(1500).start();
        out.animate().alpha(0f).setDuration(1500).start();
        // תנועת זום איטית (Ken Burns) רק במצב תמונות מתחלפות
        if (zoom) in.animate().scaleX(1.08f).scaleY(1.08f).setDuration(intervalMs + 1500).start();
        showingA = !showingA;
    }

    private Bitmap decodeScaled(Uri uri, int reqW, int reqH) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            int sample = 1;
            while (o.outWidth / (sample * 2) >= reqW && o.outHeight / (sample * 2) >= reqH) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            try (InputStream in = getContentResolver().openInputStream(uri)) { return BitmapFactory.decodeStream(in, null, o2); }
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------- שורת האפליקציות ----------------

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(tv, 0);
        List<ResolveInfo> apps = new ArrayList<>();
        for (ResolveInfo ri : list) {
            if (!ri.activityInfo.packageName.equals(getPackageName())) apps.add(ri);
        }
        // סדר שהמשתמש קבע (לחיצה ארוכה והזזה), ואחריו מועדפות ואז לפי שם
        final List<String> saved = new ArrayList<>(Arrays.asList(
                Prefs.get(this).getString(Prefs.APP_ORDER, "").split("\n")));
        Collections.sort(apps, (a, b) -> {
            int sa = saved.indexOf(a.activityInfo.packageName + "/" + a.activityInfo.name);
            int sb = saved.indexOf(b.activityInfo.packageName + "/" + b.activityInfo.name);
            if (sa < 0) sa = 100000;
            if (sb < 0) sb = 100000;
            if (sa != sb) return sa - sb;
            int fa = FAVORITES.indexOf(a.activityInfo.packageName);
            int fb = FAVORITES.indexOf(b.activityInfo.packageName);
            if (fa < 0) fa = 1000;
            if (fb < 0) fb = 1000;
            if (fa != fb) return fa - fb;
            return a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString());
        });

        movingTile = null;
        appsLabel.setText("האפליקציות שלי");
        appRow.removeAllViews();
        for (ResolveInfo ri : apps) {
            final String pkg = ri.activityInfo.packageName;
            final String cls = ri.activityInfo.name;
            Drawable banner = ri.activityInfo.loadBanner(pm);
            if (banner == null) banner = ri.activityInfo.applicationInfo.loadBanner(pm);
            Drawable icon = ri.loadIcon(pm);
            String label = ri.loadLabel(pm).toString();
            View tile = makeTile(banner, icon, label);
            tile.setTag(pkg + "/" + cls);
            tile.setOnLongClickListener(v -> { startMove(v); return true; });
            tile.setOnClickListener(v -> {
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                        .setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                safeStart(i);
            });
            appRow.addView(tile);
        }
        appTileCount = appRow.getChildCount();
        View homeSettings = makeTile(null, getDrawable(android.R.drawable.ic_menu_gallery), "הגדרות המסך");
        homeSettings.setOnClickListener(v -> safeStart(new Intent(this, SettingsActivity.class)));
        appRow.addView(homeSettings);
        View settings = makeTile(null, getDrawable(android.R.drawable.ic_menu_preferences), "הגדרות מערכת");
        settings.setOnClickListener(v -> safeStart(new Intent(Settings.ACTION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        appRow.addView(settings);

        if (appRow.getChildCount() > 0) appRow.getChildAt(0).requestFocus();
    }

    private void safeStart(Intent i) {
        try { startActivity(i); } catch (ActivityNotFoundException | SecurityException ignored) { }
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private View makeTile(Drawable banner, Drawable icon, String label) {
        final FrameLayout tile = new FrameLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(176), dp(99));
        lp.setMarginStart(dp(10));
        lp.setMarginEnd(dp(10));
        tile.setLayoutParams(lp);
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setClipToOutline(true);

        final GradientDrawable bgShape = new GradientDrawable();
        bgShape.setCornerRadius(dp(12));
        bgShape.setColor(Color.parseColor("#33FFFFFF"));
        tile.setBackground(bgShape);
        tile.setContentDescription(label);

        if (banner != null) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(banner);
            tile.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            col.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(44)));
            TextView tv = new TextView(this);
            tv.setText(label);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(14);
            tv.setSingleLine(true);
            tv.setPadding(dp(6), dp(6), dp(6), 0);
            col.addView(tv);
            tile.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        tile.setOnFocusChangeListener((v, has) -> {
            float s = has ? 1.14f : 1f;
            v.animate().scaleX(s).scaleY(s).translationZ(has ? dp(8) : 0).setDuration(160).start();
            bgShape.setStroke(has ? dp(3) : 0, v == movingTile ? Color.parseColor("#FFB74D") : Color.WHITE);
            if (has) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                int w = appScroll.getWidth();
                if (loc[0] < dp(60) || loc[0] + v.getWidth() > w - dp(60)) {
                    appScroll.smoothScrollBy(loc[0] < dp(60) ? loc[0] - dp(80) : loc[0] + v.getWidth() - w + dp(80), 0);
                }
            }
        });
        return tile;
    }

    // ---------------- הזזת אפליקציות (לחיצה ארוכה על OK) ----------------

    private void startMove(View tile) {
        movingTile = tile;
        tile.getOnFocusChangeListener().onFocusChange(tile, true); // מסגרת כתומה
        appsLabel.setText("מצב הזזה: חצים ימינה ושמאלה כדי להזיז, OK לסיום");
    }

    private void moveBy(int delta) {
        int from = appRow.indexOfChild(movingTile);
        int to = from + delta;
        if (to < 0 || to >= appTileCount) return;
        View t = movingTile;
        appRow.removeViewAt(from);
        appRow.addView(t, to);
        t.requestFocus();
        t.getOnFocusChangeListener().onFocusChange(t, true);
    }

    private void finishMove() {
        View t = movingTile;
        movingTile = null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < appTileCount; i++) {
            Object tag = appRow.getChildAt(i).getTag();
            if (tag != null) sb.append(tag).append('\n');
        }
        Prefs.get(this).edit().putString(Prefs.APP_ORDER, sb.toString()).apply();
        appsLabel.setText("האפליקציות שלי");
        if (t != null) t.getOnFocusChangeListener().onFocusChange(t, t.hasFocus());
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (movingTile == null) return super.dispatchKeyEvent(e);
        int k = e.getKeyCode();
        // בשורה מימין לשמאל: חץ שמאלה = מקום הבא ברשימה
        boolean rtl = appRow.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                boolean left = k == KeyEvent.KEYCODE_DPAD_LEFT;
                moveBy((left == rtl) ? 1 : -1);
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER
                || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            // מתעלמים מהחזרות של הלחיצה הארוכה שהתחילה את ההזזה
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) finishMove();
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) return true;
        return super.dispatchKeyEvent(e);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // אם שום דבר לא בפוקוס (למשל אחרי חזרה), כל לחיצת חץ מחזירה לשורת האפליקציות
        if (getCurrentFocus() == null && appRow.getChildCount() > 0
                && (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_UP)) {
            appRow.getChildAt(0).requestFocus();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        bg.shutdownNow();
    }
}
