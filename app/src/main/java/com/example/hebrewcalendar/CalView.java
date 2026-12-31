package com.example.hebrewcalendar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** One custom view that draws every screen and handles D-pad, soft keys, keyboard and touch. */
public class CalView extends View {
    // theme colours: BLUE* is the main colour and GREEN* the accent, whatever the theme actually is
    private static int BLUE, BLUE_D, BLUE_L, GREEN, GREEN_D, GREEN_L, INK, MUTE, GRID, SHAB, SHAB_D, PAGE, GLOW;
    private static final int WHITE = 0xFFFFFFFF, ORANGE = 0xFFF28C28, FADED = 0xFFBCB5B8, SCRIM = 0x66201018;

    /** main, main dark, main light, accent, accent dark, accent light, text, muted, lines, Shabbos, Shabbos strong, page */
    static final int[][] THEMES = {
        {0xFF7B2D43, 0xFF5E1F31, 0xFFF6E9EA, 0xFFB7791F, 0xFF8A5A12, 0xFFFBF1DC, 0xFF33202A, 0xFF8C7378, 0xFFEBDDD9, 0xFFFDF3E0, 0xFFF6E2B8, 0xFFFBF7F2},
        {0xFF0F6B68, 0xFF0A4E4C, 0xFFE2F2F0, 0xFFD4603F, 0xFFA8431F, 0xFFFCEBE4, 0xFF17302F, 0xFF6B8584, 0xFFDCEAE8, 0xFFFDF0EA, 0xFFF8D5C8, 0xFFF7FBFA},
        {0xFF4B3A8C, 0xFF35286A, 0xFFEDEAF8, 0xFF0E8C7A, 0xFF0A6A5C, 0xFFE1F4F0, 0xFF211C3A, 0xFF77739A, 0xFFE4E1F2, 0xFFEAF7F4, 0xFFC8EBE3, 0xFFF9F8FD},
    };
    static void applyTheme(int t) {
        int[] c = THEMES[t >= 0 && t < THEMES.length ? t : 0];
        BLUE = c[0]; BLUE_D = c[1]; BLUE_L = c[2]; GREEN = c[3]; GREEN_D = c[4]; GREEN_L = c[5];
        INK = c[6]; MUTE = c[7]; GRID = c[8]; SHAB = c[9]; SHAB_D = c[10]; PAGE = c[11];
        GLOW = (c[0] & 0x00FFFFFF) | 0x40000000;
    }

    /** Height of the soft-key bar, in layout units. */
    private static final float BAR = 6.2f;

    private static final class Hit {
        final RectF r; final int a, arg, arg2;
        Hit(RectF r, int a, int arg, int arg2) { this.r = r; this.a = a; this.arg = arg; this.arg2 = arg2; }
    }

    private final Model m;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private final List<Hit> hits = new ArrayList<Hit>();
    private Canvas cv;
    private float u;  // layout unit: 1% of the shorter screen side (may be shrunk per screen)
    private float u0; // the unshrunk unit, used for the soft-key bar

    /** The app's font; MainActivity swaps in the bundled files. */
    Typeface regular = Typeface.DEFAULT, heavy = Typeface.DEFAULT_BOLD;

    public CalView(Context ctx, Model model) {
        super(ctx);
        m = model;
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    // ------------------------------------------------------------------ drawing helpers
    private void fill(float l, float t, float rt, float b, float rad, int color) {
        r.set(l, t, rt, b);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        if (rad > 0) cv.drawRoundRect(r, rad, rad, p); else cv.drawRect(r, p);
    }
    private void stroke(float l, float t, float rt, float b, float rad, int color, float width) {
        r.set(l, t, rt, b);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        if (rad > 0) cv.drawRoundRect(r, rad, rad, p); else cv.drawRect(r, p);
        p.setStyle(Paint.Style.FILL);
    }
    private void circle(float x, float y, float rad, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        cv.drawCircle(x, y, rad, p);
    }
    /** A flat rounded cell or row with a thin outline. */
    private void card(float l, float t, float rt, float b, float rad, int color) {
        fill(l, t, rt, b, rad, color);
        stroke(l, t, rt, b, rad, GRID, 0.3f * u);
    }
    /** Centred bold text. */
    private void title(String s, float x, float cy, float size, int color, float maxW) {
        center(s, x, cy, size, color, true, maxW);
    }
    /** Draws text vertically centred on cy. Shrinks to fit maxW (use 0 for no limit). */
    private void text(String s, float x, float cy, float size, int color, boolean bold, Paint.Align al, float maxW) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(regular); // all lettering is regular weight
        p.setTextAlign(al);
        p.setColor(color);
        size = Math.max(size, 9f);
        p.setTextSize(size);
        if (maxW > 0) {
            float wdt = p.measureText(s);
            if (wdt > maxW) p.setTextSize(Math.max(7f, size * maxW / wdt));
        }
        cv.drawText(s, x, cy - (p.ascent() + p.descent()) / 2f, p);
    }
    private void center(String s, float x, float cy, float size, int color, boolean bold, float maxW) {
        text(s, x, cy, size, color, bold, Paint.Align.CENTER, maxW);
    }
    private float textWidth(String s, float size, boolean bold) {
        p.setTypeface(regular); // all lettering is regular weight
        p.setTextSize(Math.max(size, 9f));
        float w = p.measureText(s);
        return w;
    }
    private void triangle(float cx, float cy, float s, boolean up, int color) {
        path.reset();
        if (up) { path.moveTo(cx, cy - s); path.lineTo(cx + s * 1.1f, cy + s * 0.7f); path.lineTo(cx - s * 1.1f, cy + s * 0.7f); }
        else { path.moveTo(cx, cy + s); path.lineTo(cx + s * 1.1f, cy - s * 0.7f); path.lineTo(cx - s * 1.1f, cy - s * 0.7f); }
        path.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        cv.drawPath(path, p);
    }
    private void hit(float l, float t, float rt, float b, int a, int arg, int arg2) {
        hits.add(new Hit(new RectF(l, t, rt, b), a, arg, arg2));
    }
    private void focusRing(float l, float t, float rt, float b, float rad) {
        stroke(l - 0.5f * u, t - 0.5f * u, rt + 0.5f * u, b + 0.5f * u, rad, GLOW, 1.8f * u);
        stroke(l, t, rt, b, rad, BLUE, 0.7f * u);
    }
    private void button(float l, float t, float rt, float b, String label, int bg, int fg, boolean focus, int a, int arg) {
        card(l, t, rt, b, 2.4f * u, bg);
        center(label, (l + rt) / 2, (t + b) / 2, 3.7f * u, fg, true, rt - l - 1.5f * u);
        if (focus) focusRing(l, t, rt, b, 2.4f * u);
        hit(l, t, rt, b, a, arg, 0);
    }

