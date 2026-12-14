package de.yuh.chesshelper;

import android.graphics.Bitmap;

/** Sucht automatisch ein 8x8-Schachbrett (horizontal zentriert) auf dem Bildschirm. */
class BoardFinder {
    static float gray(int c) { return 0.299f * ((c >> 16) & 255) + 0.587f * ((c >> 8) & 255) + 0.114f * (c & 255); }

    interface Img { float at(int x, int y); }

    static float med3(float a, float b, float c) { return Math.max(Math.min(a, b), Math.min(Math.max(a, b), c)); }

    static float score(Img g, float L, float T, float S) {
        float sq = S / 8f, sl = 0, sl2 = 0, sd = 0, sd2 = 0;
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
            float x0 = L + c * sq, y0 = T + r * sq;
            float v = med3(g.at((int) (x0 + .5f * sq), (int) (y0 + .1f * sq)),
                           g.at((int) (x0 + .1f * sq), (int) (y0 + .5f * sq)),
                           g.at((int) (x0 + .9f * sq), (int) (y0 + .5f * sq)));
            if (((r + c) & 1) == 0) { sl += v; sl2 += v * v; } else { sd += v; sd2 += v * v; }
        }
        float ml = sl / 32, md = sd / 32;
        return Math.abs(ml - md) - (float) Math.sqrt(Math.max(sl2 / 32 - ml * ml, 0)) - (float) Math.sqrt(Math.max(sd2 / 32 - md * md, 0));
    }

    /** @return {left, top, size} in Bildschirm-Pixeln oder null */
    static int[] find(Bitmap bm) {
        final int W = bm.getWidth(), H = bm.getHeight(), k = 4, w = W / k, h = H / k;
        int[] px = new int[w * h];
        Bitmap.createScaledBitmap(bm, w, h, true).getPixels(px, 0, w, 0, 0, w, h);
        final float[] g = new float[w * h];
        for (int i = 0; i < px.length; i++) g[i] = gray(px[i]);
        Img small = (x, y) -> g[Math.min(h - 1, Math.max(0, y)) * w + Math.min(w - 1, Math.max(0, x))];
        float best = -1e9f; int bS = 0, bT = 0;
        for (int S = w; S >= w * 6 / 10; S--) {
            int L = (w - S) / 2;
            for (int T = 0; T + S <= h; T++) { float sc = score(small, L, T, S); if (sc > best) { best = sc; bS = S; bT = T; } }
        }
        if (best < 12) return null;
        Img full = (x, y) -> gray(bm.getPixel(Math.min(W - 1, Math.max(0, x)), Math.min(H - 1, Math.max(0, y))));
        int fS = bS * k, fT = bT * k; float fb = -1e9f; int rS = fS, rT = fT;
        for (int S = fS - 2 * k; S <= fS + 2 * k; S++) for (int T = fT - k; T <= fT + k; T++) {
            if (S > W || T < 0 || T + S > H) continue;
            float sc = score(full, (W - S) / 2f, T, S);
            if (sc > fb) { fb = sc; rS = S; rT = T; }
        }
        return new int[]{(W - rS) / 2, rT, rS};
    }
}
