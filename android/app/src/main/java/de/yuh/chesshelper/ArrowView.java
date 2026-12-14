package de.yuh.chesshelper;

import android.content.Context;
import android.graphics.*;
import android.view.View;

class ArrowView extends View {
    float[] mv; int L, T, S; boolean grid; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    ArrowView(Context c) { super(c); }

    void set(float[] m, int l, int t, int s, boolean g) { mv = m; L = l; T = t; S = s; grid = g; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        int[] o = new int[2]; getLocationOnScreen(o); c.translate(-o[0], -o[1]);
        if (grid) {
            p.setStyle(Paint.Style.STROKE); p.setColor(0xFFFF00FF); p.setStrokeWidth(3);
            for (int i = 0; i <= 8; i++) { float d = i * S / 8f; c.drawLine(L + d, T, L + d, T + S, p); c.drawLine(L, T + d, L + S, T + d, p); }
        }
        if (mv != null) {
            float sq = S / 8f;
            p.setStyle(Paint.Style.STROKE); p.setColor(0xFF00E676); p.setStrokeWidth(sq / 6);
            c.drawLine(mv[0], mv[1], mv[2], mv[3], p);
            p.setStyle(Paint.Style.FILL); c.drawCircle(mv[2], mv[3], sq / 3, p);
            p.setColor(0xFFFFEB3B); c.drawCircle(mv[0], mv[1], sq / 5, p);
        }
    }
}