    // ------------------------------------------------------------------------- draw
    @Override
    protected void onDraw(Canvas c) {
        cv = c;
        hits.clear();
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        u = u0 = Math.min(w, h) / 100f;
        applyTheme(m.theme);
        c.drawColor(PAGE);
        switch (m.view) {
            case Model.V_CAL: drawCalendar(w, h); break;
            case Model.V_DAY: drawDay(w, h); break;
            case Model.V_EDIT: drawEdit(w, h); break;
            case Model.V_UP: drawUpcoming(w, h); break;
            case Model.V_WEEK: drawWeek(w, h); break;
            case Model.V_CONV: drawConverter(w, h); break;
            case Model.V_HOLS: drawHolidays(w, h); break;
            default: drawSettings(w, h); break;
        }
        u = u0;
        drawSoftBar(w, h);
        if (m.view == Model.V_CAL && m.menuOpen) drawMenu(w, h);
    }

    /** The three soft-key labels along the bottom. Tapping them does the same as pressing the keys. */
    private void drawSoftBar(int w, int h) {
        float bh = BAR * u0, y = h - bh;
        fill(0, y, w, h, 0, BLUE_L);
        float third = w / 3f;
        text(m.softL(), 2.5f * u0, y + bh / 2, 3.8f * u0, BLUE_D, true, Paint.Align.LEFT, third - 3 * u0);
        center(m.softC(), w / 2f, y + bh / 2, 3.8f * u0, GREEN_D, true, third - 2 * u0);
        text(m.softR(), w - 2.5f * u0, y + bh / 2, 3.8f * u0, BLUE_D, true, Paint.Align.RIGHT, third - 3 * u0);
        hit(0, y, third, h, Model.A_SOFTL, 0, 0);
        hit(third, y, 2 * third, h, Model.A_OK, 0, 0);
        hit(2 * third, y, w, h, Model.A_SOFTR, 0, 0);
    }

    private void headerBack(int w, float hh) {
        fill(0, 0, w, hh, 0, BLUE);
    }

    private void drawHeader(int w, float hh, String title, String sub, String line3) {
        headerBack(w, hh);
        title(title, w / 2f, hh * 0.25f, 8f * u, WHITE, w - 28 * u);
        if (sub != null) center(sub, w / 2f, hh * 0.50f, 4.1f * u, 0xF2FFFFFF, false, w - 28 * u);
        if (line3 != null) center(line3, w / 2f, hh * 0.67f, 3.5f * u, 0xE6FFFFFF, false, w - 4 * u);
    }

    private void navCircles(float cy, int actLeft, int actRight) {
        float nr = 5.2f * u, lx = 8 * u, rx = getWidth() - 8 * u;
        circle(lx, cy, nr, 0x30FFFFFF); center("‹", lx, cy - 0.3f * u, 8 * u, WHITE, true, 0);
        circle(rx, cy, nr, 0x30FFFFFF); center("›", rx, cy - 0.3f * u, 8 * u, WHITE, true, 0);
        hit(lx - nr, cy - nr, lx + nr, cy + nr, actLeft, 0, 0);
        hit(rx - nr, cy - nr, rx + nr, cy + nr, actRight, 0, 0);
    }

