package de.yuh.chesshelper;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Zeichnet Rahmen am Feldrand (außerhalb des Erkennungsbereichs, stört die Figurenerkennung nicht). */
class ArrowView extends View {
    String wm, bm; int L, T, S; boolean wb = true, grid; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    ArrowView(Context c) { super(c); }

    void set(String w, String b, int l, int t, int s, boolean whiteBottom, boolean g) {
        wm = w; bm = b; L = l; T = t; S = s; wb = whiteBottom; grid = g; postInvalidate();
    }

    void frame(Canvas c, int f, int r, float width) {
        float sq = S / 8f; int col = wb ? f : 7 - f, row = wb ? 7 - r : r;
        float in = sq * 0.01f + width / 2;
        p.setStrokeWidth(width);
        c.drawRect(L + col * sq + in, T + row * sq + in, L + (col + 1) * sq - in, T + (row + 1) * sq - in, p);
    }

    void move(Canvas c, String m, int color) {
        if (m == null || m.length() < 4 || m.charAt(0) < 'a' || m.charAt(0) > 'h') return;
        p.setColor(color); float sq = S / 8f;
        frame(c, m.charAt(0) - 'a', m.charAt(1) - '1', sq * 0.02f);
        frame(c, m.charAt(2) - 'a', m.charAt(3) - '1', sq * 0.04f);
    }

    @Override protected void onDraw(Canvas c) {
        int[] o = new int[2]; getLocationOnScreen(o); c.translate(-o[0], -o[1]);
        p.setStyle(Paint.Style.STROKE);
        if (grid) {
            p.setColor(0xFFFF00FF); p.setStrokeWidth(3);
            for (int i = 0; i <= 8; i++) { float d = i * S / 8f; c.drawLine(L + d, T, L + d, T + S, p); c.drawLine(L, T + d, L + S, T + d, p); }
        }
        move(c, wm, 0xFF00E676); // Weiß = grün
        move(c, bm, 0xFF2979FF); // Schwarz = blau
    }
}
