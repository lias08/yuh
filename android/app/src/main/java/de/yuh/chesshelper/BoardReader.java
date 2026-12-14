package de.yuh.chesshelper;

import android.content.Context;
import android.graphics.Bitmap;
import java.io.*;
import java.util.*;

/** Erkennt Figuren per Template-Matching; Templates werden aus der Grundstellung gelernt. */
class BoardReader {
    static final int N = 32; static final float TH = 30;
    ArrayList<float[]> feats = new ArrayList<>(); StringBuilder labels = new StringBuilder();
    final File file;

    @SuppressWarnings("unchecked")
    BoardReader(Context c) {
        file = new File(c.getFilesDir(), "templates.bin");
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
            feats = (ArrayList<float[]>) in.readObject(); labels = new StringBuilder((String) in.readObject());
        } catch (Exception e) { feats = new ArrayList<>(); labels = new StringBuilder(); }
    }

    boolean ready() { return !feats.isEmpty(); }

    static boolean border(int i) { int x = i % N, y = i / N; return x == 0 || y == 0 || x == N - 1 || y == N - 1; }

    /** Feature: Graustufen der Figurpixel, Hintergrund (vom Rand aus erreichbar) = -1. */
    static float[] feat(Bitmap bm, int x, int y, int s) { return feat(bm, x, y, s, null, 0, 0); }

    /** mask: brett-lokale Pfeilmaske (oder null); verdeckte Pixel werden ignoriert (NaN). */
    static float[] feat(Bitmap bm, int x, int y, int s, Bitmap mask, int L, int T) {
        int in = Math.round(s * 0.06f);
        Bitmap sq = Bitmap.createScaledBitmap(Bitmap.createBitmap(bm, x + in, y + in, s - 2 * in, s - 2 * in), N, N, true);
        int[] px = new int[N * N]; sq.getPixels(px, 0, N, 0, 0, N, N);
        boolean[] ign = new boolean[N * N];
        if (mask != null) {
            int[] mp = new int[N * N];
            Bitmap.createScaledBitmap(Bitmap.createBitmap(mask, x - L + in, y - T + in, s - 2 * in, s - 2 * in), N, N, true).getPixels(mp, 0, N, 0, 0, N, N);
            for (int i = 0; i < N * N; i++) ign[i] = (mp[i] >>> 24) > 0;
        }
        float[] g = new float[N * N]; float[] ring = new float[4 * N - 4]; int k = 0;
        for (int i = 0; i < N * N; i++) {
            int c = px[i];
            g[i] = 0.299f * ((c >> 16) & 255) + 0.587f * ((c >> 8) & 255) + 0.114f * (c & 255);
            if (border(i) && !ign[i]) ring[k++] = g[i];
        }
        if (k == 0) { float[] f = new float[N * N]; Arrays.fill(f, Float.NaN); return f; }
        Arrays.sort(ring, 0, k); float bg = ring[k / 2];
        boolean[] seen = new boolean[N * N]; ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int i = 0; i < N * N; i++) if (border(i) && !ign[i] && Math.abs(g[i] - bg) <= TH) { seen[i] = true; q.add(i); }
        while (!q.isEmpty()) {
            int i = q.poll(), xx = i % N, yy = i / N;
            int[] nb = {xx > 0 ? i - 1 : -1, xx < N - 1 ? i + 1 : -1, yy > 0 ? i - N : -1, yy < N - 1 ? i + N : -1};
            for (int j : nb) if (j >= 0 && !seen[j] && !ign[j] && Math.abs(g[j] - bg) <= TH) { seen[j] = true; q.add(j); }
        }
        float[] f = new float[N * N];
        for (int i = 0; i < N * N; i++) f[i] = ign[i] ? Float.NaN : seen[i] ? -1 : g[i];
        return f;
    }

    static float dist(float[] a, float[] b) {
        float d = 0;
        for (int i = 0; i < a.length; i++) {
            if (Float.isNaN(a[i]) || Float.isNaN(b[i])) continue;
            boolean pa = a[i] >= 0, pb = b[i] >= 0;
            if (pa != pb) d += 120; else if (pa) d += Math.abs(a[i] - b[i]);
        }
        return d;
    }

    synchronized char classify(float[] f) {
        int cnt = 0, vis = 0; for (float v : f) { if (v >= 0) cnt++; if (!Float.isNaN(v)) vis++; }
        if (cnt < vis * 0.03f) return '.';
        float best = Float.MAX_VALUE; char lb = '.';
        for (int i = 0; i < feats.size(); i++) { float d = dist(f, feats.get(i)); if (d < best) { best = d; lb = labels.charAt(i); } }
        return lb;
    }

    static int[] screenSq(int fi, int ri, int L, int T, int S, boolean wb) {
        int col = wb ? fi : 7 - fi, row = wb ? 7 - ri : ri;
        return new int[]{L + col * S / 8, T + row * S / 8};
    }

    static char startPiece(int fi, int ri) {
        String back = "RNBQKBNR";
        if (ri == 0) return back.charAt(fi);
        if (ri == 1) return 'P';
        if (ri == 6) return 'p';
        if (ri == 7) return Character.toLowerCase(back.charAt(fi));
        return '.';
    }

    void calibrate(Bitmap bm, int L, int T, int S, boolean wb) {
        ArrayList<float[]> nf = new ArrayList<>(); StringBuilder nl = new StringBuilder();
        for (int ri = 0; ri < 8; ri++) for (int fi = 0; fi < 8; fi++) {
            int[] p = screenSq(fi, ri, L, T, S, wb);
            nf.add(feat(bm, p[0], p[1], S / 8)); nl.append(startPiece(fi, ri));
        }
        synchronized (this) { feats = nf; labels = nl; }
        try (ObjectOutputStream o = new ObjectOutputStream(new FileOutputStream(file))) {
            o.writeObject(feats); o.writeObject(labels.toString());
        } catch (Exception ignored) { }
    }

    String fen(Bitmap bm, int L, int T, int S, boolean wb, boolean whiteToMove, Bitmap mask) {
        char[][] b = new char[8][8];
        for (int ri = 0; ri < 8; ri++) for (int fi = 0; fi < 8; fi++) {
            int[] p = screenSq(fi, ri, L, T, S, wb);
            b[ri][fi] = classify(feat(bm, p[0], p[1], S / 8, mask, L, T));
        }
        StringBuilder sb = new StringBuilder();
        for (int ri = 7; ri >= 0; ri--) {
            int e = 0;
            for (int fi = 0; fi < 8; fi++) {
                if (b[ri][fi] == '.') e++; else { if (e > 0) sb.append(e); e = 0; sb.append(b[ri][fi]); }
            }
            if (e > 0) sb.append(e);
            if (ri > 0) sb.append('/');
        }
        String c = "";
        if (b[0][4] == 'K' && b[0][7] == 'R') c += "K";
        if (b[0][4] == 'K' && b[0][0] == 'R') c += "Q";
        if (b[7][4] == 'k' && b[7][7] == 'r') c += "k";
        if (b[7][4] == 'k' && b[7][0] == 'r') c += "q";
        return sb + (whiteToMove ? " w " : " b ") + (c.isEmpty() ? "-" : c) + " - 0 1";
    }

    static boolean valid(String fen) {
        String board = fen.split(" ")[0]; String[] rk = board.split("/");
        int K = 0, k = 0;
        for (char ch : board.toCharArray()) { if (ch == 'K') K++; if (ch == 'k') k++; }
        return K == 1 && k == 1 && rk.length == 8 && !rk[0].matches(".*[pP].*") && !rk[7].matches(".*[pP].*");
    }
}