    // ------------------------------------------------------------------- calendar
    private void drawCalendar(int w, int h) {
        float hh = 27 * u;
        int selRD = m.selRD(), wd = HebCal.dow(selRD);
        String line3 = null;
        if (m.mode == Model.M_DAY) {
            line3 = m.gregStr(HebCal.rdToGreg(selRD), wd);
            String hol = m.holidayLine(m.y, m.id, m.sel, wd);
            if (hol.length() > 0) line3 += "  ·  " + hol;
        }
        drawHeader(w, hh, Model.monthName(m.id, true) + " " + HebCal.gematria(m.y % 1000),
                Model.monthName(m.id, false) + "  ·  " + gregSpan(), line3);
        center("בס״ד", w - 7 * u, hh * 0.07f, 2.6f * u, 0xCCFFFFFF, false, 12 * u);
        // month arrows sit where the keys point (in Hebrew, "next" is on the left)
        navCircles(hh * 0.40f, m.he ? Model.A_NEXT : Model.A_PREV, m.he ? Model.A_PREV : Model.A_NEXT);
        // year row
        float yy = hh * 0.87f, bw = 6.5f * u, bh = 4.6f * u;
        title(String.valueOf(m.y), w / 2f, yy - 0.3f * u, 5.4f * u, WHITE, 0);
        float lb = w / 2f - 13 * u, rb = w / 2f + 13 * u;
        fill(lb - bw / 2, yy - bh / 2, lb + bw / 2, yy + bh / 2, 1.6f * u, 0x2EFFFFFF);
        fill(rb - bw / 2, yy - bh / 2, rb + bw / 2, yy + bh / 2, 1.6f * u, 0x2EFFFFFF);
        triangle(lb, yy, 1.5f * u, false, WHITE);
        triangle(rb, yy, 1.5f * u, true, WHITE);
        hit(lb - bw / 2, yy - bh / 2, lb + bw / 2, yy + bh / 2, m.upDir() > 0 ? Model.A_YDOWN : Model.A_YUP, 0, 0);
        hit(rb - bw / 2, yy - bh / 2, rb + bw / 2, yy + bh / 2, m.upDir() > 0 ? Model.A_YUP : Model.A_YDOWN, 0, 0);

        // the grid takes ALL the space between the header and the soft-key bar
        float gx = 1 * u, gy = hh + 1 * u, gw = w - 2 * u, gh = h - gy - BAR * u0 - 1 * u;
        drawGrid(gx, gy, gw, gh);
    }

    private String gregSpan() {
        HebCal.Month[] ms = HebCal.monthsOf(m.y);
        int len = ms[HebCal.monthIdx(ms, m.id)].len, first = HebCal.hebToRD(m.y, m.id, 1);
        HebCal.GDate a = HebCal.rdToGreg(first), b = HebCal.rdToGreg(first + len - 1);
        if (a.y == b.y) return (a.m == b.m ? m.gm(a.m) : m.gm(a.m) + " – " + m.gm(b.m)) + " " + a.y;
        return m.gms(a.m) + " " + a.y + " – " + m.gms(b.m) + " " + b.y;
    }

    private void drawGrid(float gx, float gy, float gw, float gh) {
        HebCal.Month[] ms = HebCal.monthsOf(m.y);
        int len = ms[HebCal.monthIdx(ms, m.id)].len;
        int first = HebCal.hebToRD(m.y, m.id, 1), sd = HebCal.dow(first);
        int rows = (sd + len + 6) / 7;
        float wdh = 5.4f * u, cw = gw / 7f, rh = (gh - wdh) / rows, gp = 0.35f * u, rad = 1.7f * u;
        for (int i = 0; i < 7; i++) {
            center(i == 6 ? "שבת" : m.wdShort(i), gx + (i + 0.5f) * cw, gy + wdh / 2, 3.1f * u, i == 6 ? GREEN_D : BLUE_D, true, cw);
        }
        float unit = Math.min(cw, rh * 0.85f);
        float curL = 0, curT = 0; boolean haveCur = false;
        for (int i = 0; i < rows * 7; i++) {
            int d = i - sd + 1;
            boolean in = d >= 1 && d <= len;
            int col = i % 7, row = i / 7;
            float l = gx + col * cw, t = gy + wdh + row * rh;
            int rd = first + d - 1;
            HebCal.HDate hd = in ? null : HebCal.rdToHeb(rd);
            boolean today = rd == m.todayRD;
            if (today) fill(l + gp, t + gp, l + cw - gp, t + rh - gp, rad, GREEN);
            else if (in) card(l + gp, t + gp, l + cw - gp, t + rh - gp - 0.4f * u, rad, col == 6 ? SHAB : WHITE);
            int hebC = today ? WHITE : in ? (col == 6 ? GREEN_D : INK) : FADED, grC = today ? 0xE6FFFFFF : in ? MUTE : FADED;
            // Hebrew day: top right; Gregorian day: bottom left
            text(HebCal.gematria(in ? d : hd.d), l + cw - 1.3f * u, t + rh * 0.25f, unit * (in ? 0.46f : 0.38f), hebC, in, Paint.Align.RIGHT, cw - 1.8f * u);
            HebCal.GDate g = HebCal.rdToGreg(rd);
            String gs = g.d == 1 ? g.d + " " + m.gms(g.m) : String.valueOf(g.d);
            text(gs, l + 1.3f * u, t + rh * 0.82f, unit * 0.27f, grC, false, Paint.Align.LEFT, cw - 1.8f * u);
            if (in) {
                // coloured bars: blue = holiday / fast, green = Chabad day (or Yom Tov), orange = your event
                List<HebCal.Hol> hs = m.holidays(m.y, m.id, d, i % 7);
                boolean hol = false, chab = false, major = false, ev = m.store.any(rd);
                for (HebCal.Hol x : hs) {
                    if (x.t.equals("omer")) continue;
                    if (x.t.equals("chabad")) chab = true; else if (x.t.equals("major")) major = true; else hol = true;
                }
                int n = (hol ? 1 : 0) + (major ? 1 : 0) + (chab ? 1 : 0) + (ev ? 1 : 0);
                if (n > 0) {
                    float bw = (cw - 2.8f * u - (n - 1) * 0.5f * u) / n, bh = Math.max(1.2f * u, rh * 0.10f), bx = l + 1.4f * u, by = t + rh * 0.52f;
                    if (hol) { fill(bx, by, bx + bw, by + bh, bh / 2, today ? WHITE : BLUE); bx += bw + 0.5f * u; }
                    if (major) { fill(bx, by, bx + bw, by + bh, bh / 2, today ? WHITE : GREEN_D); bx += bw + 0.5f * u; }
                    if (chab) { fill(bx, by, bx + bw, by + bh, bh / 2, today ? WHITE : GREEN); bx += bw + 0.5f * u; }
                    if (ev) fill(bx, by, bx + bw, by + bh, bh / 2, today ? WHITE : ORANGE);
                }
            }
            if (in && d == m.sel) {
                if (m.mode == Model.M_DAY) { curL = l + gp; curT = t + gp; haveCur = true; }
                else stroke(l + gp, t + gp, l + cw - gp, t + rh - gp, rad, BLUE, 0.6f * u);
            }
            if (in) hit(l, t, l + cw, t + rh, Model.A_CELL, d, 0);
            else hit(l, t, l + cw, t + rh, Model.A_CELLRD, rd, 0);
        }
        if (haveCur) {
            float rt = curL + cw - 2 * gp, b = curT + rh - 2 * gp;
            stroke(curL - 0.2f * u, curT - 0.2f * u, rt + 0.2f * u, b + 0.2f * u, rad, GLOW, 2.2f * u);
            stroke(curL, curT, rt, b, rad, BLUE, 1f * u);
        }
    }

