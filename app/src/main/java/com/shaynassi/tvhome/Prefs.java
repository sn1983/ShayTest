package com.shaynassi.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

/** הגדרות מסך הבית */
final class Prefs {
    static final String BG_MODE = "bg_mode";
    static final String FIXED_URI = "bg_fixed_uri";
    static final String INTERVAL_SEC = "photo_interval_sec";
    static final String APP_ORDER = "app_order"; // רשימת pkg/cls לפי הסדר, מופרדת בשורות

    static final String MODE_ROTATE = "rotate"; // תמונות משפחה מתחלפות
    static final String MODE_FIXED = "fixed";   // תמונה קבועה
    static final String MODE_NONE = "none";     // רקע צבעוני בלבד

    static final int[] INTERVALS = {10, 15, 30, 60, 300};

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences("tvhome", Context.MODE_PRIVATE);
    }

    static String modeLabel(String m) {
        if (MODE_FIXED.equals(m)) return "תמונה קבועה";
        if (MODE_NONE.equals(m)) return "רקע צבעוני, בלי תמונות";
        return "תמונות משפחה מתחלפות";
    }

    static String intervalLabel(int sec) {
        return sec < 60 ? sec + " שניות" : (sec / 60 == 1 ? "דקה" : (sec / 60) + " דקות");
    }

    private Prefs() { }
}
