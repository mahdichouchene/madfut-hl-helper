package com.mahdi.hlhelper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.WindowManager;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.mahdi.hlhelper.core.Engine;
import com.mahdi.hlhelper.core.OcrEl;
import com.mahdi.hlhelper.core.ScreenParser;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Captures the screen, reads it, and shows the odds in the overlay. */
public class CaptureService extends Service {

    static final String EXTRA_CODE = "code", EXTRA_DATA = "data";
    static final String LEARNED_FILE = "learned.tsv";
    private static final String TAG = "HLHelper";
    private static final long PERIOD_MS = 120;

    static volatile boolean running;
    static volatile String lastInfo;

    private HandlerThread thread;
    private Handler work;
    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private TextRecognizer ocr;
    private Overlay overlay;
    private final Engine engine = new Engine();
    private final ScreenParser parser = new ScreenParser();
    private int width, height;
    private boolean ready;
    private Engine.Odds lastOdds;
    private volatile boolean details;
    private volatile boolean saveNext;
    private int[] pixels;
    private String lastShown;
    private long lastSeen;
    private String learnedNote = "";

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || projection != null) return START_NOT_STICKY;
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);

        int code = intent.getIntExtra(EXTRA_CODE, 0);
        Intent data = intent.getParcelableExtra(EXTRA_DATA);
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        projection = mpm.getMediaProjection(code, data);
        if (projection == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        thread = new HandlerThread("hl-work");
        thread.start();
        work = new Handler(thread.getLooper());

        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() {
                main.post(CaptureService.this::stopSelf);
            }
        }, main);

        WindowManager wm = getSystemService(WindowManager.class);
        Rect b = wm.getMaximumWindowMetrics().getBounds();
        width = b.width();
        height = b.height();
        int dpi = getResources().getDisplayMetrics().densityDpi;
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        display = projection.createVirtualDisplay("hl-helper", width, height, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, work);

        try {
            Debug.BuildConfigInfo.VERSION = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        overlay = new Overlay(this, () -> {
            details = !details;
            work.post(this::redraw);
        }, () -> {
            saveNext = true;
            show("Saving debug picture…", 0xFF3498DB);
        });
        overlay.show();
        overlay.set("HL Helper: loading card database…", 0xFF9B59FF);
        running = true;

        work.post(this::loadData);
        work.postDelayed(this::tick, 800);
        return START_NOT_STICKY;
    }

    private void loadData() {
        try {
            engine.loadCards(asset("cards.tsv"));
            engine.loadNames(asset("nations.tsv"), true);
            engine.loadNames(asset("clubs.tsv"), false);
            engine.loadRefs(asset("refs.tsv"));
            try {
                engine.loadTypeNames(asset("types.tsv"));
            } catch (Exception ignored) {
            }
            try {
                engine.loadLeagueNames(asset("leagues.tsv"));
            } catch (Exception ignored) {
            }
            try {
                engine.loadTypeNames(asset("extra_types.tsv"));
            } catch (Exception ignored) {
            }
            engine.loadCards(asset("extra_cards.tsv"));     // cards added by hand (MADFUT-only cards)
            engine.loadLearned(asset("preset_types.tsv"));  // card-type icons set up in advance
        } catch (Exception e) {
            Log.e(TAG, "assets", e);
        }
        File f = new File(getFilesDir(), LEARNED_FILE);
        if (f.exists()) {
            try (Reader r = new FileReader(f)) {
                engine.loadLearned(r);
            } catch (Exception e) {
                Log.e(TAG, "learned", e);
            }
        }
        ready = true;
        lastInfo = "Database: " + engine.baseCount() + " cards, " + engine.refCount()
                + " flags/badges. Learned specials: " + engine.customCount();
        show("HL Helper ready ✔\n" + engine.baseCount() + " cards · " + engine.customCount()
                + " specials learned\nOpen Higher or Lower", 0xFF9B59FF);
    }

    private Reader asset(String name) throws java.io.IOException {
        return new InputStreamReader(getAssets().open(name), StandardCharsets.UTF_8);
    }

    private void tick() {
        if (!running) return;
        try {
            if (ready) process();
        } catch (Throwable t) {
            Log.e(TAG, "tick", t);
        }
        if (running) work.postDelayed(this::tick, PERIOD_MS);
    }

    private void process() throws Exception {
        Image img = reader.acquireLatestImage();
        if (img == null) return;
        Bitmap bmp;
        try {
            Image.Plane plane = img.getPlanes()[0];
            ByteBuffer buf = plane.getBuffer();
            int pixelStride = plane.getPixelStride(), rowStride = plane.getRowStride();
            int bw = rowStride / pixelStride;
            Bitmap full = Bitmap.createBitmap(bw, img.getHeight(), Bitmap.Config.ARGB_8888);
            full.copyPixelsFromBuffer(buf);
            bmp = bw == img.getWidth() ? full : Bitmap.createBitmap(full, 0, 0, img.getWidth(), img.getHeight());
        } finally {
            img.close();
        }
        int w = bmp.getWidth(), h = bmp.getHeight();

        // read only the band with the card, the hints and the question: much faster than the whole screen
        int y0 = Math.round(h * 0.33f), y1 = Math.round(h * 0.72f);
        Bitmap band = Bitmap.createBitmap(bmp, 0, y0, w, y1 - y0);
        Text text = Tasks.await(ocr.process(InputImage.fromBitmap(band, 0)));
        band.recycle();
        List<OcrEl> lines = new ArrayList<>(), words = new ArrayList<>();
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect r = line.getBoundingBox();
                if (r != null) lines.add(new OcrEl(line.getText(), r.left, r.top + y0, r.right, r.bottom + y0));
                for (Text.Element el : line.getElements()) {
                    Rect er = el.getBoundingBox();
                    if (er != null) words.add(new OcrEl(el.getText(), er.left, er.top + y0, er.right, er.bottom + y0));
                }
            }
        }
        if (pixels == null || pixels.length != w * h) pixels = new int[w * h];
        int[] px = pixels;
        bmp.getPixels(px, 0, w, 0, 0, w, h);

        ScreenParser.Read read = parser.parse(w, h, px, lines, words);
        if (read.kind == ScreenParser.Kind.QUESTION) {
            lastOdds = engine.question(read);
            lastSeen = System.currentTimeMillis();
            redraw();
        }
        if (saveNext) {
            saveNext = false;
            String file = Debug.save(this, bmp, Debug.describe(engine, read,
                    read.kind == ScreenParser.Kind.QUESTION ? lastOdds : null, words));
            show(file == null ? "Could not save debug picture" : "Saved: Pictures/HLHelper/" + file
                    + "\nSend it to Claude", 0xFF3498DB);
            bmp.recycle();
            return;
        }
        bmp.recycle();
        if (read.kind == ScreenParser.Kind.REVEAL) {
            String note = engine.reveal(read);
            if (note != null) {
                learnedNote = "learned: " + note;
                saveLearned();
                lastInfo = "Learned specials: " + engine.customCount() + ", card types: " + engine.typeCount();
                show((read.correct ? "✔ CORRECT\n" : "✘ WRONG\n") + learnedNote, read.correct ? 0xFF2ECC71 : 0xFFE74C3C);
            }
            lastSeen = System.currentTimeMillis();
        } else if (lastOdds != null && System.currentTimeMillis() - lastSeen > 4000) {
            lastOdds = null;
            show("HL Helper: waiting for a question…", 0xFF9B59FF);
        }
    }

    private void redraw() {
        Engine.Odds o = lastOdds;
        if (o == null) return;
        String s = engine.format(o, details);
        int color;
        if (o.n == 0) color = 0xFF9B59FF;
        else {
            float p = Math.max(o.hi, o.lo) / (float) o.n;
            color = p >= 0.75f ? 0xFF2ECC71 : p >= 0.6f ? 0xFFF1C40F : 0xFFE67E22;
        }
        show(s, color);
    }

    private void saveLearned() {
        if (!engine.dirty) return;
        File tmp = new File(getFilesDir(), LEARNED_FILE + ".tmp");
        try (FileWriter fw = new FileWriter(tmp)) {
            engine.saveLearned(fw);
        } catch (Exception e) {
            Log.e(TAG, "save", e);
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(new File(getFilesDir(), LEARNED_FILE));
    }

    private void show(String s, int color) {
        String key = color + s;
        if (key.equals(lastShown)) return;
        lastShown = key;
        main.post(() -> {
            if (overlay != null) overlay.set(s, color);
        });
    }

    private Notification notification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel("hl", "HL Helper", NotificationManager.IMPORTANCE_LOW);
        nm.createNotificationChannel(ch);
        return new Notification.Builder(this, "hl")
                .setContentTitle("HL Helper is reading the screen")
                .setContentText("Open the app to stop it")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        running = false;
        if (work != null) {
            work.post(this::saveLearned);
        }
        if (overlay != null) overlay.remove();
        overlay = null;
        if (display != null) display.release();
        if (projection != null) projection.stop();
        if (thread != null) thread.quitSafely();
        if (ocr != null) ocr.close();
        super.onDestroy();
    }
}