    // ------------------------------------------------------------------------ menu
    private void drawMenu(int w, int h) {
        float soft = BAR * u0;
        fill(0, 0, w, h - soft, 0, SCRIM);
        hit(0, 0, w, h - soft, Model.A_MENUCLOSE, 0, 0);
        String[] items = m.menuLabels();
        float rowH = Math.min(12 * u, (h - soft - 5 * u) / items.length), pw = Math.min(w - 4 * u, 72 * u), ph = items.length * rowH + 2 * u;
        float x = w - 2 * u - pw, y = h - soft - 1.5f * u - ph;
        fill(x, y, x + pw, y + ph, 3 * u, WHITE);
        stroke(x, y, x + pw, y + ph, 3 * u, BLUE, 0.4f * u);
        hit(x, y, x + pw, y + ph, Model.A_MENUCLOSE + 100, 0, 0); // swallow taps on the panel gaps (unknown action = no-op)
        for (int i = 0; i < items.length; i++) {
            float ty = y + u + i * rowH;
            boolean foc = i == m.menuIdx;
            if (foc) fill(x + 1.2f * u, ty + 0.4f * u, x + pw - 1.2f * u, ty + rowH - 0.4f * u, 2.4f * u, BLUE);
            text(items[i], m.he ? x + pw - 3 * u : x + 3 * u, ty + rowH / 2, 5.4f * u, foc ? WHITE : INK, foc,
                    m.he ? Paint.Align.RIGHT : Paint.Align.LEFT, pw - 6 * u);
            hit(x, ty, x + pw, ty + rowH, Model.A_MENUITEM, i, 0);
        }
    }

