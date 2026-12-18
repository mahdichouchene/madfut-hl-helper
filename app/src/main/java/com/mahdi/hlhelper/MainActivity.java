package com.mahdi.hlhelper;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

public class MainActivity extends Activity {

    private static final int REQ_CAPTURE = 1;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = dp(20);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad * 2, pad, pad);

        TextView title = new TextView(this);
        title.setText("MADFUT Higher or Lower helper");
        title.setTextSize(22);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(15);
        status.setPadding(0, dp(12), 0, dp(12));
        root.addView(status);

        root.addView(button("1. Allow \"display over other apps\"", v -> {
            if (Settings.canDrawOverlays(this)) {
                toast("Already allowed");
            } else {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            }
        }));
        root.addView(button("2. Start helper", v -> start()));
        root.addView(button("Stop helper", v -> {
            stopService(new Intent(this, CaptureService.class));
            refresh();
        }));
        root.addView(button("Reset learned cards", v -> {
            stopService(new Intent(this, CaptureService.class));
            boolean ok = new File(getFilesDir(), CaptureService.LEARNED_FILE).delete();
            toast(ok ? "Learned data deleted" : "Nothing to delete");
            refresh();
        }));

        TextView help = new TextView(this);
        help.setPadding(0, dp(16), 0, 0);
        help.setText("How to use:\n"
                + "• Tap Start, then choose to share the ENTIRE screen (or the MADFUT app).\n"
                + "• Open MADFUT → Higher or Lower. A box appears at the top with the odds.\n"
                + "• Tap the box to see the matching cards; drag it to move it.\n"
                + "• Long-press the box to save a debug picture (Pictures/HLHelper) to send to Claude.\n"
                + "• Every revealed card is learned, so special cards get added as you play.\n"
                + "• The helper only reads the screen. It never taps anything.");
        root.addView(help);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        File learned = new File(getFilesDir(), CaptureService.LEARNED_FILE);
        status.setText("Overlay permission: " + (Settings.canDrawOverlays(this) ? "allowed ✔" : "NOT allowed ✘")
                + "\nHelper running: " + (CaptureService.running ? "yes" : "no")
                + "\nLearned data: " + (learned.exists() ? (learned.length() / 1024) + " KB" : "none yet")
                + (CaptureService.lastInfo == null ? "" : "\n" + CaptureService.lastInfo));
    }

    private void start() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Do step 1 first");
            return;
        }
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) {
            toast("Screen capture was not allowed");
            return;
        }
        Intent svc = new Intent(this, CaptureService.class);
        svc.putExtra(CaptureService.EXTRA_CODE, resultCode);
        svc.putExtra(CaptureService.EXTRA_DATA, data);
        startForegroundService(svc);
        toast("Helper started – open MADFUT");
        status.postDelayed(this::refresh, 1500);
    }

    private Button button(String text, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        return b;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
