package com.shaynassi.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** מסך "הגדרות המסך": סוג הרקע, תמונה קבועה וזמן החלפה. */
public class SettingsActivity extends Activity {

    private TextView homeRow, modeRow, pickRow, intervalRow, orderRow;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = Prefs.get(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundResource(R.drawable.fallback_bg);
        root.setPadding(dp(80), dp(50), dp(80), dp(40));

        TextView title = new TextView(this);
        title.setText("הגדרות המסך");
        title.setTextColor(Color.WHITE);
        title.setTextSize(36);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("לחיצה על שורה משנה את הבחירה. Back חוזר למסך הבית.");
        sub.setTextColor(0xAAFFFFFF);
        sub.setTextSize(17);
        sub.setPadding(0, dp(6), 0, dp(28));
        root.addView(sub);

        homeRow = row(root);
        homeRow.setOnClickListener(v -> {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS));
            } catch (Exception e) {
                android.widget.Toast.makeText(this,
                        "כדי ש-Home יפתח את המסך של שי, צריך לכבות את מסך הבית של Google TV בפקודת ADB",
                        android.widget.Toast.LENGTH_LONG).show();
            }
        });

        modeRow = row(root);
        modeRow.setOnClickListener(v -> {
            String m = prefs.getString(Prefs.BG_MODE, Prefs.MODE_ROTATE);
            String next = Prefs.MODE_ROTATE.equals(m) ? Prefs.MODE_FIXED
                    : Prefs.MODE_FIXED.equals(m) ? Prefs.MODE_NONE : Prefs.MODE_ROTATE;
            prefs.edit().putString(Prefs.BG_MODE, next).apply();
            refresh();
        });

        pickRow = row(root);
        pickRow.setOnClickListener(v -> startActivity(new Intent(this, PhotoPickerActivity.class)));

        intervalRow = row(root);
        intervalRow.setOnClickListener(v -> {
            int cur = prefs.getInt(Prefs.INTERVAL_SEC, 15);
            int next = Prefs.INTERVALS[0];
            for (int i = 0; i < Prefs.INTERVALS.length; i++) {
                if (Prefs.INTERVALS[i] == cur) { next = Prefs.INTERVALS[(i + 1) % Prefs.INTERVALS.length]; break; }
            }
            prefs.edit().putInt(Prefs.INTERVAL_SEC, next).apply();
            refresh();
        });

        orderRow = row(root);
        orderRow.setOnClickListener(v -> {
            prefs.edit().remove(Prefs.APP_ORDER).apply();
            android.widget.Toast.makeText(this, "סדר האפליקציות חזר לברירת המחדל", android.widget.Toast.LENGTH_SHORT).show();
        });

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundResource(R.drawable.fallback_bg);
        scroll.addView(root);
        setContentView(scroll);
        homeRow.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        homeRow.setText("כפתור Home בשלט:   " + (isDefaultHome()
                ? "פותח את המסך של שי ✓"
                : "עדיין פותח את Google TV (צריך לכבות אותו פעם אחת בפקודת ADB)"));
        orderRow.setText("סדר האפליקציות:   לחיצה ארוכה על OK מעל אפליקציה כדי להזיז אותה. לחיצה כאן מחזירה לסדר המקורי");
        String m = prefs.getString(Prefs.BG_MODE, Prefs.MODE_ROTATE);
        modeRow.setText("רקע מסך הבית:   " + Prefs.modeLabel(m));
        boolean hasFixed = prefs.getString(Prefs.FIXED_URI, null) != null;
        pickRow.setText("בחירת תמונה קבועה:   " + (hasFixed ? "נבחרה תמונה (לחיצה להחלפה)" : "עוד לא נבחרה"));
        pickRow.setAlpha(Prefs.MODE_FIXED.equals(m) ? 1f : 0.55f);
        intervalRow.setText("החלפת תמונה כל:   " + Prefs.intervalLabel(prefs.getInt(Prefs.INTERVAL_SEC, 15)));
        intervalRow.setAlpha(Prefs.MODE_ROTATE.equals(m) ? 1f : 0.55f);
    }

    /** האם "המסך של שי" הוא מה שנפתח כשלוחצים Home */
    private boolean isDefaultHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(home, 0);
        return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
    }

    private TextView row(LinearLayout parent) {
        final TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(24);
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setPadding(dp(24), dp(16), dp(24), dp(16));
        t.setFocusable(true);
        t.setClickable(true);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(0x26FFFFFF);
        t.setBackground(bg);
        t.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? 0x55FFFFFF : 0x26FFFFFF);
            bg.setStroke(has ? dp(3) : 0, Color.WHITE);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        parent.addView(t, lp);
        return t;
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
