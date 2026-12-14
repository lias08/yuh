package de.yuh.chesshelper;

import android.app.*;
import android.content.Intent;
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
    volatile boolean alive = true; volatile String prev, shown; Engine ew, eb; BoardReader reader; int W, H;
    int[] board; boolean wb = true, startSeen; long lastFind; ByteBuffer full;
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

        String sf = getApplicationInfo().nativeLibraryDir + "/libstockfish.so"; ew = new Engine(sf); eb = new Engine(sf);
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
        out.setText("⇕"); panel.addView(out);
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
            if (full == null || full.capacity() < rs * hh) full = ByteBuffer.allocateDirect(rs * hh);
            full.clear(); b.rewind(); full.put(b); full.rewind();
            Bitmap bm = Bitmap.createBitmap(rs / ps, hh, Bitmap.Config.ARGB_8888); bm.copyPixelsFromBuffer(full);
            return w == rs / ps ? bm : Bitmap.createBitmap(bm, 0, 0, w, hh);
        }
    }

    void status(String t) { h.post(() -> out.setText(t)); }

    void loop() {
        while (alive) {
            try { Thread.sleep(120); } catch (InterruptedException e) { return; }
            try { step(); } catch (Exception ignored) { }
        }
    }

    /** Ein Durchlauf: Brett finden, ggf. automatisch kalibrieren, Stellung lesen, bei Änderung neu rechnen. */
    void step() throws Exception {
        Bitmap bm = grab(); if (bm == null) return;
        long now = SystemClock.uptimeMillis();
        if (board == null || now - lastFind > 3000) {
            lastFind = now;
            int[] b = BoardFinder.find(bm);
            if (b == null) { if (board != null) { board = null; arrow.clearAll(); } status("Kein Brett"); return; }
            if (board == null || Math.abs(b[0] - board[0]) + Math.abs(b[1] - board[1]) + Math.abs(b[2] - board[2]) > 8) {
                board = b; prev = shown = null; arrow.clearAll(); return;
            }
        }
        int L = board[0], T = board[1], S = board[2];
        if (L + S > bm.getWidth() || T + S > bm.getHeight()) { board = null; return; }
        Bitmap mask = arrow.mask(L, T, S);
        float[][] f = BoardReader.all(bm, L, T, S, mask);
        if (BoardReader.isStart(f)) {
            if (!startSeen) {
                if (mask != null) { arrow.clearAll(); return; } // ohne Pfeile neu aufnehmen
                wb = BoardReader.whiteBottomAtStart(f); reader.learn(f, wb); startSeen = true; prev = shown = null;
            }
        } else startSeen = false;
        if (!reader.ready()) { status("Grundstellung zeigen"); return; }
        char[] sc = reader.classifyAll(f);
        wb = BoardReader.whiteBottom(sc, wb);
        String key = new String(sc) + wb;
        if (!key.equals(prev)) { prev = key; return; } // erst rechnen, wenn Bild stabil
        if (key.equals(shown)) return;
        shown = key;
        String fen = BoardReader.fen(sc, wb, true);
        if (!BoardReader.valid(fen)) { status("?"); arrow.clearAll(); return; }
        String fenB = fen.replace(" w ", " b ");
        String[][] r = new String[2][];
        Thread t = new Thread(() -> r[1] = eb.best(fenB, 600)); t.start();
        r[0] = ew.best(fen, 600); t.join();
        if (!key.equals(shown)) return;
        arrow.set(r[0][0], r[1][0], L, T, S, wb, false);
        status("⇕");
    }

    @Override public void onDestroy() {
        alive = false;
        try { if (panel != null) wm.removeView(panel); if (arrow != null) wm.removeView(arrow); } catch (Exception ignored) { }
        if (vd != null) vd.release();
        MediaProjection m = mp; mp = null; if (m != null) m.stop();
        if (ew != null) ew.close(); if (eb != null) eb.close();
        if (ht != null) ht.quitSafely();
        super.onDestroy();
    }
}
