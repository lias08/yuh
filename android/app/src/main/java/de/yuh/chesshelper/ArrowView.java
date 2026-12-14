package de.yuh.chesshelper;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Zeichnet Pfeile für den besten Zug (grün = Weiß, blau = Schwarz) direkt aufs Brett. */
class ArrowView extends View {
    String wm, bm, pw, pb; int ver; Bitmap cache; int cver = -1, cl, ct, cs; int L, T, S; boolean wb = true, grid; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    ArrowView(Context c) { super(c); }

    synchronized void set(String w, String b, int l, int t, int s, boolean whiteBottom, boolean g) {
        pw = wm; pb = bm; wm = w; bm = b; L = l; T = t; S = s; wb = whiteBottom; grid = g; ver++; postInvalidate();
    }

    synchronized void clearAll() { wm = bm = pw = pb = null; grid = false; ver++; postInvalidate(); }

    float[] center(int f, int r) {
        float sq = S / 8f; int col = wb ? f : 7 - f, row = wb ? 7 - r : r;
        return new float[]{L + (col + .5f) * sq, T + (row + .5f) * sq};
    }

    void arrow(Canvas c, String m, int color, float extra) {
        if (m == null || m.length() < 4 || m.charAt(0) < 'a' || m.charAt(0) > 'h') return;
        float sq = S / 8f;
        float[] a = center(m.charAt(0) - 'a', m.charAt(1) - '1'), b = center(m.charAt(2) - 'a', m.charAt(3) - '1');
        float dx = b[0] - a[0], dy = b[1] - a[1], len = (float) Math.hypot(dx, dy); if (len < 1) return;
        float ux = dx / len, uy = dy / len, head = sq * 0.4f, w = sq * 0.14f + extra;
        float ex = b[0] - ux * head * 0.8f, ey = b[1] - uy * head * 0.8f;
        p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(w);
        c.drawLine(a[0], a[1], ex, ey, p);
        Path h = new Path(); float hw = head * 0.6f + extra;
        h.moveTo(b[0] + ux * extra, b[1] + uy * extra);
        h.lineTo(ex - ux * extra - uy * hw, ey - uy * extra + ux * hw);
        h.lineTo(ex - ux * extra + uy * hw, ey - uy * extra - ux * hw); h.close();
        p.setStyle(Paint.Style.FILL); c.drawPath(h, p);
    }

    /** Maske (brett-lokal, SxS) aller Pixel, die von aktuellen/vorherigen Pfeilen verdeckt sein können. */
    synchronized Bitmap mask(int l, int t, int s) {
        if (wm == null && bm == null && pw == null && pb == null) return null;
        if (cver == ver && cl == l && ct == t && cs == s) return cache;
        Bitmap mk = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(mk); c.translate(-l, -t);
        float ex = S / 8f * 0.08f;
        for (String m : new String[]{wm, bm, pw, pb}) arrow(c, m, Color.WHITE, ex);
        cache = mk; cver = ver; cl = l; ct = t; cs = s;
        return mk;
    }

    @Override protected synchronized void onDraw(Canvas c) {
        int[] o = new int[2]; getLocationOnScreen(o); c.translate(-o[0], -o[1]);
        if (grid) {
            p.setStyle(Paint.Style.STROKE); p.setColor(0xFFFF00FF); p.setStrokeWidth(3);
            for (int i = 0; i <= 8; i++) { float d = i * S / 8f; c.drawLine(L + d, T, L + d, T + S, p); c.drawLine(L, T + d, L + S, T + d, p); }
        }
        arrow(c, wm, 0xCC00E676, 0);
        arrow(c, bm, 0xCC2979FF, 0);
    }
}
