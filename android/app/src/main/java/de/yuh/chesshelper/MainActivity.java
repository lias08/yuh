package de.yuh.chesshelper;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;

public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(40, 80, 40, 40);
        TextView info = new TextView(this);
        info.setText("Alles automatisch:\n• Brett wird selbst gefunden\n• Sobald eine Grundstellung sichtbar ist, lernt die App die Figuren (einmal pro Brett-Design)\n"
            + "• Bei jeder Änderung: grüner Pfeil = bester Zug Weiß, blauer Pfeil = bester Zug Schwarz\n\nNur zur Analyse / gegen Bots – nicht in gewerteten Online-Partien.");
        l.addView(info);
        Button go = new Button(this); go.setText("Overlay starten"); l.addView(go);
        go.setOnClickListener(v -> start());
        setContentView(l);
    }

    void start() {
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
