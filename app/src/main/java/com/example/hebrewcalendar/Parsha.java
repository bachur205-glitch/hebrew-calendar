package com.example.hebrewcalendar;

/**
 * Weekly Torah portion (parashat hashavua), Hebrew names, Diaspora or Eretz Yisroel schedule.
 * Pure Java. Worked out from the structure of the cycle:
 *  - the Shabbatot of Tishrei before Bereshit are Vayelech / Haazinu or a Yom Tov,
 *  - Bereshit is the first Shabbat after Simchat Torah,
 *  - Shabbatot that fall on Yom Tov (or Pesach / Shavuot) have no portion,
 *  - the remaining Shabbatot are filled from Bereshit to Nitzavim, joining portions as needed.
 */
final class Parsha {
    private Parsha() {}

    static final String[] HE = {
        "בראשית", "נח", "לך לך", "וירא", "חיי שרה", "תולדות", "ויצא", "וישלח", "וישב", "מקץ", "ויגש", "ויחי",
        "שמות", "וארא", "בא", "בשלח", "יתרו", "משפטים", "תרומה", "תצוה", "כי תשא", "ויקהל", "פקודי",
        "ויקרא", "צו", "שמיני", "תזריע", "מצורע", "אחרי מות", "קדושים", "אמור", "בהר", "בחוקותי",
        "במדבר", "נשא", "בהעלותך", "שלח", "קרח", "חקת", "בלק", "פינחס", "מטות", "מסעי",
        "דברים", "ואתחנן", "עקב", "ראה", "שופטים", "כי תצא", "כי תבוא", "נצבים", "וילך", "האזינו", "וזאת הברכה"
    };
    static final int NONE = -1, PAIR = 100; // codes: 0..53 single, PAIR + i = portions i and i+1 joined

    private static int cacheYear = -1; private static boolean cacheIl;
    private static int cacheFirst; private static int[] cache;

    /** Code for the Shabbat on rd (NONE for a Yom Tov Shabbat or a day that is not Shabbat). */
    static int code(int rd, boolean il) {
        if (HebCal.dow(rd) != 6) return NONE;
        int y = HebCal.rdToHeb(rd).y;
        if (cache == null || cacheYear != y || cacheIl != il) build(y, il);
        int w = (rd - cacheFirst) / 7;
        return w >= 0 && w < cache.length ? cache[w] : NONE;
    }

    /** "פרשת וישלח" or null. */
    static String name(int rd, boolean il) {
        int c = code(rd, il);
        if (c == NONE) return null;
        if (c >= PAIR) return "פרשת " + HE[c - PAIR] + "־" + HE[c - PAIR + 1];
        return "פרשת " + HE[c];
    }

    private static boolean special(HebCal.HDate h, boolean il) {
        if (h.id.equals("Tishri")) return h.d == 1 || h.d == 10 || (h.d >= 15 && h.d <= (il ? 22 : 23));
        if (h.id.equals("Nisan")) return h.d >= 15 && h.d <= (il ? 21 : 22);
        if (h.id.equals("Sivan")) return h.d == 6 || (h.d == 7 && !il);
        return false;
    }

    private static void build(int y, boolean il) {
        int rh = HebCal.hebToRD(y, "Tishri", 1), rhNext = HebCal.hebToRD(y + 1, "Tishri", 1);
        int first = rh + (6 - HebCal.dow(rh) + 7) % 7;
        int lastDay = rhNext - 1, last = lastDay - (HebCal.dow(lastDay) + 1) % 7;
        int n = (last - first) / 7 + 1;
        int[] out = new int[n];
        int simchat = rh + (il ? 21 : 22);
        boolean monTue = HebCal.dow(rh) == 1 || HebCal.dow(rh) == 2;
        // pass 1: classify and count the free Shabbatot from Bereshit to Nitzavim
        int pesach = HebCal.hebToRD(y, "Nisan", 15);
        int bereshitWeek = -1, slots = 0, beforePesach = 0;
        for (int w = 0; w < n; w++) {
            int s = first + 7 * w;
            HebCal.HDate h = HebCal.rdToHeb(s);
            out[w] = NONE;
            if (s <= simchat) {
                if (special(h, il)) continue;
                if (h.d <= 9) out[w] = monTue ? 51 : 52;
                else out[w] = 52; // Shabbat after Yom Kippur, before Sukkot
                continue;
            }
            if (bereshitWeek < 0) bereshitWeek = w;
            if (!special(h, il)) { slots++; if (s < pesach) beforePesach++; }
        }
        int need = 51 - slots; // portions Bereshit..Nitzavim = 51 items; each join saves one Shabbat
        boolean[] join = new boolean[54];
        int[] flex;
        if (HebCal.isLeap(y)) flex = new int[]{41, 38};
        else {
            // common year: Tzav is read before Pesach, so Vayakhel-Pekudei are joined only if that needs a Shabbat
            if (beforePesach < 25) { join[21] = true; need--; }
            flex = new int[]{26, 28, 41, 31, 38};
        }
        for (int i = 0; i < flex.length && need > 0; i++) { join[flex[i]] = true; need--; }
        boolean lastJoined = HebCal.dow(rhNext) == 4 || HebCal.dow(rhNext) == 6; // Nitzavim-Vayelech
        // pass 2: fill
        int p = 0;
        for (int w = Math.max(bereshitWeek, 0); w < n; w++) {
            HebCal.HDate h = HebCal.rdToHeb(first + 7 * w);
            if (special(h, il)) { out[w] = NONE; continue; }
            if (p > 50) { out[w] = NONE; continue; }
            if (p == 50) { out[w] = lastJoined ? PAIR + 50 : 50; p = 52; }
            else if (join[p]) { out[w] = PAIR + p; p += 2; }
            else { out[w] = p; p++; }
        }
        cache = out; cacheYear = y; cacheIl = il; cacheFirst = first;
    }
}
