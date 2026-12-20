# המסך של שי — Launcher ל-Android TV

מסך בית לטלוויזיה: שעון, תאריך לועזי ועברי, מזג אוויר בגבעת אבני (Open-Meteo, בלי מפתח),
תמונות משפחה מתחלפות ושורת אפליקציות שנשלטת בשלט.

## בנייה
- Android Studio: File → Open על התיקייה, ואז Build → Build APK(s).
- או GitHub: מעלים את התיקייה לריפו, וה-Action `Build APK` בונה APK ומצרף אותו כ-artifact.

## התקנה על הטלוויזיה
1. מתקינים את ה-APK (למשל עם Send Files to TV או `adb install TvHome.apk`).
2. ב-Google TV כפתור Home קבוע למסך של גוגל. כדי שיפתח את "המסך של שי", מכבים פעם אחת את מסך הבית של גוגל:
   `adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx`
   להחזרה: `adb shell pm enable com.google.android.apps.tv.launcherx`
3. תמונות משפחה: מעתיקים תמונות לתיקייה `Pictures/FamilyTV` בטלוויזיה ומאשרים גישה לתמונות.

## חזרה למסך הבית המקורי
מסירים את האפליקציה, או בוחרים שוב את Google TV Home בהגדרות. שום דבר במסך המקורי לא משתנה.

## התאמות (בראש MainActivity.java)
מיקום למזג האוויר, שם המשפחה בברכה, תיקיית התמונות, משך הצגת כל תמונה וסדר האפליקציות המועדפות.