    // ---------------------------------------------------------------------- day screen
    private void drawDay(int w, int h) {
        float hh = 24 * u;
        int rd = m.selRD(), wd = HebCal.dow(rd);
        drawHeader(w, hh, m.hebStr(m.y, m.id, m.sel, true), m.gregStr(HebCal.rdToGreg(rd), wd), m.hebStr(m.y, m.id, m.sel, false));
        navCircles(hh * 0.40f, Model.A_PREV, Model.A_NEXT);

        // holidays and the Torah portion of the day
        float infoTop = hh + 1.5f * u, ih = 11 * u;
        List<Model.Info> info = m.dayInfo(rd);
        for (int i = 0; i < info.size() && i < 4; i++) {
            Model.Info f = info.get(i);
            int bg = f.kind == Model.I_PARSHA ? GREEN_L : f.kind == Model.I_CHABAD ? GREEN_L : WHITE;
            int fg = f.kind == Model.I_PARSHA || f.kind == Model.I_CHABAD ? GREEN_D : f.kind == Model.I_OMER ? MUTE : BLUE_D;
            card(2 * u, infoTop, w - 2 * u, infoTop + ih, 2.4f * u, bg);
            fill(2 * u, infoTop + 1.2f * u, 3.2f * u, infoTop + ih - 1.2f * u, 0.5f * u, f.kind == Model.I_PARSHA ? GREEN : f.kind == Model.I_CHABAD ? GREEN : f.kind == Model.I_MAJOR ? GREEN_D : f.kind == Model.I_OMER ? FADED : BLUE);
            text(f.text, 5 * u, infoTop + ih / 2, f.kind == Model.I_PARSHA ? 5.8f * u : 5f * u, fg, f.kind != Model.I_OMER, Paint.Align.LEFT, w - 11 * u);
            infoTop += ih + 1.2f * u;
        }
        List<EventStore.Event> ev = m.dayEvents();
        int n = ev.size();
        m.dayIdx = Model.clamp(m.dayIdx, 0, n);
        float rowH = 13.5f * u, gap = 1.6f * u, top = infoTop + 0.8f * u, bottom = h - BAR * u0 - 1 * u;
        if (n == 0) { center(m.s(Model.S_NOEVENTS), w / 2f, top + 3 * u, 3.6f * u, MUTE, false, w - 6 * u); top += 7 * u; }
        int visible = Math.max(1, (int) ((bottom - top + gap) / (rowH + gap)));
        if (m.dayIdx < m.dayScroll) m.dayScroll = m.dayIdx;
        if (m.dayIdx >= m.dayScroll + visible) m.dayScroll = m.dayIdx - visible + 1;
        float x = 2 * u, rw = w - 4 * u;
        for (int i = m.dayScroll; i <= n && i < m.dayScroll + visible; i++) {
            float y = top + (i - m.dayScroll) * (rowH + gap);
            boolean foc = i == m.dayIdx;
            card(x, y, x + rw, y + rowH, 2.4f * u, i < n ? WHITE : GREEN_L);
            if (i < n) {
                EventStore.Event e = ev.get(i);
                float tw = 18 * u;
                boolean rtl = m.he;
                float tx = rtl ? x + rw - 2.5f * u : x + 2.5f * u;
                Paint.Align al = rtl ? Paint.Align.RIGHT : Paint.Align.LEFT;
                float cx = rtl ? x + rw - tw - 2.5f * u : x + tw + 2.5f * u;
                text(m.timeLabel(e.minutes), tx, y + rowH / 2, 3.8f * u, GREEN_D, true, al, tw - 1 * u);
                text(e.title, cx, y + rowH * 0.36f, 4.3f * u, INK, true, al, rw - tw - 6 * u);
                String sub = (e.remind >= 0 ? m.remindLabel(e.remind) : "") + (e.repeat != EventStore.ONCE ? (e.remind >= 0 ? "  ·  " : "") + m.repeatLabel(e.repeat) : "");
                if (e.location.length() > 0) sub = e.location + (sub.length() > 0 ? "  ·  " + sub : "");
                if (sub.length() > 0) text(sub, cx, y + rowH * 0.74f, 2.8f * u, MUTE, false, al, rw - tw - 6 * u);
            } else {
                center("+  " + m.s(Model.S_ADDEV), x + rw / 2, y + rowH / 2, 4.2f * u, GREEN_D, true, rw - 4 * u);
            }
            if (foc) focusRing(x, y, x + rw, y + rowH, 2.4f * u);
            hit(x, y, x + rw, y + rowH, Model.A_ROW, i, 0);
        }
    }

    // -------------------------------------------------------------------- weekly view
    private void drawWeek(int w, int h) {
        float hh = 21 * u;
        int sel = m.selRD(), start = sel - HebCal.dow(sel);
        HebCal.GDate g0 = HebCal.rdToGreg(start), g1 = HebCal.rdToGreg(start + 6);
        String range = g0.d + (g0.m == g1.m ? "" : " " + m.gms(g0.m)) + " – " + g1.d + " " + m.gms(g1.m) + " " + g1.y;
        HebCal.HDate hs = HebCal.rdToHeb(start), he = HebCal.rdToHeb(start + 6);
        String title = Model.monthName(hs.id, true) + (he.id.equals(hs.id) ? "" : " – " + Model.monthName(he.id, true)) + " " + HebCal.gematria(he.y % 1000);
        drawHeader(w, hh, title, range, null);
        navCircles(hh * 0.40f, Model.A_PREV, Model.A_NEXT);
        float top = hh + 1.2f * u, bottom = h - BAR * u0 - 1 * u, gap = 0.9f * u, rowH = (bottom - top - 6 * gap) / 7f;
        float x = 1.5f * u, rw = w - 3 * u, bw = 15 * u;
        for (int i = 0; i < 7; i++) {
            int rd = start + i;
            HebCal.HDate hd = HebCal.rdToHeb(rd);
            HebCal.GDate gd = HebCal.rdToGreg(rd);
            float y = top + i * (rowH + gap);
            boolean today = rd == m.todayRD, foc = rd == sel;
            card(x, y, x + rw, y + rowH, 2.2f * u, i == 6 ? SHAB : WHITE);
            fill(x, y, x + bw, y + rowH, 2.2f * u, today ? GREEN : i == 6 ? SHAB_D : BLUE_L);
            title(HebCal.gematria(hd.d), x + bw / 2, y + rowH * 0.36f, 5.8f * u, today ? WHITE : INK, bw - 1.5f * u);
            center(m.wdShort(i) + " " + gd.d, x + bw / 2, y + rowH * 0.76f, 3f * u, today ? 0xE6FFFFFF : MUTE, false, bw - 1 * u);
            StringBuilder l1 = new StringBuilder();
            for (Model.Info f : m.dayInfo(rd)) { if (f.kind == Model.I_OMER) continue; if (l1.length() > 0) l1.append("  ·  "); l1.append(f.text); }
            StringBuilder l2 = new StringBuilder();
            for (EventStore.Event e : m.store.on(rd)) {
                if (l2.length() > 0) l2.append("  ·  ");
                if (e.minutes >= 0) l2.append(m.timeLabel(e.minutes)).append(' ');
                l2.append(e.title);
            }
            float tx = x + bw + 2 * u, tw = rw - bw - 4 * u;
            if (l1.length() > 0 && l2.length() > 0) {
                text(l1.toString(), tx, y + rowH * 0.30f, 4.0f * u, i == 6 ? GREEN_D : BLUE_D, true, Paint.Align.LEFT, tw);
                text(l2.toString(), tx, y + rowH * 0.72f, 4.0f * u, 0xFFC25E00, false, Paint.Align.LEFT, tw);
            } else if (l1.length() > 0) {
                text(l1.toString(), tx, y + rowH / 2, 4.3f * u, i == 6 ? GREEN_D : BLUE_D, true, Paint.Align.LEFT, tw);
            } else if (l2.length() > 0) {
                text(l2.toString(), tx, y + rowH / 2, 4.3f * u, 0xFFC25E00, false, Paint.Align.LEFT, tw);
            }
            if (foc) focusRing(x, y, x + rw, y + rowH, 2.2f * u);
            hit(x, y, x + rw, y + rowH, Model.A_ROW, i, 0);
        }
    }

