package com.shaynassi.tvhome;

import android.app.Activity;
import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** בחירת תמונה קבועה לרקע, מתוך התמונות שבטלוויזיה (תיקיית FamilyTV קודם). */
public class PhotoPickerActivity extends Activity {

    private final List<Uri> items = new ArrayList<>();
    private final ExecutorService bg = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LruCache<Uri, Bitmap> cache = new LruCache<>(80);
    private BaseAdapter adapter;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundResource(R.drawable.fallback_bg);
        root.setPadding(dp(60), dp(36), dp(60), dp(20));

        TextView title = new TextView(this);
        title.setText("בחירת תמונה לרקע");
        title.setTextColor(Color.WHITE);
        title.setTextSize(30);
        title.setPadding(0, 0, 0, dp(16));
        root.addView(title);

        GridView grid = new GridView(this);
        grid.setNumColumns(5);
        grid.setHorizontalSpacing(dp(16));
        grid.setVerticalSpacing(dp(16));
        grid.setDrawSelectorOnTop(true);
        grid.setClipToPadding(false);
        grid.setPadding(dp(8), dp(8), dp(8), dp(8));
        adapter = new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int i) { return items.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int pos, View convert, ViewGroup parent) {
                ImageView iv = (ImageView) convert;
                if (iv == null) {
                    iv = new ImageView(PhotoPickerActivity.this);
                    iv.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110)));
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    GradientDrawable d = new GradientDrawable();
                    d.setColor(0x33FFFFFF);
                    d.setCornerRadius(dp(8));
                    iv.setBackground(d);
                    iv.setClipToOutline(true);
                }
                final Uri uri = items.get(pos);
                iv.setTag(uri);
                Bitmap cached = cache.get(uri);
                iv.setImageBitmap(cached);
                if (cached == null) {
                    final ImageView target = iv;
                    bg.execute(() -> {
                        Bitmap bm = thumb(uri);
                        if (bm == null) return;
                        cache.put(uri, bm);
                        ui.post(() -> { if (uri.equals(target.getTag())) target.setImageBitmap(bm); });
                    });
                }
                return iv;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> {
            Prefs.get(this).edit()
                    .putString(Prefs.FIXED_URI, items.get(pos).toString())
                    .putString(Prefs.BG_MODE, Prefs.MODE_FIXED)
                    .apply();
            Toast.makeText(this, "התמונה נקבעה כרקע", Toast.LENGTH_SHORT).show();
            finish();
        });
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        loadList(title);
    }

    private void loadList(TextView title) {
        bg.execute(() -> {
            List<Uri> family = new ArrayList<>(), other = new ArrayList<>();
            Uri base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            String[] cols = {MediaStore.Images.Media._ID, MediaStore.Images.Media.DATA};
            try (Cursor c = getContentResolver().query(base, cols, null, null,
                    MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                if (c != null) {
                    while (c.moveToNext() && family.size() + other.size() < 400) {
                        Uri u = ContentUris.withAppendedId(base, c.getLong(0));
                        String path = c.getString(1);
                        if (path != null && path.contains("/FamilyTV/")) family.add(u); else other.add(u);
                    }
                }
            } catch (Exception ignored) { }
            family.addAll(other);
            ui.post(() -> {
                items.clear();
                items.addAll(family);
                adapter.notifyDataSetChanged();
                if (items.isEmpty()) title.setText("לא נמצאו תמונות בטלוויזיה. אפשר להעתיק תמונות לתיקייה Pictures/FamilyTV");
            });
        });
    }

    private Bitmap thumb(Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            int s = 1;
            while (o.outWidth / (s * 2) >= 320 && o.outHeight / (s * 2) >= 180) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            try (InputStream in = getContentResolver().openInputStream(uri)) { return BitmapFactory.decodeStream(in, null, o2); }
        } catch (Exception e) {
            return null;
        }
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        bg.shutdownNow();
    }
}
