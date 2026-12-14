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
    ArrowView arrow; LinearLayout panel; TextView out;
    volatile boolean alive = true; volatile String prev, shown; Engine engine; BoardReader reader; int W, H;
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
        new Thread(this::loop).start();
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
        out.setText("⇕ ziehen | Grundstellung → Kalib"); panel.addView(out);
        btn("Kalib").setOnClickListener(v -> run(true));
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
        arrow.set(null, null, 0, 0, 0, true, false); out.setText("…");
        h.postDelayed(() -> {
            Bitmap bm = grab();
            if (bm == null) { out.setText("Kein Bild"); return; }
            int[] c = cfg();
            if (!fits(bm, c)) { out.setText("Brett außerhalb Bild"); return; }
            reader.calibrate(bm, c[0], c[1], c[2], c[3] == 1);
            prev = null; shown = null;
            arrow.set(null, null, c[0], c[1], c[2], c[3] == 1, true); out.setText("Kalibriert ✓ – läuft automatisch");
        }, 400);
    }

    int[] cfg() {
        SharedPreferences sp = getSharedPreferences("cfg", 0);
        return new int[]{sp.getInt("left", 0), sp.getInt("top", 0), sp.getInt("size", W), sp.getBoolean("whiteBottom", true) ? 1 : 0};
    }

    static boolean fits(Bitmap bm, int[] c) {
        return c[2] >= 64 && c[0] >= 0 && c[1] >= 0 && c[0] + c[2] <= bm.getWidth() && c[1] + c[2] <= bm.getHeight();
    }

    /** Dauerschleife: bei jeder neuen (stabilen) Stellung besten Zug für Weiß UND Schwarz berechnen. */
    void loop() {
        while (alive) {
            try { Thread.sleep(600); } catch (InterruptedException e) { return; }
            try {
                if (!reader.ready()) continue;
                Bitmap bm = grab(); int[] c = cfg();
                if (bm == null || !fits(bm, c)) continue;
                boolean wb = c[3] == 1;
                String fen = reader.fen(bm, c[0], c[1], c[2], wb, true);
                if (!fen.equals(prev)) { prev = fen; continue; } // warten bis Stellung stabil
                if (fen.equals(shown)) continue;
                shown = fen;
                if (!BoardReader.valid(fen)) { h.post(() -> out.setText("Erkennung? " + fen.split(" ")[0])); continue; }
                String[] w = engine.best(fen, 900), b = engine.best(fen.replace(" w ", " b "), 900);
                if (!fen.equals(shown)) continue;
                h.post(() -> {
                    out.setText("Weiß: " + w[0] + " " + w[1] + "\nSchwarz: " + b[0] + " " + b[1]);
                    arrow.set(w[0], b[0], c[0], c[1], c[2], wb, false);
                });
            } catch (Exception ignored) { }
        }
    }

    @Override public void onDestroy() {
        alive = false;
        try { if (panel != null) wm.removeView(panel); if (arrow != null) wm.removeView(arrow); } catch (Exception ignored) { }
        if (vd != null) vd.release();
        MediaProjection m = mp; mp = null; if (m != null) m.stop();
        if (engine != null) engine.close();
        if (ht != null) ht.quitSafely();
        super.onDestroy();
    }
}