    // ----------------------------------------------------------------- event editor
    private void drawSubHeader(int w, float hh, String title, String sub) {
        headerBack(w, hh);
        center(title, w / 2f, sub == null ? hh / 2f : hh * 0.38f, 5.6f * u, WHITE, true, w - 28 * u);
        if (sub != null) center(sub, w / 2f, hh * 0.74f, 3.2f * u, 0xDDFFFFFF, false, w - 8 * u);
        float bx = m.he ? w - 8 * u : 8 * u;
        circle(bx, hh / 2f, 4.6f * u, 0x30FFFFFF);
        center(m.he ? "›" : "‹", bx, hh / 2f - 0.3f * u, 7 * u, WHITE, true, 0);
        hit(bx - 5 * u, 0, bx + 5 * u, hh, Model.A_BACK, 0, 0);
    }

    private void drawEdit(int w, int h) {
        u = Math.min(u, (h - BAR * u0) / 108f);
        float hh = 15 * u;
        int rd = m.edit.rd;
        drawSubHeader(w, hh, m.s(m.editNew ? Model.S_NEWEVENT : Model.S_EDITEVENT),
                m.gregStr(HebCal.rdToGreg(rd), HebCal.dow(rd)));
        float cw = Math.min(w - 6 * u, 120 * u), left = (w - cw) / 2f, y = hh + 2f * u, rh = 10f * u, gap = 1.4f * u;
        EventStore.Event e = m.edit;
        String[] labs = {m.s(Model.S_TITLE), m.s(Model.S_TIME), m.s(Model.S_REMIND), m.s(Model.S_REPEAT), "Location", "Notes"};
        String[] vals = {e.title.length() == 0 ? m.s(Model.S_TAP) : e.title, m.timeLabel(e.minutes), m.remindLabel(e.remind),
                m.repeatLabel(e.repeat), e.location.length() == 0 ? m.s(Model.S_TAP) : e.location,
                e.notes.length() == 0 ? m.s(Model.S_TAP) : e.notes};
        for (int i = 0; i < m.editRows(); i++) {
            boolean foc = m.editField == i;
            if (i < Model.F_SAVE) {
                card(left, y, left + cw, y + rh, 2.4f * u, foc ? BLUE_L : WHITE);
                if (foc) focusRing(left, y, left + cw, y + rh, 2.4f * u);
                Paint.Align a1 = m.he ? Paint.Align.RIGHT : Paint.Align.LEFT, a2 = m.he ? Paint.Align.LEFT : Paint.Align.RIGHT;
                text(labs[i], m.he ? left + cw - 3 * u : left + 3 * u, y + rh / 2, 3.6f * u, MUTE, false, a1, cw * 0.28f);
                boolean placeholder = vals[i].equals(m.s(Model.S_TAP));
                text(vals[i], m.he ? left + 3 * u : left + cw - 3 * u, y + rh / 2, 4.1f * u, placeholder ? MUTE : GREEN_D, !placeholder, a2, cw * 0.66f);
                hit(left, y, left + cw, y + rh, Model.A_ROW, i, 0);
            } else if (i == Model.F_SAVE) {
                button(left, y, left + cw, y + rh, m.s(Model.S_SAVE), GREEN, WHITE, foc, Model.A_ROW, i);
            } else {
                button(left, y, left + cw, y + rh, m.s(Model.S_DELETE), BLUE_L, BLUE_D, foc, Model.A_ROW, i);
            }
            y += rh + gap;
        }
    }

