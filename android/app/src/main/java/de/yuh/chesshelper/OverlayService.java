package de.yuh.chesshelper;

import android.app.*;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import java.nio.ByteBuffer;

public class OverlayService extends Service {
    MediaProjection mp; ImageReader ir; VirtualDisplay vd; WindowManager wm; HandlerThread ht;
    Image last; final Object lock = new Object();
    ArrowView arrow; LinearLayout panel; TextView out; Button side;
    boolean whiteToMove = true; Engine engine; BoardReader reader; int W, H;
    final Handler h = new Handler(Looper.getMainLooper());

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("c", "Chess Helper", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "c").setContentTitle("Chess Helper aktiv")
            .setSmallIcon(android.R.drawable.ic_menu_view).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(1, n);
        if (mp != null || i == null) return START_NOT_STICKY;

        Intent data = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra("data", Intent.class) : i.getParcelableExtra("data");
        mp = getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra("code", 0), data);
        if (mp == null) { stopSelf(); return START_NOT_STICKY; }
        mp.registerCallback(new MediaProjection.Callback() { @Override public void onStop() { stopSelf(); } }, h);

        wm = getSystemService(WindowManager.class);
        DisplayMetrics dm = new DisplayMetrics(); wm.getDefaultDisplay().getRealMetrics(dm);
        W = dm.widthPixels; H = dm.heightPixels;
        ht = new HandlerThread("img"); ht.start();
        ir = ImageReader.newInstance(W, H, PixelFormat.RGBA_8888, 3);
        ir.setOnImageAvailableListener(r -> {
            synchronized (lock) {
                try { Image img = r.acquireLatestImage(); if (img != null) { if (last != null) last.close(); last = img; } }
                catch (Exception ignored) { }
            }
        }, new Handler(ht.getLooper()));
        vd = mp.createVirtualDisplay("cap", W, H, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir.getSurface(), null, null);

        engine = new Engine(getApplicationInfo().nativeLibraryDir + "/libstockfish.so");
        reader = new BoardReader(this);
        buildUi();
        return START_NOT_STICKY;
    }

    Button btn(String t) { Button b = new Button(this); b.setText(t); b.setAllCaps(false); panel.addView(b); return b; }

    void buildUi() {
        arrow = new ArrowView(this);
        WindowManager.LayoutParams ap = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        ap.alpha = 0.8f; // nötig, damit Touches durchgehen (Android 12+)
        wm.addView(arrow, ap);

        panel = new LinearLayout(this); panel.setBackgroundColor(0xDD222222); panel.setPadding(8, 8, 8, 8);
        out = new TextView(this); out.setTextColor(Color.WHITE); out.setTextSize(16); out.setPadding(16, 0, 16, 0);
        out.setText("⇕ ziehen"); panel.addView(out);
        btn("Kalib").setOnClickListener(v -> run(true));
        side = btn("Weiß");
        side.setOnClickListener(v -> { whiteToMove = !whiteToMove; side.setText(whiteToMove ? "Weiß" : "Schwarz"); });
        btn("Zug").setOnClickListener(v -> run(false));
        btn("X").setOnClickListener(v -> stopSelf());

        final WindowManager.LayoutParams pp = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        pp.gravity = Gravity.TOP | Gravity.LEFT; pp.y = H * 3 / 4;
        out.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy; int px, py;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { sx = e.getRawX(); sy = e.getRawY(); px = pp.x; py = pp.y; }
                else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    pp.x = px + (int) (e.getRawX() - sx); pp.y = py + (int) (e.getRawY() - sy); wm.updateViewLayout(panel, pp);
                }
                return true;
            }
        });
        wm.addView(panel, pp);
    }

    Bitmap grab() {
        synchronized (lock) {
            if (last == null) return null;
            Image.Plane p = last.getPlanes()[0]; ByteBuffer b = p.getBuffer();
            int w = last.getWidth(), hh = last.getHeight(), ps = p.getPixelStride(), rs = p.getRowStride();
            int[] px = new int[w * hh];
            for (int y = 0; y < hh; y++) for (int x = 0; x < w; x++) {
                int o = y * rs + x * ps;
                px[y * w + x] = 0xFF000000 | (b.get(o) & 255) << 16 | (b.get(o + 1) & 255) << 8 | (b.get(o + 2) & 255);
            }
            return Bitmap.createBitmap(px, w, hh, Bitmap.Config.ARGB_8888);
        }
    }

    void run(boolean calib) {
        arrow.set(null, 0, 0, 0, false); out.setText("…");
        h.postDelayed(() -> {
            Bitmap bm = grab();
            if (bm == null) { out.setText("Kein Bild"); return; }
            SharedPreferences sp = getSharedPreferences("cfg", 0);
            int L = sp.getInt("left", 0), T = sp.getInt("top", 0), S = sp.getInt("size", W);
            boolean wb = sp.getBoolean("whiteBottom", true);
            if (S < 64 || L < 0 || T < 0 || L + S > bm.getWidth() || T + S > bm.getHeight()) { out.setText("Brett außerhalb Bild"); return; }
            if (calib) { reader.calibrate(bm, L, T, S, wb); arrow.set(null, L, T, S, true); out.setText("Kalibriert ✓"); return; }
            if (!reader.ready()) { out.setText("Erst kalibrieren (Grundstellung)"); return; }
            String fen = reader.fen(bm, L, T, S, wb, whiteToMove);
            if (!BoardReader.valid(fen)) { out.setText("Erkennung? " + fen.split(" ")[0]); arrow.set(null, L, T, S, true); return; }
            out.setText("rechnet…");
            new Thread(() -> { String[] r = engine.best(fen, 1500); h.post(() -> show(r, L, T, S, wb)); }).start();
        }, 400);
    }

    float[] pt(int f, int rk, int L, int T, int S, boolean wb) {
        int col = wb ? f : 7 - f, row = wb ? 7 - rk : rk;
        return new float[]{L + (col + .5f) * S / 8f, T + (row + .5f) * S / 8f};
    }

    void show(String[] r, int L, int T, int S, boolean wb) {
        String m = r[0];
        if (m.length() < 4 || m.startsWith("ERR") || m.startsWith("(")) { out.setText(m + " " + r[1]); return; }
        out.setText(m + "  " + r[1]);
        float[] a = pt(m.charAt(0) - 'a', m.charAt(1) - '1', L, T, S, wb), b = pt(m.charAt(2) - 'a', m.charAt(3) - '1', L, T, S, wb);
        arrow.set(new float[]{a[0], a[1], b[0], b[1]}, L, T, S, false);
    }

    @Override public void onDestroy() {
        try { if (panel != null) wm.removeView(panel); if (arrow != null) wm.removeView(arrow); } catch (Exception ignored) { }
        if (vd != null) vd.release();
        MediaProjection m = mp; mp = null; if (m != null) m.stop();
        if (engine != null) engine.close();
        if (ht != null) ht.quitSafely();
        super.onDestroy();
    }
}
