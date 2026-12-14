package de.yuh.chesshelper;

import android.content.Context;
import android.graphics.Bitmap;
import java.io.*;
import java.util.*;

/** Figurenerkennung per Template-Matching. Templates werden automatisch gelernt, sobald eine Grundstellung sichtbar ist. */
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

    synchronized boolean ready() { return !feats.isEmpty(); }

    static boolean border(int i) { int x = i % N, y = i / N; return x == 0 || y == 0 || x == N - 1 || y == N - 1; }

    /** Feature: Graustufen der Figurpixel, Hintergrund = -1, von Pfeilen verdeckt = NaN. */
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
            g[i] = BoardFinder.gray(px[i]);
            if (border(i) && !ign[i]) ring[k++] = g[i];
        }
        float[] f = new float[N * N];
        if (k == 0) { Arrays.fill(f, Float.NaN); return f; }
        Arrays.sort(ring, 0, k); float bg = ring[k / 2];
        boolean[] seen = new boolean[N * N]; ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int i = 0; i < N * N; i++) if (border(i) && !ign[i] && Math.abs(g[i] - bg) <= TH) { seen[i] = true; q.add(i); }
        while (!q.isEmpty()) {
            int i = q.poll(), xx = i % N, yy = i / N;
            int[] nb = {xx > 0 ? i - 1 : -1, xx < N - 1 ? i + 1 : -1, yy > 0 ? i - N : -1, yy < N - 1 ? i + N : -1};
            for (int j : nb) if (j >= 0 && !seen[j] && !ign[j] && Math.abs(g[j] - bg) <= TH) { seen[j] = true; q.add(j); }
        }
        for (int i = 0; i < N * N; i++) f[i] = ign[i] ? Float.NaN : seen[i] ? -1 : g[i];
        return f;
    }

    /** Features aller 64 Felder in Bildschirm-Reihenfolge (Zeile*8+Spalte, oben links = 0). */
    static float[][] all(Bitmap bm, int L, int T, int S, Bitmap mask) {
        float[][] f = new float[64][];
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) f[r * 8 + c] = feat(bm, L + c * S / 8, T + r * S / 8, S / 8, mask, L, T);
        return f;
    }

    static boolean occ(float[] f) {
        int cnt = 0, vis = 0; for (float v : f) { if (v >= 0) cnt++; if (!Float.isNaN(v)) vis++; }
        return vis > 0 && cnt >= vis * 0.03f;
    }

    static boolean isStart(float[][] f) {
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) if (occ(f[r * 8 + c]) != (r < 2 || r > 5)) return false;
        return true;
    }

    static float pieceMean(float[][] f, int r0, int r1) {
        float s = 0; int n = 0;
        for (int r = r0; r <= r1; r++) for (int c = 0; c < 8; c++) for (float v : f[r * 8 + c]) if (v >= 0) { s += v; n++; }
        return n == 0 ? 0 : s / n;
    }

    static boolean whiteBottomAtStart(float[][] f) { return pieceMean(f, 6, 7) > pieceMean(f, 0, 1); }

    static char startPiece(int fi, int ri) {
        String back = "RNBQKBNR";
        if (ri == 0) return back.charAt(fi);
        if (ri == 1) return 'P';
        if (ri == 6) return 'p';
        if (ri == 7) return Character.toLowerCase(back.charAt(fi));
        return '.';
    }

    void learn(float[][] f, boolean wb) {
        ArrayList<float[]> nf = new ArrayList<>(); StringBuilder nl = new StringBuilder();
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
            int ri = wb ? 7 - r : r, fi = wb ? c : 7 - c;
            nf.add(f[r * 8 + c]); nl.append(startPiece(fi, ri));
        }
        synchronized (this) { feats = nf; labels = nl; }
        try (ObjectOutputStream o = new ObjectOutputStream(new FileOutputStream(file))) {
            o.writeObject(nf); o.writeObject(nl.toString());
        } catch (Exception ignored) { }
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
        if (!occ(f)) return '.';
        float best = Float.MAX_VALUE; char lb = '.';
        for (int i = 0; i < feats.size(); i++) { float d = dist(f, feats.get(i)); if (d < best) { best = d; lb = labels.charAt(i); } }
        return lb;
    }

    char[] classifyAll(float[][] f) { char[] s = new char[64]; for (int i = 0; i < 64; i++) s[i] = classify(f[i]); return s; }

    /** Orientierung aus der Stellung: weiße Figuren stehen im Schnitt weiter unten, wenn Weiß unten spielt. */
    static boolean whiteBottom(char[] sc, boolean fallback) {
        float wr = 0, br = 0; int wn = 0, bn = 0;
        for (int i = 0; i < 64; i++) {
            char ch = sc[i]; if (ch == '.') continue;
            if (Character.isUpperCase(ch)) { wr += i / 8; wn++; } else { br += i / 8; bn++; }
        }
        if (wn == 0 || bn == 0) return fallback;
        float d = wr / wn - br / bn;
        return d > 1 || (d >= -1 && fallback);
    }

    static String fen(char[] sc, boolean wb, boolean whiteToMove) {
        char[][] b = new char[8][8];
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) b[wb ? 7 - r : r][wb ? c : 7 - c] = sc[r * 8 + c];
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