    // --------------------------------------------------------------- upcoming events
    private void drawUpcoming(int w, int h) {
        float hh = 14 * u;
        drawSubHeader(w, hh, m.query == null ? m.s(Model.S_UPCOMING) : "Search: " + m.query, null);
        int n = m.up.size();
        if (n == 0) { center(m.query == null ? m.s(Model.S_NOUP) : "No matching events", w / 2f, (h - BAR * u0) / 2f, 4.4f * u, MUTE, false, w - 8 * u); return; }
        float rowH = 13.5f * u, gap = 1.6f * u, top = hh + 2 * u, bottom = h - BAR * u0 - 1 * u;
        int visible = Math.max(1, (int) ((bottom - top + gap) / (rowH + gap)));
        if (m.upIdx < m.upScroll) m.upScroll = m.upIdx;
        if (m.upIdx >= m.upScroll + visible) m.upScroll = m.upIdx - visible + 1;
        float x = 2 * u, rw = w - 4 * u;
        Paint.Align al = m.he ? Paint.Align.RIGHT : Paint.Align.LEFT;
        float tx = m.he ? x + rw - 3 * u : x + 3 * u;
        for (int i = m.upScroll; i < n && i < m.upScroll + visible; i++) {
            Model.Up it = m.up.get(i);
            float y = top + (i - m.upScroll) * (rowH + gap);
            card(x, y, x + rw, y + rowH, 2.4f * u, WHITE);
            HebCal.HDate hd = HebCal.rdToHeb(it.rd);
            String when = m.gregShort(HebCal.rdToGreg(it.rd), HebCal.dow(it.rd)) + "  ·  " + m.hebStr(hd.y, hd.id, hd.d, m.he)
                    + (it.e.minutes >= 0 ? "  ·  " + m.timeLabel(it.e.minutes) : "");
            text(when, tx, y + rowH * 0.30f, 2.9f * u, GREEN_D, true, al, rw - 6 * u);
            text(it.e.title, tx, y + rowH * 0.68f, 4.3f * u, INK, true, al, rw - 6 * u);
            if (i == m.upIdx) focusRing(x, y, x + rw, y + rowH, 2.4f * u);
            hit(x, y, x + rw, y + rowH, Model.A_ROW, i, 0);
        }
    }

    // ------------------------------------------------------------- coming holidays
    private void drawHolidays(int w, int h) {
        float hh = 14 * u;
        drawSubHeader(w, hh, "Coming holidays", null);
        int n = m.coming.size();
        float rowH = 13.5f * u, gap = 1.4f * u, top = hh + 2 * u, bottom = h - BAR * u0 - 1 * u;
        int visible = Math.max(1, (int) ((bottom - top + gap) / (rowH + gap)));
        if (m.holIdx < m.holScroll) m.holScroll = m.holIdx;
        if (m.holIdx >= m.holScroll + visible) m.holScroll = m.holIdx - visible + 1;
        float x = 2 * u, rw = w - 4 * u;
        for (int i = m.holScroll; i < n && i < m.holScroll + visible; i++) {
            Model.Coming c = m.coming.get(i);
            float y = top + (i - m.holScroll) * (rowH + gap);
            card(x, y, x + rw, y + rowH, 2.4f * u, WHITE);
            HebCal.HDate hd = HebCal.rdToHeb(c.rd);
            text(m.gregShort(HebCal.rdToGreg(c.rd), HebCal.dow(c.rd)) + "  ·  " + m.hebStr(hd.y, hd.id, hd.d, true),
                    x + 3 * u, y + rowH * 0.30f, 3f * u, MUTE, false, Paint.Align.LEFT, rw * 0.66f);
            text(m.inDays(c.rd), x + rw - 3 * u, y + rowH * 0.30f, 3f * u, GREEN_D, true, Paint.Align.RIGHT, rw * 0.3f);
            text(c.name, x + 3 * u, y + rowH * 0.70f, 4.4f * u, INK, true, Paint.Align.LEFT, rw - 6 * u);
            if (i == m.holIdx) focusRing(x, y, x + rw, y + rowH, 2.4f * u);
            hit(x, y, x + rw, y + rowH, Model.A_ROW, i, 0);
        }
    }

    // ------------------------------------------------------------------ converter
    private void drawConverter(int w, int h) {
        u = Math.min(u, (h - BAR * u0) / 108f);
        float hh = 14 * u;
        drawSubHeader(w, hh, m.s(Model.S_CONVTITLE), null);
        float cw = Math.min(w - 6 * u, 115 * u), left = (w - cw) / 2f, y = hh + 3 * u;
        float mh = 10 * u;
        card(left, y, left + cw, y + mh, 2.4f * u, WHITE);
        center((m.g2h ? m.s(Model.S_G2H) : m.s(Model.S_H2G)) + "  ↔", left + cw / 2, y + mh / 2, 4f * u, BLUE_D, true, cw - 3 * u);
        if (m.cf == 0) focusRing(left, y, left + cw, y + mh, 2.4f * u);
        hit(left, y, left + cw, y + mh, Model.A_TOGGLE, 0, 0);
        y += mh + 2.5f * u;
        String[] vals, labs = {m.s(Model.S_DAY), m.s(Model.S_MONTH), m.s(Model.S_YEAR)};
        if (m.g2h) vals = new String[]{String.valueOf(m.sd), m.gm(m.sm), String.valueOf(m.sy)};
        else vals = new String[]{m.dayLabel(m.sd), Model.monthName(m.sid, m.he), String.valueOf(m.sy)};
        float gap = 2 * u, unitW = (cw - 2 * gap) / 3.9f;
        float[] ws = {unitW, unitW * 1.6f, unitW * 1.3f};
        float sh = 32 * u;
        for (int j = 0; j < 3; j++) {
            int pos = m.he ? 2 - j : j;
            float xl = left;
            for (int q = 0; q < pos; q++) xl += ws[m.he ? 2 - q : q] + gap;
            float xr = xl + ws[j];
            boolean foc = m.cf == j + 1;
            card(xl, y, xr, y + sh, 2.4f * u, foc ? BLUE_L : WHITE);
            if (foc) focusRing(xl, y, xr, y + sh, 2.4f * u);
            center(labs[j], (xl + xr) / 2, y + 3.4f * u, 2.6f * u, MUTE, false, ws[j]);
            triangle((xl + xr) / 2, y + 9.5f * u, 2f * u, true, BLUE);
            center(vals[j], (xl + xr) / 2, y + 16.5f * u, 5.4f * u, INK, true, ws[j] - 1.5f * u);
            triangle((xl + xr) / 2, y + 24 * u, 2f * u, false, BLUE);
            hit(xl, y, xr, y + sh, Model.A_FIELD, j + 1, 0); // added first: later (more specific) hits win
            hit(xl, y + 5.5f * u, xr, y + 13 * u, Model.A_ADJ, j + 1, 1);
            hit(xl, y + 20 * u, xr, y + sh, Model.A_ADJ, j + 1, -1);
        }
        y += sh + 2.5f * u;
        int rd = m.convRD();
        HebCal.HDate hd = HebCal.rdToHeb(rd);
        HebCal.GDate gd = HebCal.rdToGreg(rd);
        int wd = HebCal.dow(rd);
        String r1, r2;
        if (m.g2h) { r1 = m.hebStr(hd.y, hd.id, hd.d, m.he); r2 = m.hebStr(hd.y, hd.id, hd.d, !m.he); }
        else { r1 = m.gregStr(gd, wd); r2 = m.wd(wd); }
        String hs = m.holidayLine(hd.y, hd.id, hd.d, wd);
        float rh = 28 * u;
        fill(left, y, left + cw, y + rh, 2.8f * u, GREEN);
        center(m.s(Model.S_RESULT), left + cw / 2, y + 3.4f * u, 2.6f * u, 0xD9FFFFFF, false, 0);
        title(r1, left + cw / 2, y + 10.5f * u, 6.6f * u, WHITE, cw - 4 * u);
        center(r2, left + cw / 2, y + 17.5f * u, 3.8f * u, 0xF2FFFFFF, false, cw - 4 * u);
        if (hs.length() > 0) center(hs, left + cw / 2, y + 23.5f * u, 3f * u, 0xE6FFFFFF, false, cw - 4 * u);
        y += rh + 2.5f * u;
        button(left, y, left + cw, y + 10 * u, m.s(Model.S_SHOW), BLUE, WHITE, m.cf == 4, Model.A_SHOW, 0);
    }

