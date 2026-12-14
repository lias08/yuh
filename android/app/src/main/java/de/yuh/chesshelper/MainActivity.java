package de.yuh.chesshelper;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.widget.*;

public class MainActivity extends Activity {
    EditText eL, eT, eS; CheckBox cb;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences sp = getSharedPreferences("cfg", 0);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(40, 80, 40, 40);
        TextView info = new TextView(this);
        info.setText("1. Brett-Position in Pixeln eintragen (Bildschirm: " + dm.widthPixels + "x" + dm.heightPixels + ").\n"
            + "2. Overlay starten, Schach-App öffnen.\n3. Bei Grundstellung 'Kalib' drücken (Gitter zeigt Brett-Erkennung).\n"
             + "4. Danach läuft es automatisch: grüne Rahmen = bester Zug Weiß, blaue = Schwarz (dicker Rahmen = Zielfeld).\nNur zur Analyse / gegen Bots – nicht in gewerteten Online-Partien.");
        l.addView(info);
        eL = field(l, "Brett links (px)", sp.getInt("left", 0));
        eT = field(l, "Brett oben (px)", sp.getInt("top", (dm.heightPixels - dm.widthPixels) / 2));
        eS = field(l, "Brett Größe (px)", sp.getInt("size", dm.widthPixels));
        cb = new CheckBox(this); cb.setText("Weiß unten"); cb.setChecked(sp.getBoolean("whiteBottom", true)); l.addView(cb);
        Button go = new Button(this); go.setText("Overlay starten"); l.addView(go);
        go.setOnClickListener(v -> start());
        ScrollView sv = new ScrollView(this); sv.addView(l); setContentView(sv);
    }

    EditText field(LinearLayout l, String label, int val) {
        TextView t = new TextView(this); t.setText(label); l.addView(t);
        EditText e = new EditText(this); e.setInputType(InputType.TYPE_CLASS_NUMBER); e.setText(String.valueOf(val)); l.addView(e);
        return e;
    }

    int num(EditText e) { try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return 0; } }

    void save() {
        getSharedPreferences("cfg", 0).edit().putInt("left", num(eL)).putInt("top", num(eT)).putInt("size", num(eS))
            .putBoolean("whiteBottom", cb.isChecked()).apply();
    }

    @Override protected void onPause() { super.onPause(); save(); }

    void start() {
        save();
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Bitte 'Über anderen Apps anzeigen' erlauben, dann erneut starten", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(), 7);
    }

    @Override protected void onActivityResult(int rq, int rc, Intent d) {
        super.onActivityResult(rq, rc, d);
        if (rq == 7 && rc == RESULT_OK && d != null) {
            startForegroundService(new Intent(this, OverlayService.class).putExtra("code", rc).putExtra("data", d));
            moveTaskToBack(true);
        }
    }
}