    // ------------------------------------------------------------------- settings
    private void drawSettings(int w, int h) {
        u = Math.min(u, (h - BAR * u0) / 80f);
        float hh = 14 * u;
        drawSubHeader(w, hh, m.s(Model.S_SETTITLE), null);
        String[] labels = {m.s(Model.S_HOL), m.s(Model.S_CHABAD), m.s(Model.S_UD), "Color theme"};
        String[] vals = {m.israel ? m.s(Model.S_ISR) : m.s(Model.S_DIA),
                m.chabad ? m.s(Model.S_ON) : m.s(Model.S_OFF), m.invY ? m.s(Model.S_UD1) : m.s(Model.S_UD0), Model.THEME_NAMES[m.theme]};
        float cw = Math.min(w - 6 * u, 115 * u), left = (w - cw) / 2f, y = hh + 3 * u, rh = 12 * u;
        for (int i = 0; i < 4; i++) {
            boolean foc = m.setIdx == i;
            card(left, y, left + cw, y + rh, 2.4f * u, foc ? BLUE_L : WHITE);
            if (foc) focusRing(left, y, left + cw, y + rh, 2.4f * u);
            Paint.Align a1 = m.he ? Paint.Align.RIGHT : Paint.Align.LEFT, a2 = m.he ? Paint.Align.LEFT : Paint.Align.RIGHT;
            text(labels[i], m.he ? left + cw - 3 * u : left + 3 * u, y + rh / 2, 4f * u, INK, false, a1, cw * 0.45f);
            text(vals[i], m.he ? left + 3 * u : left + cw - 3 * u, y + rh / 2, 4f * u, GREEN_D, true, a2, cw * 0.5f);
            hit(left, y, left + cw, y + rh, Model.A_SETROW, i, 0);
            y += rh + 2.5f * u;
        }
    }

    // ----------------------------------------------------------------------- input
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        int k;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: k = Model.UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: k = Model.DOWN; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: k = Model.LEFT; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: k = Model.RIGHT; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A: k = Model.OK; break;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_BUTTON_B: k = Model.BACK; break;
            case KeyEvent.KEYCODE_SOFT_LEFT: k = Model.SOFTL; break;
            case KeyEvent.KEYCODE_SOFT_RIGHT: k = Model.SOFTR; break;
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_M: k = Model.MENU; break;
            case KeyEvent.KEYCODE_PAGE_UP: k = Model.PGUP; break;
            case KeyEvent.KEYCODE_PAGE_DOWN: k = Model.PGDN; break;
            case KeyEvent.KEYCODE_T: k = Model.KT; break;
            case KeyEvent.KEYCODE_C: k = Model.KC; break;
            case KeyEvent.KEYCODE_S: k = Model.KS; break;
            default: return super.onKeyDown(keyCode, event);
        }
        boolean handled = m.key(k);
        if (handled) invalidate();
        return handled; // an unhandled BACK falls through and closes the app
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getAction();
        if (a == MotionEvent.ACTION_DOWN) return true;
        if (a == MotionEvent.ACTION_UP) {
            float x = e.getX(), y = e.getY();
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit ht = hits.get(i);
                if (ht.r.contains(x, y)) { m.act(ht.a, ht.arg, ht.arg2); invalidate(); break; }
            }
            return true;
        }
        return super.onTouchEvent(e);
    }
}
