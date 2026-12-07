package com.autoanswer.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.view.ContextThemeWrapper;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityWindowInfo;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import java.net.URLEncoder;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AutoAnswerService extends AccessibilityService {

    /** Dibaca layar pengaturan untuk menampilkan status layanan. */
    public static volatile boolean running = false;

    private static final int MODE_MANUAL = 0; // AI hanya menampilkan jawaban
    private static final int MODE_CLICK = 1;  // AI scan lalu klik jawaban 1x

    private static final int K_OK = 0, K_WARN = 1, K_ERR = 2, K_NEUTRAL = 3;

    private static final int C_BLUE = 0xFF488BFF;
    private static final int C_YELLOW = 0xFFFFD844;
    private static final int C_PURPLE = 0xFF8B5CF6;
    private static final int C_GREEN = 0xFF22C55E;
    private static final int C_ORANGE = 0xFFF59E0B;
    private static final int C_RED = 0xFFEF4444;
    private static final int C_ACCENT = 0xFF6D7CFF;
    // Palet popup: diatur applyTheme() mengikuti tema aplikasi (cfg/theme_dark; kalau belum dipilih ikut sistem)
    private static int C_PANEL = 0xFF050506;   // isi popup
    private static int C_TEXT = 0xFFF5F6FA;
    private static int C_MUTED = 0xFF8E93A6;
    private static int C_CARD = 0xFF17181D;
    private static int C_BORDER = 0x1FFFFFFF;
    private static int C_MENU = 0xF51A1C25;
    private static int C_SHELL = 0xFF3A3A3D;   // bingkai jendela popup
    private static int C_HANDLE = 0xFF8A8A90;  // pegangan di atas popup
    private static int C_CHIP = 0x22FFFFFF;    // tombol kecil / tab tidak aktif
    private static int C_KEY = 0xFF202228, C_KEYFG = 0xFFC7CBD9, C_KEYOP = 0xFF262B4D, C_KEYOPFG = 0xFFB4BEFF;
    private static int C_KEYC = 0xFF3A2226, C_KEYCFG = 0xFFFCA5A5;
    private static boolean C_DARK = true;
    private static final int C_ON = 0xFFFFFFFF; // teks di atas warna solid (biru, ungu, hijau)

    private void applyTheme() {
        boolean sys = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        C_DARK = getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("theme_dark", sys);
        if (C_DARK) {
            C_PANEL = 0xFF050506; C_TEXT = 0xFFF5F6FA; C_MUTED = 0xFF8E93A6; C_CARD = 0xFF17181D;
            C_BORDER = 0x1FFFFFFF; C_MENU = 0xF51A1C25; C_SHELL = 0xFF3A3A3D; C_HANDLE = 0xFF8A8A90; C_CHIP = 0x22FFFFFF;
            C_KEY = 0xFF202228; C_KEYFG = 0xFFC7CBD9; C_KEYOP = 0xFF262B4D; C_KEYOPFG = 0xFFB4BEFF;
            C_KEYC = 0xFF3A2226; C_KEYCFG = 0xFFFCA5A5;
        } else {
            C_PANEL = 0xFFFFFFFF; C_TEXT = 0xFF14161C; C_MUTED = 0xFF6B7280; C_CARD = 0xFFF1F3F7;
            C_BORDER = 0x1F000000; C_MENU = 0xF5FFFFFF; C_SHELL = 0xFFD6D8DF; C_HANDLE = 0xFF9AA0AB; C_CHIP = 0x14000000;
            C_KEY = 0xFFE9ECF2; C_KEYFG = 0xFF4B5160; C_KEYOP = 0xFFE0E4FF; C_KEYOPFG = 0xFF3B4BD6;
            C_KEYC = 0xFFFEE2E2; C_KEYCFG = 0xFFB91C1C;
        }
    }

    /** Tema berubah dari aplikasi: tutup semua popup supaya dibangun ulang dengan warna baru. */
    private void rebuildPopups() {
        closeMenu(false);
        closePanel(false);
        panel = null;
        panelScroll = null;
        closeScan();
        closeAiPop();
        closeCalculator();
    }

    /** Bingkai jendela popup (abu-abu gelap/terang) dengan pegangan kecil di tengah atas. */
    private class ShellDrawable extends android.graphics.drawable.Drawable {
        private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            RectF o = new RectF(b);
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(C_SHELL);
            c.drawRoundRect(o, dp(22), dp(22), pt);
            pt.setColor(C_HANDLE);
            float cx = o.centerX();
            c.drawRoundRect(new RectF(cx - dp(20), o.top + dp(8), cx + dp(20), o.top + dp(12)), dp(2), dp(2), pt);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Bungkus isi popup dengan bingkai jendela: bingkai di luar, strip pegangan di atas (bisa dipakai menarik),
     * lalu isi yang sudut-sudutnya membulat. fill = true kalau isi harus memenuhi tinggi jendela.
     */
    private LinearLayout wrapShell(LinearLayout outer, LinearLayout inner, View.OnTouchListener drag, boolean fill) {
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(4), 0, dp(4), dp(4));
        outer.setBackground(new ShellDrawable());
        View strip = new View(this);
        if (drag != null) strip.setOnTouchListener(drag);
        outer.addView(strip, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(20)));
        inner.setBackground(round(C_PANEL, 18));
        LinearLayout.LayoutParams ip = fill
                ? new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
                : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        outer.addView(inner, ip);
        return outer;
    }

    private void stylePill(TextView t, boolean active) {
        if (t == null) return;
        t.setBackground(round(active ? C_ACCENT : C_CHIP, 14));
        t.setTextColor(active ? C_ON : C_TEXT);
    }

    private static class Item {
        final AccessibilityNodeInfo node;
        final String label;
        final Rect rect;
        final boolean clickable;

        Item(AccessibilityNodeInfo node, String label, Rect rect, boolean clickable) {
            this.node = node;
            this.label = label;
            this.rect = rect;
            this.clickable = clickable;
        }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private WindowManager wm;
    private SharedPreferences sp;
    private SharedPreferences.OnSharedPreferenceChangeListener prefListener;

    // bubble
    private TextView bubble;
    private GradientDrawable bubbleBg;
    private CoverDrawable bubbleCover;   // foto sampul tombol (null = pakai ikon teks)
    private WindowManager.LayoutParams bubbleLp;
    private int bubbleSize;
    private int bubbleShape = 0;        // 0 lingkaran, 1 squircle, 2 kotak membulat, 3 kotak
    private String bubbleIcon = "AI";  // ikon tombol (teks / emoji)
    private String bubbleLabel = "AI"; // label yang sedang tampil (ikon atau status)
    private boolean menuBelow = true;
    private final java.util.ArrayList<View> menuItems = new java.util.ArrayList<View>();
    private int stateColor = C_BLUE;

    // panel
    private LinearLayout panel;
    private WindowManager.LayoutParams panelLp;
    private boolean panelAttached = false;
    private boolean panelOpen = false;
    private GradientDrawable panelDotBg;
    private TextView panelStatus, panelAnswer, panelReason;

    // menu mode (muncul saat tombol AI diketuk 1x): Manual / Auto Klik / Auto Loop
    private LinearLayout menu;
    private WindowManager.LayoutParams menuLp;
    private boolean menuAttached = false;

    // hotspot (area tak terlihat di posisi terakhir popup saat disembunyikan)
    private View hotspot;
    private WindowManager.LayoutParams hotLp;
    private int hotTaps = 0;
    private float hotX, hotY;

    // state
    private boolean busy = false;
    private boolean capturing = false;
    private boolean hidden = false;
    private boolean floatEnabled = true;
    private int mode = MODE_MANUAL;
    private int tapCount = 0;
    private boolean ocrMode = false;      // true = "Salin Teks": AI menyalin semua teks layar
    private String lastQuestion = "";      // tebakan teks soal (untuk tombol Google)
    private String curAnswer = "";         // jawaban yang sedang tampil di popup

    // ---------- Runnable bersama ----------

    private final Runnable tapRunnable = new Runnable() {
        @Override
        public void run() {
            int c = tapCount;
            tapCount = 0;
            if (c == 1) toggleMenu();
        }
    };

    private final Runnable hotRunnable = new Runnable() {
        @Override
        public void run() {
            hotTaps = 0;
            passThroughTap(hotX, hotY);
        }
    };

    private final Runnable restoreHot = new Runnable() {
        @Override
        public void run() {
            if (hotspot != null && hotLp != null) {
                hotLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                try {
                    wm.updateViewLayout(hotspot, hotLp);
                } catch (Exception ignored) {
                }
            }
        }
    };

    private boolean thinking = false;
    private long thinkStart = 0;
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!busy || !thinking) return;
            long sec = (System.currentTimeMillis() - thinkStart) / 1000;
            setStatus("AI berpikir... " + sec + " dtk");
            main.postDelayed(this, 500);
        }
    };

    private final Runnable resetState = new Runnable() {
        @Override
        public void run() {
            if (busy) return;
            setBubbleState("AI", C_BLUE);
            setStatus("Siap");
        }
    };

    private final Runnable pulse = new Runnable() {
        @Override
        public void run() {
            if (bubble == null) return;
            if (!busy) {
                bubble.setAlpha(1f);
                return;
            }
            float to = bubble.getAlpha() > 0.8f ? 0.5f : 1f;
            bubble.animate().alpha(to).setDuration(450).withEndAction(this).start();
        }
    };

    // ---------- Siklus hidup ----------

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        // Auth check: jangan jalankan jika belum login / diblacklist
        if (!AuthManager.isLoggedIn(this)) {
            running = false;
            android.widget.Toast.makeText(this, "Auto Answer: silakan login dulu di pengaturan", android.widget.Toast.LENGTH_LONG).show();
            // Masih set running false; service tetap hidup tapi tidak membuat bubble
            return;
        }
        running = true;
        applyTheme();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        sp = prefs();
        // Mulai cek remote berkala
        AuthManager.startPeriodicCheck(this);
        AuthManager.checkRemoteAsync(this, new AuthManager.CheckCallback() {
            @Override
            public void onResult(boolean allowed, String message) {
                if (!allowed) {
                    running = false;
                    tearDown();
                    android.widget.Toast.makeText(AutoAnswerService.this, message, android.widget.Toast.LENGTH_LONG).show();
                }
            }
        });
        loadBubbleStyle();
        mode = sp.getInt("mode", MODE_MANUAL);
        if (mode != MODE_MANUAL && mode != MODE_CLICK) mode = MODE_MANUAL;
        hidden = sp.getBoolean("hidden", false);
        floatEnabled = sp.getBoolean("float_enabled", true);

        prefListener = new SharedPreferences.OnSharedPreferenceChangeListener() {
            @Override
            public void onSharedPreferenceChanged(SharedPreferences s, String k) {
                if ("theme_dark".equals(k)) {
                    applyTheme();
                    rebuildPopups();
                } else if ("float_enabled".equals(k)) {
                    applyEnabled(s.getBoolean(k, true));
                } else if ("fb_size".equals(k) || "fb_shape".equals(k) || "fb_icon".equals(k)
                        || "fb_cover_v".equals(k)) {
                    applyBubbleStyle();
                } else if ("hidden".equals(k)) {
                    boolean h = s.getBoolean(k, false);
                    if (h != hidden && floatEnabled) {
                        if (h) hidePopup(); else showPopup();
                    }
                }
            }
        };
        sp.registerOnSharedPreferenceChangeListener(prefListener);

        if (floatEnabled) {
            createBubble();
            if (hidden) {
                bubble.setVisibility(View.GONE);
                showHotspot();
            }
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        running = false;
        if (sp != null && prefListener != null) sp.unregisterOnSharedPreferenceChangeListener(prefListener);
        tearDown();
        worker.shutdownNow();
        super.onDestroy();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("cfg", MODE_PRIVATE);
    }

    // ---------- Util ----------

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private int screenW() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int screenH() {
        return getResources().getDisplayMetrics().heightPixels;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private GradientDrawable gradient(int c1, int c2, int radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{c1, c2});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private int shade(int c, float f) {
        int r = Math.min(255, (int) (((c >> 16) & 0xFF) * f));
        int gr = Math.min(255, (int) (((c >> 8) & 0xFF) * f));
        int b = Math.min(255, (int) ((c & 0xFF) * f));
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private void toast(String msg) {
        if (hidden) return; // popup disembunyikan -> jangan ganggu layar
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void toastForce(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private void copyText(String t) {
        if (t == null || t.trim().length() == 0) {
            toastForce("Tidak ada teks untuk disalin");
            return;
        }
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Auto Answer", t));
            toastForce("Teks disalin");
        } catch (Throwable e) {
            toastForce("Gagal menyalin");
        }
    }

    private String apiKey() {
        // API key diambil dari admin panel (disinkronkan lewat AuthManager)
        return AuthManager.getGeminiKey(this);
    }

    private String groqKey() {
        return AuthManager.getGroqKey(this);
    }

    // ---------- Aktif/nonaktif dari aplikasi ----------

    private void applyEnabled(boolean en) {
        if (en == floatEnabled) return;
        floatEnabled = en;
        if (!en) {
            tearDown();
        } else {
            hidden = false;
            sp.edit().putBoolean("hidden", false).apply();
            createBubble();
        }
    }

    private void tearDown() {
        main.removeCallbacks(tapRunnable);
        main.removeCallbacks(hotRunnable);
        main.removeCallbacks(restoreHot);
        closeMenu(false);
        closePanel(false);
        closeScan();
        closeAiPop();
        closeCalculator();
        removeHotspot();
        if (bubble != null && wm != null) {
            try {
                wm.removeView(bubble);
            } catch (Exception ignored) {
            }
        }
        bubble = null;
        panel = null;
        menu = null;
        tapCount = 0;
    }

    // ---------- Tombol melayang ----------

    private void createBubble() {
        if (bubble != null) return;
        TextView tv = new TextView(this);
        tv.setText(bubbleIcon);
        tv.setTextSize(bubbleTextSize(bubbleIcon));
        tv.setTextColor(C_ON);
        tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setIncludeFontPadding(false);
        // gaya sesuai desain: warna biru solid + garis tepi hitam tebal
        bubbleBg = new GradientDrawable();
        bubbleBg.setColor(C_BLUE);
        bubbleBg.setStroke(dp(3), 0xFF000000);
        SettingsUi.applyBubbleShape(bubbleBg, bubbleShape, bubbleSize);
        tv.setBackground(bubbleBg);
        bubble = tv;
        applyBubbleBackground();

        bubbleLp = new WindowManager.LayoutParams(
                bubbleSize, bubbleSize,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        int sw = screenW();
        int sh = screenH();
        bubbleLp.x = Math.max(0, Math.min(sp.getInt("bx", sw - bubbleSize - dp(6)), sw - bubbleSize));
        bubbleLp.y = Math.max(0, Math.min(sp.getInt("by", sh / 3), sh - bubbleSize));

        tv.setOnTouchListener(new View.OnTouchListener() {
            int startX, startY;
            float downX, downY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = bubbleLp.x;
                        startY = bubbleLp.y;
                        downX = e.getRawX();
                        downY = e.getRawY();
                        moved = false;
                        v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).start();
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX;
                        float dy = e.getRawY() - downY;
                        if (!moved && (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6))) moved = true;
                        if (moved) {
                            bubbleLp.x = Math.max(0, Math.min(startX + (int) dx, screenW() - bubbleSize));
                            bubbleLp.y = Math.max(0, Math.min(startY + (int) dy, screenH() - bubbleSize));
                            try {
                                wm.updateViewLayout(v, bubbleLp);
                            } catch (Exception ignored) {
                            }
                            if (panelAttached) positionPanel();
                            if (menuAttached) positionMenu();
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        v.animate().scaleX(1f).scaleY(1f).setDuration(80).start();
                        if (moved) {
                            tapCount = 0;
                            main.removeCallbacks(tapRunnable);
                            snapToEdge();
                        } else {
                            onBubbleTap();
                        }
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().scaleX(1f).scaleY(1f).setDuration(80).start();
                        break;
                }
                return true;
            }
        });

        wm.addView(tv, bubbleLp);
        bubble = tv;
        setBubbleState("AI", C_BLUE);
    }

    // ---------- Gaya tombol (ikon / ukuran / bentuk) ----------

    private void loadBubbleStyle() {
        int sizeDp = Math.max(32, Math.min(96, sp.getInt("fb_size", 54)));
        bubbleSize = dp(sizeDp);
        bubbleShape = Math.max(0, Math.min(3, sp.getInt("fb_shape", 0)));
        String ic = sp.getString("fb_icon", "AI");
        bubbleIcon = (ic == null || ic.trim().length() == 0) ? "AI" : ic.trim();
    }

    private float bubbleTextSize(String label) {
        float sizeDp = bubbleSize / getResources().getDisplayMetrics().density;
        int n = label == null ? 1 : label.codePointCount(0, label.length());
        return Math.max(9f, sizeDp * (n > 2 ? 0.21f : 0.30f));
    }

    /** Terapkan perubahan ikon / ukuran / bentuk dari layar pengaturan secara langsung. */
    private void applyBubbleStyle() {
        loadBubbleStyle();
        if (bubble == null || bubbleLp == null) return;
        SettingsUi.applyBubbleShape(bubbleBg, bubbleShape, bubbleSize);
        applyBubbleBackground();
        bubbleLp.width = bubbleSize;
        bubbleLp.height = bubbleSize;
        bubbleLp.x = Math.max(0, Math.min(bubbleLp.x, screenW() - bubbleSize));
        bubbleLp.y = Math.max(0, Math.min(bubbleLp.y, screenH() - bubbleSize));
        try {
            wm.updateViewLayout(bubble, bubbleLp);
        } catch (Exception ignored) {
        }
        setBubbleState(bubbleLabel, stateColor);
        if (hotspot != null && hotLp != null) {
            hotLp.width = bubbleSize;
            hotLp.height = bubbleSize;
            hotLp.x = bubbleLp.x;
            hotLp.y = bubbleLp.y;
            try {
                wm.updateViewLayout(hotspot, hotLp);
            } catch (Exception ignored) {
            }
        }
        if (menuAttached) {
            closeMenu(false);
            openMenu();
        }
        if (panelAttached) positionPanel();
    }

    private void snapToEdge() {
        final int target = (bubbleLp.x + bubbleSize / 2 < screenW() / 2)
                ? dp(6) : screenW() - bubbleSize - dp(6);
        sp.edit().putInt("bx", target).putInt("by", bubbleLp.y).apply();
        ValueAnimator a = ValueAnimator.ofInt(bubbleLp.x, target);
        a.setDuration(180);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator va) {
                if (bubble == null) return;
                bubbleLp.x = (Integer) va.getAnimatedValue();
                try {
                    wm.updateViewLayout(bubble, bubbleLp);
                } catch (Exception ignored) {
                }
                if (panelAttached) positionPanel();
                            if (menuAttached) positionMenu();
            }
        });
        a.start();
    }

    /** 1x ketuk = tampilkan/tutup menu mode, 3x ketuk = sembunyikan tombol AI. */
    private void onBubbleTap() {
        tapCount++;
        main.removeCallbacks(tapRunnable);
        if (tapCount >= 3) {
            tapCount = 0;
            hidePopup();
            return;
        }
        main.postDelayed(tapRunnable, 300);
    }

    /** Pasang foto sampul (kalau ada) atau latar warna biasa pada tombol. */
    private void applyBubbleBackground() {
        if (bubble == null) return;
        android.graphics.Bitmap bmp = SettingsUi.loadCover(sp);
        if (bmp != null) {
            bubbleCover = new CoverDrawable(bmp, bubbleShape, stateColor, dp(3));
            bubble.setBackground(bubbleCover);
        } else {
            bubbleCover = null;
            bubble.setBackground(bubbleBg);
        }
    }

    private void setBubbleState(String label, int color) {
        stateColor = color;
        if ("AI".equals(label)) label = bubbleIcon; // keadaan siap -> pakai ikon pilihan pengguna
        bubbleLabel = label;
        if (bubble != null) {
            if (bubbleCover != null) {
                // dengan foto: saat siap tampilkan foto polos; saat bekerja tampilkan status di atas foto yang digelapkan
                boolean ready = label.equals(bubbleIcon);
                bubble.setText(ready ? "" : label);
                bubble.setTextSize(bubbleTextSize(label));
                bubbleCover.setRingColor(color);
                bubbleCover.setDim(ready ? 0 : 140);
            } else {
                bubble.setText(label);
                bubble.setTextSize(bubbleTextSize(label));
                bubbleBg.setColor(color);
            }
        }
        if (panelDotBg != null) panelDotBg.setColor(color);
    }

    private void setStatus(String s) {
        if (panelStatus != null) panelStatus.setText(s);
    }

    private void applyVisibility() {
        int v = hidden ? View.GONE : ((capturing || scanning) ? View.INVISIBLE : View.VISIBLE);
        if (bubble != null) bubble.setVisibility(v);
        if (panel != null && panelAttached) panel.setVisibility(v);
        if (menu != null && menuAttached) menu.setVisibility(v);
        if (calcWin != null && calcAttached) calcWin.setVisibility((capturing || scanning) ? View.INVISIBLE : View.VISIBLE);
    }

    // ---------- Sembunyikan / munculkan ----------

    private void hidePopup() {
        if (bubble == null) return;
        hidden = true;
        sp.edit().putBoolean("hidden", true).apply();
        closeMenu(false);
        closePanel(false);
        bubble.setVisibility(View.GONE);
        showHotspot();
        toastForce("Popup disembunyikan. Ketuk 2x di titik tadi untuk memunculkan.");
    }

    private void showPopup() {
        hidden = false;
        sp.edit().putBoolean("hidden", false).apply();
        removeHotspot();
        if (bubble == null && floatEnabled) createBubble();
        applyVisibility();
        if (bubble != null) {
            bubble.setAlpha(0f);
            bubble.setScaleX(0.6f);
            bubble.setScaleY(0.6f);
            bubble.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start();
        }
    }

    private void showHotspot() {
        if (hotspot != null || bubbleLp == null) return;
        View v = new View(this);
        hotLp = new WindowManager.LayoutParams(
                bubbleSize, bubbleSize,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        hotLp.gravity = Gravity.TOP | Gravity.START;
        hotLp.x = bubbleLp.x;
        hotLp.y = bubbleLp.y;
        hotTaps = 0;
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    hotX = e.getRawX();
                    hotY = e.getRawY();
                    hotTaps++;
                    main.removeCallbacks(hotRunnable);
                    if (hotTaps >= 2) {
                        hotTaps = 0;
                        showPopup();
                    } else {
                        main.postDelayed(hotRunnable, 320);
                    }
                }
                return true;
            }
        });
        wm.addView(v, hotLp);
        hotspot = v;
    }

    private void removeHotspot() {
        main.removeCallbacks(hotRunnable);
        main.removeCallbacks(restoreHot);
        hotTaps = 0;
        if (hotspot != null && wm != null) {
            try {
                wm.removeView(hotspot);
            } catch (Exception ignored) {
            }
        }
        hotspot = null;
    }

    /** Ketukan tunggal di area tersembunyi diteruskan ke aplikasi di bawahnya. */
    private void passThroughTap(final float x, final float y) {
        if (hotspot == null || hotLp == null) return;
        hotLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try {
            wm.updateViewLayout(hotspot, hotLp);
        } catch (Exception ignored) {
        }
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                Path path = new Path();
                path.moveTo(x, y);
                GestureDescription g = new GestureDescription.Builder()
                        .addStroke(new GestureDescription.StrokeDescription(path, 0, 50)).build();
                boolean ok = dispatchGesture(g, new AccessibilityService.GestureResultCallback() {
                    @Override
                    public void onCompleted(GestureDescription d) {
                        main.post(restoreHot);
                    }

                    @Override
                    public void onCancelled(GestureDescription d) {
                        main.post(restoreHot);
                    }
                }, null);
                if (!ok) main.post(restoreHot);
            }
        }, 60);
        main.postDelayed(restoreHot, 600); // pengaman
    }

    // ---------- Panel popup ----------

    // ---------- Ukuran & teks panel jawaban (bisa disesuaikan, tersimpan di cfg) ----------

    private MaxHeightScroll panelScroll;

    private int clampI(int v, int lo, int hi) {
        return Math.max(lo, Math.min(v, Math.max(lo, hi)));
    }

    private int toDp(int px) {
        return Math.round(px / getResources().getDisplayMetrics().density);
    }

    private int panelWidthPx() {
        int w = dp(clampI(sp.getInt("pn_w", 300), 220, 640));
        return Math.min(w, screenW() - dp(16));
    }

    private int panelMaxH() {
        int h = dp(clampI(sp.getInt("pn_h", 210), 80, 600));
        return Math.min(h, (int) (screenH() * 0.6f));
    }

    private int panelTextSp() {
        return clampI(sp.getInt("pn_text", 16), 12, 30);
    }

    private void applyPanelText() {
        if (panelAnswer != null) panelAnswer.setTextSize(panelTextSp());
        if (panelReason != null) panelReason.setTextSize(Math.max(11, panelTextSp() - 4));
        if (aiApiText != null) aiApiText.setTextSize(Math.max(12, panelTextSp() - 2));
        refreshPanel();
    }

    private void bumpPanelText(int delta) {
        sp.edit().putInt("pn_text", clampI(panelTextSp() + delta, 12, 30)).apply();
        applyPanelText();
    }

    /** Pegangan di pojok kanan bawah panel jawaban: tarik untuk mengubah lebar & tinggi kotak jawaban. */
    private TextView panelGrip() {
        TextView g = text("\u25E2", 17f, C_MUTED, true);
        g.setGravity(Gravity.CENTER);
        g.setOnTouchListener(new View.OnTouchListener() {
            float dx0, dy0;
            int w0, h0;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (panelLp == null || panelScroll == null || panel == null) return true;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx0 = e.getRawX();
                        dy0 = e.getRawY();
                        w0 = panelLp.width;
                        h0 = panelScroll.getMaxH();
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        int nw = clampI(w0 + (int) (e.getRawX() - dx0), dp(220), Math.min(screenW() - dp(8), dp(640)));
                        int nh = clampI(h0 + (int) (e.getRawY() - dy0), dp(80), (int) (screenH() * 0.6f));
                        panelLp.width = nw;
                        panelLp.x = clampI(panelLp.x, 0, screenW() - nw);
                        panelScroll.setMaxH(nh);
                        try {
                            wm.updateViewLayout(panel, panelLp);
                        } catch (Exception ignored) {
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        sp.edit().putInt("pn_w", toDp(panelLp.width))
                                .putInt("pn_h", toDp(panelScroll.getMaxH())).apply();
                        return true;
                    default:
                        return true;
                }
            }
        });
        return g;
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration cfg) {
        super.onConfigurationChanged(cfg);
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                refitOverlays();
            }
        }, 250);
    }

    /** Sesuaikan ulang tombol, panel jawaban, dan popup dengan ukuran layar baru (rotasi / mode jendela). */
    private void refitOverlays() {
        try {
            if (bubble != null && bubbleLp != null) {
                bubbleLp.x = clampI(bubbleLp.x, 0, screenW() - bubbleSize);
                bubbleLp.y = clampI(bubbleLp.y, 0, screenH() - bubbleSize);
                wm.updateViewLayout(bubble, bubbleLp);
            }
            if (panelAttached && panelLp != null && panel != null) {
                panelLp.width = panelWidthPx();
                if (panelScroll != null) panelScroll.setMaxH(panelMaxH());
                positionPanel();
            }
            if (aiPopAttached && aiPopLp != null && aiPop != null) {
                if (aiPopFull) {
                    aiPopLp.width = screenW() - dp(16);
                    aiPopLp.height = screenH() - dp(88);
                    aiPopLp.x = dp(8);
                    aiPopLp.y = dp(44);
                } else {
                    aiPopLp.width = aiNormalW();
                    aiPopLp.height = aiNormalH();
                    aiPopLp.x = clampI(aiPopLp.x, 0, screenW() - aiPopLp.width);
                    aiPopLp.y = clampI(aiPopLp.y, dp(24), screenH() - aiPopLp.height - dp(8));
                }
                wm.updateViewLayout(aiPop, aiPopLp);
            }
        } catch (Throwable ignored) {
        }
    }

    private TextView iconBtn(String glyph, View.OnClickListener l) {
        TextView t = text(glyph, 14f, C_TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(circle(C_CHIP));
        t.setOnClickListener(l);
        return t;
    }

    private TextView chip(String label, View.OnClickListener l) {
        TextView t = text(label, 12.5f, C_TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(10), dp(6), dp(10));
        GradientDrawable b = round(C_CARD, 14);
        b.setStroke(dp(1), C_BORDER);
        t.setBackground(b);
        t.setOnClickListener(l);
        return t;
    }

    private String googleQuery() {
        String q = (lastQuestion != null && lastQuestion.length() > 0) ? lastQuestion : curAnswer;
        return q == null ? "" : q;
    }

    private void buildPanel() {
        final int MW = LinearLayout.LayoutParams.MATCH_PARENT;
        final int WC = LinearLayout.LayoutParams.WRAP_CONTENT;
        applyTheme();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(12), dp(14), dp(14));

        // header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        panelDotBg = circle(stateColor);
        dot.setBackground(panelDotBg);
        header.addView(dot, lp(dp(9), dp(9), 0, 0, 10, 0));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(text("AI Assistant", 15f, C_TEXT, true));
        panelStatus = text("Siap", 11f, C_MUTED, false);
        panelStatus.setSingleLine(true);
        panelStatus.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(panelStatus);
        header.addView(titles, new LinearLayout.LayoutParams(0, WC, 1f));

        TextView aMinus = iconBtn("A\u2212", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bumpPanelText(-2);
            }
        });
        aMinus.setTextSize(11f);
        header.addView(aMinus, lp(dp(30), dp(30), 4, 0, 0, 0));
        TextView aPlus = iconBtn("A+", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bumpPanelText(2);
            }
        });
        aPlus.setTextSize(11f);
        header.addView(aPlus, lp(dp(30), dp(30), 4, 0, 0, 0));
        header.addView(iconBtn("\u2699", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openApp();
            }
        }), lp(dp(32), dp(32), 6, 0, 0, 0));
        header.addView(iconBtn("\u2715", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closePanel(true);
            }
        }), lp(dp(32), dp(32), 6, 0, 0, 0));
        root.addView(header, lp(MW, WC, 0, 0, 0, 0));

        // kartu jawaban
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(round(C_CARD, 18));
        TextView cap = text("JAWABAN", 10f, C_ACCENT, true);
        cap.setLetterSpacing(0.12f);
        card.addView(cap);
        // jawaban panjang (soal tanpa pilihan) bisa digulir
        MaxHeightScroll answerScroll = new MaxHeightScroll(this, panelMaxH());
        panelScroll = answerScroll;
        LinearLayout answerBox = new LinearLayout(this);
        answerBox.setOrientation(LinearLayout.VERTICAL);
        panelAnswer = text("Belum ada jawaban", panelTextSp(), C_TEXT, true);
        answerBox.addView(panelAnswer, lp(MW, WC, 0, 0, 0, 0));
        panelReason = text("", Math.max(11, panelTextSp() - 4), C_MUTED, false);
        panelReason.setVisibility(View.GONE);
        answerBox.addView(panelReason, lp(MW, WC, 0, 6, 0, 0));
        answerScroll.addView(answerBox);
        card.addView(answerScroll, lp(MW, WC, 0, 6, 0, 0));
        root.addView(card, lp(MW, WC, 0, 12, 0, 0));

        // tombol utama
        TextView scan = text("\u21BB  Scan ulang", 14f, C_ON, true);
        scan.setGravity(Gravity.CENTER);
        scan.setPadding(dp(16), dp(12), dp(16), dp(12));
        scan.setBackground(gradient(C_ACCENT, C_PURPLE, 16));
        scan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startMode(MODE_MANUAL);
            }
        });
        root.addView(scan, lp(MW, WC, 0, 12, 0, 0));

        // tombol tambahan: Salin / Google / Kalkulator
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams c1 = lp(0, WC, 0, 0, 4, 0);
        c1.weight = 1f;
        LinearLayout.LayoutParams c2 = lp(0, WC, 4, 0, 4, 0);
        c2.weight = 1f;
        LinearLayout.LayoutParams c3 = lp(0, WC, 4, 0, 0, 0);
        c3.weight = 1f;
        actions.addView(chip("Salin", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyText(curAnswer);
            }
        }), c1);
        actions.addView(chip("Google", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String q = googleQuery();
                if (q.length() == 0) {
                    toastForce("Belum ada soal. Jalankan Manual dulu atau pakai Scan Teks.");
                    return;
                }
                openGoogleSearch(q);
            }
        }), c2);
        actions.addView(chip("Kalkulator", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCalculator();
            }
        }), c3);
        root.addView(actions, lp(MW, WC, 0, 8, 0, 0));

        // pegangan ubah ukuran (tarik ke kanan-bawah = lebih besar)
        LinearLayout.LayoutParams gp = lp(dp(44), dp(28), 0, 4, 0, -6);
        gp.gravity = Gravity.END;
        root.addView(panelGrip(), gp);

        panel = wrapShell(new LinearLayout(this), root, null, false);
    }

    private void refreshPanel() {
        if (panel == null || !panelAttached) return;
        main.post(new Runnable() {
            @Override
            public void run() {
                positionPanel();
            }
        });
    }

    private void showResult(String answer, String reason) {
        curAnswer = answer == null ? "" : answer;
        if (panel == null) buildPanel();
        if (panelAnswer == null) return;
        panelAnswer.setText(answer == null || answer.length() == 0 ? "—" : answer);
        if (reason == null || reason.length() == 0) {
            panelReason.setVisibility(View.GONE);
        } else {
            panelReason.setText(reason);
            panelReason.setVisibility(View.VISIBLE);
        }
        refreshPanel();
    }

    private void positionPanel() {
        if (panel == null || panelLp == null || bubbleLp == null) return;
        int sw = screenW();
        int sh = screenH();
        int m = dp(12);
        int pw = panelLp.width;
        panel.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int ph = panel.getMeasuredHeight();
        int x = bubbleLp.x + bubbleSize / 2 - pw / 2;
        x = Math.max(m, Math.min(x, sw - pw - m));
        int gap = dp(8);
        int below = bubbleLp.y + bubbleSize + gap;
        int y = (below + ph <= sh - dp(48)) ? below : bubbleLp.y - gap - ph;
        y = Math.max(dp(32), y);
        panelLp.x = x;
        panelLp.y = y;
        if (panelAttached) {
            try {
                wm.updateViewLayout(panel, panelLp);
            } catch (Exception ignored) {
            }
        }
    }

    // ---------- Menu mode (tombol-tombol kecil di samping ikon AI) ----------

    private void toggleMenu() {
        if (menuAttached) {
            closeMenu(true);
        } else if (panelOpen) {
            closePanel(true);
        } else {
            openMenu();
        }
    }

    /** Lingkaran kecil (kuning) untuk satu mode di rantai menu. */
    private TextView chainBtn(String glyph, final String label, View.OnClickListener l) {
        int size = chainSize();
        TextView t = new TextView(this);
        t.setText(glyph);
        t.setTextColor(0xFF000000);
        t.setTextSize(Math.max(11f, size / getResources().getDisplayMetrics().density * 0.38f));
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(C_YELLOW);
        bg.setStroke(dp(2), 0xFF000000);
        SettingsUi.applyBubbleShape(bg, bubbleShape, size);
        t.setBackground(bg);
        t.setOnClickListener(l);
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                toastForce(label);
                return true;
            }
        });
        t.setTag(Integer.valueOf(size));
        return t;
    }

    private int chainSize() {
        return Math.max(dp(34), Math.min(dp(48), Math.round(bubbleSize * 0.7f)));
    }

    private View chainLine() {
        View v = new View(this);
        v.setBackgroundColor(0xFF000000);
        v.setTag(Integer.valueOf(-1));
        return v;
    }

    /** Susun ulang rantai: lingkaran terdekat dengan tombol utama selalu mode pertama. */
    private void fillMenu(boolean below) {
        menuBelow = below;
        menu.removeAllViews();
        int size = chainSize();
        int n = menuItems.size();
        for (int k = 0; k < n; k++) {
            View item = menuItems.get(below ? k : n - 1 - k);
            if (below) menu.addView(chainLine(), new LinearLayout.LayoutParams(dp(3), dp(10)));
            menu.addView(item, new LinearLayout.LayoutParams(size, size));
            if (!below) menu.addView(chainLine(), new LinearLayout.LayoutParams(dp(3), dp(10)));
        }
    }

    private void openMenu() {
        if (hidden || bubble == null || menuAttached) return;
        LinearLayout m = new LinearLayout(this);
        m.setOrientation(LinearLayout.VERTICAL);
        m.setGravity(Gravity.CENTER_HORIZONTAL);
        menu = m;
        menuItems.clear();
        menuItems.add(chainBtn("\u25C9", "Manual", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startMode(MODE_MANUAL);
            }
        }));
        menuItems.add(chainBtn("\u27A4", "Auto Klik", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startMode(MODE_CLICK);
            }
        }));
        menuItems.add(chainBtn("\u25A3", "Scan Teks", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startScanText();
            }
        }));
        menuItems.add(chainBtn("\u2261", "Salin Teks", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startCopyText();
            }
        }));
        menuItems.add(chainBtn("\u00F7", "Kalkulator", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCalculator();
            }
        }));
        fillMenu(true);

        menuLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        menuLp.gravity = Gravity.TOP | Gravity.START;
        positionMenu();
        menu.setAlpha(0f);
        menu.setScaleX(0.9f);
        menu.setScaleY(0.9f);
        wm.addView(menu, menuLp);
        menuAttached = true;
        menu.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140).start();
    }

    private void positionMenu() {
        if (menu == null || menuLp == null || bubbleLp == null) return;
        int sw = screenW();
        int sh = screenH();
        menu.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int mh = menu.getMeasuredHeight();
        // rantai ke bawah kalau muat, kalau tidak ke atas
        boolean below = bubbleLp.y + bubbleSize + mh <= sh - dp(24);
        if (below != menuBelow) {
            fillMenu(below);
            menu.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            mh = menu.getMeasuredHeight();
        }
        int mw = menu.getMeasuredWidth();
        int x = bubbleLp.x + bubbleSize / 2 - mw / 2;
        x = Math.max(0, Math.min(x, sw - mw));
        int y = below ? bubbleLp.y + bubbleSize : bubbleLp.y - mh;
        y = Math.max(0, Math.min(y, sh - mh));
        menuLp.x = x;
        menuLp.y = y;
        if (menuAttached) {
            try {
                wm.updateViewLayout(menu, menuLp);
            } catch (Exception ignored) {
            }
        }
    }

    private void closeMenu(boolean animate) {
        if (!menuAttached || menu == null) return;
        final View v = menu;
        menuAttached = false;
        menu.animate().cancel();
        if (animate) {
            v.animate().alpha(0f).setDuration(100).withEndAction(new Runnable() {
                @Override
                public void run() {
                    try {
                        wm.removeView(v);
                    } catch (Exception ignored) {
                    }
                }
            }).start();
        } else {
            try {
                wm.removeView(v);
            } catch (Exception ignored) {
            }
        }
    }

    private void openPanel() {
        if (hidden || bubble == null) return;
        closeMenu(false);
        if (panel == null) buildPanel();
        panelOpen = true;
        refreshPanel();
        if (!panelAttached) {
            int pw = panelWidthPx();
            panelLp = new WindowManager.LayoutParams(
                    pw, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            panelLp.gravity = Gravity.TOP | Gravity.START;
            positionPanel();
            panel.setAlpha(0f);
            panel.setScaleX(0.92f);
            panel.setScaleY(0.92f);
            wm.addView(panel, panelLp);
            panelAttached = true;
        }
        panel.animate().cancel();
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start();
        applyVisibility();
    }

    private void closePanel(boolean animate) {
        panelOpen = false;
        if (!panelAttached || panel == null) return;
        if (animate) {
            panel.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(120)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (!panelOpen) removePanelNow();
                        }
                    }).start();
        } else {
            panel.animate().cancel();
            removePanelNow();
        }
    }

    private void removePanelNow() {
        if (panel != null && panelAttached) {
            try {
                wm.removeView(panel);
            } catch (Exception ignored) {
            }
        }
        panelAttached = false;
    }

    private void openApp() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            closePanel(true);
        } catch (Exception e) {
            toast("Buka aplikasi Auto Answer secara manual");
        }
    }

    // ---------- Aksi panel ----------

    /** Tombol mode di menu. Manual membuka popup jawaban; Auto Klik langsung scan lalu klik jawaban. */
    private void startMode(int m) {
        closeMenu(false);
        if (busy) {
            toast("AI masih memproses...");
            return;
        }
        ocrMode = false;
        mode = m;
        sp.edit().putInt("mode", m).apply();
        // Manual: jawaban ditampilkan di popup (otomatis terbuka)
        if (m == MODE_MANUAL) openPanel();
        runOnce();
    }

    /** Menu "Salin Teks": AI membaca semua teks di layar (termasuk teks di gambar) lalu menyalinnya. */
    private void startCopyText() {
        closeMenu(false);
        if (busy) {
            toast("AI masih memproses...");
            return;
        }
        ocrMode = true;
        mode = MODE_MANUAL;
        openPanel();
        runOnce();
    }

    // ---------- Alur utama: scan -> tanya Groq (cadangan Gemini) -> tampilkan / klik ----------

    private void runOnce() {
        if (busy) return;
        final String key = apiKey();
        if (key.isEmpty() && groqKey().isEmpty()) {
            AuthManager.syncApiKeys(this, null); // coba ambil ulang untuk percobaan berikutnya
            finish(K_ERR, "!", "API key belum tersedia. Pastikan internet aktif dan admin sudah menambahkan API key, lalu coba lagi.");
            return;
        }
        busy = true;
        closeMenu(false);
        // mode klik: tutup panel sepenuhnya supaya tidak menutupi tombol jawaban saat di-tap
        if (mode != MODE_MANUAL) closePanel(false);
        capturing = true; // sembunyikan bubble + panel supaya tidak ikut ter-screenshot
        setBubbleState("...", C_ORANGE);
        setStatus("Memindai layar...");
        refreshPanel();
        applyVisibility();
        main.post(pulse);
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                capture(key);
            }
        }, 150);
    }

    private int shotTry = 0;

    private void capture(final String key) {
        final List<Item> items = collectNodes(140, 160);
        shotTry = 0;
        doShot(key, items);
    }

    private void retryShot(final String key, final List<Item> items, long delay) {
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!busy) return;
                doShot(key, items);
            }
        }, delay);
    }

    /**
     * Ambil screenshot. Kalau hasilnya hitam / diblokir aplikasi (FLAG_SECURE) / gagal,
     * otomatis pindah ke mode teks layar (membaca teks lewat Aksesibilitas) supaya AI tetap bisa menjawab.
     */
    private void doShot(final String key, final List<Item> items) {
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(),
                    new AccessibilityService.TakeScreenshotCallback() {
                        @Override
                        public void onSuccess(AccessibilityService.ScreenshotResult result) {
                            Bitmap bmp = null;
                            try {
                                HardwareBuffer hw = result.getHardwareBuffer();
                                try {
                                    Bitmap hwBmp = Bitmap.wrapHardwareBuffer(hw, result.getColorSpace());
                                    if (hwBmp != null) {
                                        bmp = hwBmp.copy(Bitmap.Config.ARGB_8888, false);
                                    }
                                } finally {
                                    hw.close();
                                }
                            } catch (Throwable ignored) {
                            }
                            if (bmp == null) {
                                if (shotTry < 1) {
                                    shotTry++;
                                    retryShot(key, items, 500);
                                } else {
                                    fallbackText(key, items, "Gagal membaca screenshot");
                                }
                                return;
                            }
                            Bitmap flat = flatten(bmp);
                            bmp.recycle();
                            if (isBlank(flat)) {
                                flat.recycle();
                                if (shotTry < 1) {
                                    shotTry++;
                                    retryShot(key, items, 600);
                                } else {
                                    fallbackText(key, items, "Layar terbaca hitam/kosong (aplikasi ini memblokir screenshot)");
                                }
                                return;
                            }
                            String b64 = jpegBase64(flat);
                            flat.recycle();
                            sendToAi(key, items, b64);
                        }

                        @Override
                        public void onFailure(int errorCode) {
                            // 3 = terlalu cepat (ada jeda minimal antar screenshot), 6 = jendela aman (FLAG_SECURE)
                            if (errorCode == 3 && shotTry < 3) {
                                shotTry++;
                                retryShot(key, items, 1100);
                                return;
                            }
                            String why;
                            if (errorCode == 6) why = "Aplikasi ini memblokir screenshot";
                            else if (errorCode == 2) why = "Izin screenshot belum aktif (matikan lalu nyalakan lagi layanan Aksesibilitas)";
                            else why = "Screenshot gagal (kode " + errorCode + ")";
                            fallbackText(key, items, why);
                        }
                    });
        } catch (Throwable t) {
            fallbackText(key, items, "Screenshot tidak didukung di HP ini");
        }
    }

    /** Screenshot tidak bisa dipakai -> pakai teks layar saja. Kalau teks juga kosong, beri pesan yang jelas. */
    private void fallbackText(String key, List<Item> items, String why) {
        capturing = false;
        applyVisibility();
        if (items.isEmpty()) {
            finish(K_ERR, "!", why + ". Aplikasi ini juga tidak menyediakan teks layar, jadi soal tidak bisa dibaca.");
            return;
        }
        toast(why + " \u2192 membaca teks layar");
        sendToAi(key, items, null);
    }

    private String guessQuestion(List<Item> items) {
        Item best = null;
        for (Item it : items) {
            if (best == null || it.label.length() > best.label.length()) best = it;
        }
        return best != null && best.label.length() >= 12 ? best.label : "";
    }

    private void sendToAi(final String key, final List<Item> items, final String img) {
        lastQuestion = guessQuestion(items);
        capturing = false;
        applyVisibility();
        setBubbleState("...", C_ORANGE);
        thinking = true;
        thinkStart = System.currentTimeMillis();
        setStatus("AI berpikir... 0 dtk");
        main.removeCallbacks(ticker);
        main.postDelayed(ticker, 500);
        final String model = prefs().getString("g_model", "");
        final String backupKey = groqKey();
        final String prompt = buildPrompt(items, img != null);
        worker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final String reply = GeminiClient.ask(key, model, backupKey, prompt, img);
                    if ("Gemini".equals(GeminiClient.lastProvider) && GeminiClient.lastGoodGemini != null
                            && !GeminiClient.lastGoodGemini.equals(model)) {
                        prefs().edit().putString("g_model", GeminiClient.lastGoodGemini).apply();
                    }
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            applyAnswer(reply, items);
                        }
                    });
                } catch (final Throwable t) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            finish(K_ERR, "!", "Error: " + t.getMessage());
                        }
                    });
                }
            }
        });
    }

    /**
     * Perkecil lalu tempelkan ke latar putih. Tanpa ini, piksel transparan berubah jadi HITAM
     * saat disimpan sebagai JPEG, dan AI melihat layar hitam.
     */
    private Bitmap flatten(Bitmap src) {
        int w = src.getWidth();
        int h = src.getHeight();
        float s = Math.min(1f, 1024f / Math.max(w, h));
        int nw = Math.max(1, Math.round(w * s));
        int nh = Math.max(1, Math.round(h * s));
        Bitmap out = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(Color.WHITE);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(src, new Rect(0, 0, w, h), new Rect(0, 0, nw, nh), p);
        return out;
    }

    /** True kalau hampir seluruh gambar satu warna hitam/putih polos (screenshot diblokir / belum tergambar). */
    private boolean isBlank(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        int dark = 0;
        int light = 0;
        int total = 0;
        for (int iy = 0; iy < 48; iy++) {
            for (int ix = 0; ix < 48; ix++) {
                int x = Math.min(w - 1, (ix * w) / 48 + w / 96);
                int y = Math.min(h - 1, (iy * h) / 48 + h / 96);
                int px = b.getPixel(x, y);
                int lum = (((px >> 16) & 0xFF) * 3 + ((px >> 8) & 0xFF) * 6 + (px & 0xFF)) / 10;
                total++;
                if (lum < 14) dark++;
                else if (lum > 245) light++;
            }
        }
        return dark >= total - 2 || light >= total - 2;
    }

    private String jpegBase64(Bitmap bmp) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 65, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    // ---------- Baca teks layar lewat Aksesibilitas ----------

    private List<Item> collectNodes(int maxItems, int maxLabel) {
        List<Item> out = new ArrayList<Item>();
        List<AccessibilityNodeInfo> roots = getAllRoots();
        for (int i = 0; i < roots.size() && out.size() < maxItems; i++) {
            walk(roots.get(i), 0, out, maxItems, maxLabel);
        }
        return out;
    }

    /** Semua jendela aplikasi yang tampil (bukan hanya jendela aktif), tanpa overlay milik sendiri / keyboard / status bar. */
    private List<AccessibilityNodeInfo> getAllRoots() {
        List<AccessibilityNodeInfo> roots = new ArrayList<AccessibilityNodeInfo>();
        String self = getPackageName();
        try {
            List<AccessibilityWindowInfo> ws = getWindows();
            if (ws != null) {
                for (AccessibilityWindowInfo w : ws) {
                    int t = w.getType();
                    if (t == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
                            || t == AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
                    AccessibilityNodeInfo r = w.getRoot();
                    if (r == null) continue;
                    CharSequence pk = r.getPackageName();
                    String p = pk == null ? "" : pk.toString();
                    if (p.equals(self) || p.equals("com.android.systemui")) continue;
                    roots.add(r);
                }
            }
        } catch (Throwable ignored) {
        }
        if (roots.isEmpty()) {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            if (r != null) roots.add(r);
        }
        return roots;
    }

    private void walk(AccessibilityNodeInfo n, int depth, List<Item> out, int maxItems, int maxLabel) {
        if (n == null || out.size() >= maxItems || depth > 50) return;
        try {
            if (n.isVisibleToUser()) {
                CharSequence cs = n.getText();
                if (cs == null || cs.length() == 0) cs = n.getContentDescription();
                String label = cs == null ? "" : cs.toString().trim();
                if (label.length() > 0) {
                    Rect r = new Rect();
                    n.getBoundsInScreen(r);
                    if (r.intersect(0, 0, screenW(), screenH()) && r.width() > dp(4) && r.height() > dp(4)) {
                        if (label.length() > maxLabel) label = label.substring(0, maxLabel);
                        if (!isDup(out, label, r)) {
                            out.add(new Item(n, label, r, n.isClickable() || hasClickableParent(n)));
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        int cc = 0;
        try {
            cc = n.getChildCount();
        } catch (Throwable ignored) {
        }
        for (int i = 0; i < cc; i++) walk(n.getChild(i), depth + 1, out, maxItems, maxLabel);
    }

    private boolean isDup(List<Item> list, String label, Rect r) {
        for (int i = list.size() - 1; i >= 0 && i >= list.size() - 12; i--) {
            Item it = list.get(i);
            if (it.label.equals(label) && it.rect.equals(r)) return true;
        }
        return false;
    }

    private boolean hasClickableParent(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo p = n.getParent();
        int i = 0;
        while (p != null && i < 5) {
            if (p.isClickable()) return true;
            p = p.getParent();
            i++;
        }
        return false;
    }

    // ---------- Prompt & hasil ----------

    private String buildOcrPrompt(List<Item> items, boolean hasImage) {
        StringBuilder sb = new StringBuilder();
        sb.append(hasImage ? "Ini screenshot layar HP.\n" : "Ini daftar teks yang terbaca dari layar HP.\n");
        sb.append("Tugas: tulis ulang SEMUA teks yang terlihat di layar apa adanya (soal, pilihan jawaban, label), ");
        sb.append("urut dari atas ke bawah, satu baris per elemen. Jangan menjawab, menerjemahkan, atau menambah komentar.\n");
        if (!hasImage && !items.isEmpty()) {
            sb.append("Daftar elemen layar (index | teks):\n");
            for (int i = 0; i < items.size(); i++) {
                sb.append(i).append(" | ").append(items.get(i).label.replace('\n', ' ')).append('\n');
            }
        }
        sb.append("Balas HANYA dengan JSON: {\"answer\": \"<semua teks, baris dipisah \\n>\"}");
        return sb.toString();
    }

    private String buildPrompt(List<Item> items, boolean hasImage) {
        if (ocrMode) return buildOcrPrompt(items, hasImage);
        StringBuilder sb = new StringBuilder();
        sb.append(hasImage
                ? "Ini screenshot layar HP.\n"
                : "Ini daftar teks yang terbaca dari layar HP (tanpa gambar).\n");
        sb.append("Tugas utama: JAWAB soal/pertanyaan yang ada di layar sebisanya.\n");
        sb.append("- Jika ada pilihan jawaban (pilihan ganda, benar/salah, dll), pilih SATU yang paling benar.\n");
        sb.append("- Jika soal TIDAK punya pilihan (isian, uraian, hitungan, pertanyaan biasa), tetap beri jawaban langsung yang singkat dan jelas ");
        sb.append("(untuk hitungan tulis hasil akhirnya). Jangan kosongkan jawaban hanya karena tidak ada pilihan.\n");
        sb.append("- Kalau kurang yakin, tetap beri jawaban terbaikmu dan sebutkan keraguannya di reason.\n");
        sb.append("- Kosongkan answer HANYA jika di layar benar-benar tidak ada soal atau pertanyaan.\n");
        sb.append("Tugas tambahan: cari tombol untuk lanjut ke soal berikutnya (Next, Lanjut, Selanjutnya, Berikutnya, Continue, Kirim, tanda panah) jika ada. ");
        sb.append("Jika layar hanya berisi hasil/umpan balik tanpa soal, isi hanya tombol lanjut.\n");
        sb.append("Tulis answer dan reason dalam bahasa yang sama dengan soalnya.\n");
        if (!items.isEmpty()) {
            sb.append("Daftar elemen layar (index | teks | bisa diklik):\n");
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                sb.append(i).append(" | ").append(it.label.replace('\n', ' ')).append(" | ")
                        .append(it.clickable ? "ya" : "tidak").append('\n');
            }
        }
        if (!hasImage) {
            sb.append("Karena tidak ada gambar, isi x, y, next_x, next_y dengan null dan pakai index dari daftar di atas.\n");
        }
        sb.append("Balas HANYA dengan JSON: ")
                .append("{\"type\": \"choice\" jika soal punya pilihan, atau \"open\" jika tanpa pilihan, ")
                .append("\"answer\": \"<teks jawaban; kosong hanya jika tidak ada soal>\", ")
                .append("\"index\": <nomor elemen pilihan jawaban di daftar, atau -1 jika tanpa pilihan>, ")
                .append("\"x\": <posisi horizontal tombol jawaban di screenshot 0..1, atau null>, ")
                .append("\"y\": <posisi vertikal tombol jawaban di screenshot 0..1, atau null>, ")
                .append("\"reason\": \"<alasan singkat maksimal 1 kalimat>\", ")
                .append("\"next_label\": \"<teks tombol lanjut, atau kosong jika tidak ada>\", ")
                .append("\"next_index\": <nomor elemen tombol lanjut di daftar, atau -1>, ")
                .append("\"next_x\": <posisi horizontal tombol lanjut 0..1, atau null>, ")
                .append("\"next_y\": <posisi vertikal tombol lanjut 0..1, atau null>}");
        return sb.toString();
    }

    private String buildTextPrompt(String q) {
        return "Jawab soal/pertanyaan berikut dalam bahasa yang sama dengan soalnya. "
                + "Jika pilihan ganda, sebut jawaban yang benar lalu alasan 1-2 kalimat. "
                + "Jika tanpa pilihan, jawab langsung dengan singkat dan jelas. "
                + "Kalau kurang yakin, tetap beri jawaban terbaikmu.\n\n" + q;
    }

    private String nz(String s) {
        return s == null || "null".equals(s) ? "" : s.trim();
    }

    private String shortStr(String s, int max) {
        String t = s.replace('\n', ' ').trim();
        return t.length() > max ? t.substring(0, max) + "..." : t;
    }

    private void ensurePanelOpen() {
        if (!panelOpen && !hidden && bubble != null) openPanel();
    }

    /** Kalau JSON terpotong, ambil isi "answer" secara manual supaya jawabannya tidak hilang. */
    private String salvageAnswer(String raw) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\"answer\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"", java.util.regex.Pattern.DOTALL)
                    .matcher(raw);
            if (m.find()) return new JSONObject("{\"a\":\"" + m.group(1) + "\"}").optString("a").trim();
        } catch (Exception ignored) {
        }
        return "";
    }

    private void applyAnswer(String reply, List<Item> items) {
        String cleaned = reply == null ? "" : reply.replaceAll("(?s)<think>.*?</think>", "").trim();
        JSONObject json = null;
        try {
            int a = cleaned.indexOf('{');
            int b = cleaned.lastIndexOf('}');
            if (a >= 0 && b > a) json = new JSONObject(cleaned.substring(a, b + 1));
        } catch (Exception ignored) {
        }
        if (ocrMode) {
            ocrMode = false;
            String t = json != null ? nz(json.optString("answer")) : salvageAnswer(cleaned);
            if (t.length() == 0 && json == null) t = cleaned;
            if (t.length() == 0) {
                finish(K_WARN, "?", "Tidak ada teks terbaca di layar");
                return;
            }
            ensurePanelOpen();
            showResult(t, "Sudah disalin ke clipboard");
            copyText(t);
            finish(K_OK, "OK", "Teks disalin");
            return;
        }
        if (json == null) {
            // Balasan bukan JSON: tetap tampilkan sebagai jawaban (jangan dibuang)
            String raw = salvageAnswer(cleaned);
            if (raw.length() == 0) raw = cleaned;
            if (raw.length() == 0) {
                finish(K_ERR, "!", "AI tidak memberi jawaban");
                return;
            }
            if (mode == MODE_MANUAL) {
                ensurePanelOpen();
                showResult(raw, "");
                finish(K_OK, "OK", "Jawaban ditampilkan di popup");
                return;
            }
            // Auto Klik / Auto Loop: tanpa popup. Coba cocokkan balasan dengan teks di layar lalu klik.
            Item rawMatch = matchItem(shortStr(raw, 300), items);
            if (rawMatch != null) {
                clickItem(rawMatch);
                finish(K_OK, "OK", "Klik: " + shortStr(raw, 60));
            } else {
                finish(K_WARN, "?", "Balasan AI tidak terbaca");
            }
            return;
        }
        String answer = nz(json.optString("answer"));
        String reason = nz(json.optString("reason"));
        showResult(answer, reason);

        String nextLabel = nz(json.optString("next_label"));
        final boolean hasNext = hasTarget(json, "next_index", "next_x", "next_y", items);
        boolean hasAnswer = hasTarget(json, "index", "x", "y", items);

        // mode manual: cukup tampilkan jawaban + tombol lanjut
        if (mode == MODE_MANUAL) {
            String info = reason;
            if (hasNext || nextLabel.length() > 0) {
                info = (info.length() > 0 ? info + "\n" : "") + "Tombol lanjut: " + (nextLabel.length() > 0 ? nextLabel : "terdeteksi");
            }
            showResult(answer, info);
            if (answer.length() == 0 && !hasNext) {
                finish(K_WARN, "?", "AI tidak menemukan soal di layar");
            } else {
                finish(K_OK, "OK", answer.length() > 0 ? "Jawaban: " + shortStr(answer, 80) : "Tombol lanjut: " + nextLabel);
            }
            return;
        }

        // Auto Klik / Auto Loop: tanpa popup. Cocokkan teks jawaban dengan elemen layar, lalu klik.
        Item byText = answer.length() > 0 ? matchItem(answer, items) : null;
        double textScore = matchScore;
        boolean clicked = false;
        if (byText != null && (textScore >= 0.75 || !hasAnswer)) {
            clickItem(byText);
            clicked = true;
        } else if (hasAnswer) {
            clickTarget(json, "index", "x", "y", items);
            clicked = true;
        }
        if (!clicked && !hasNext) {
            finish(K_WARN, "?", answer.length() > 0
                    ? "Pilihan \"" + shortStr(answer, 40) + "\" tidak ketemu di layar"
                    : "AI tidak menemukan soal di layar");
            return;
        }
        if (clicked) {
            if (hasNext) {
                final JSONObject j2 = json;
                final List<Item> it2 = items;
                main.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        clickTarget(j2, "next_index", "next_x", "next_y", it2);
                    }
                }, 900);
            }
            finish(K_OK, "OK", "Klik: " + shortStr(answer, 60) + (hasNext ? " \u2192 lanjut" : ""));
        } else {
            clickTarget(json, "next_index", "next_x", "next_y", items);
            finish(K_OK, "OK", "Lanjut: " + (nextLabel.length() > 0 ? nextLabel : "soal berikutnya"));
        }
    }

    // ---------- Cocokkan teks jawaban AI dengan elemen di layar ----------

    private double matchScore = 0;

    private String norm(String s) {
        return s == null ? "" : s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private double tokenOverlap(String a, String b) {
        java.util.HashSet<String> sa = new java.util.HashSet<String>();
        java.util.HashSet<String> sb = new java.util.HashSet<String>();
        for (String t : a.split(" ")) if (t.length() >= 2) sa.add(t);
        for (String t : b.split(" ")) if (t.length() >= 2) sb.add(t);
        if (sa.isEmpty() || sb.isEmpty()) return 0;
        int inter = 0;
        for (String t : sa) if (sb.contains(t)) inter++;
        return inter / (double) (sa.size() + sb.size() - inter);
    }

    /** Cari elemen layar yang paling mirip dengan teks jawaban. Skor tersimpan di matchScore. */
    private Item matchItem(String answer, List<Item> items) {
        matchScore = 0;
        String full = norm(answer);
        if (full.length() == 0 || items == null || items.isEmpty()) return null;

        // jawaban hanya huruf pilihan (mis. "B") -> cari elemen yang isinya huruf itu saja
        if (full.length() == 1 && Character.isLetter(full.charAt(0))) {
            Item pick = null;
            for (Item it : items) {
                if (full.equals(norm(it.label)) && (pick == null || it.clickable)) pick = it;
            }
            if (pick != null) matchScore = 0.8;
            return pick;
        }

        java.util.ArrayList<String> vars = new java.util.ArrayList<String>();
        vars.add(full);
        String[] tk = full.split(" ");
        // "a jawaban atas ..." -> coba juga tanpa huruf pilihan di depan
        if (tk.length > 1 && tk[0].length() == 1 && Character.isLetter(tk[0].charAt(0))) {
            vars.add(full.substring(2).trim());
        }
        Item best = null;
        double bs = 0;
        for (Item it : items) {
            String nl = norm(it.label);
            if (nl.length() < 2) continue;
            for (String v : vars) {
                if (v.length() < 2) continue;
                double sc;
                if (nl.equals(v)) {
                    sc = 1.0;
                } else if (nl.length() >= 4 && v.length() >= 4 && (v.contains(nl) || nl.contains(v))) {
                    sc = Math.min(nl.length(), v.length()) / (double) Math.max(nl.length(), v.length());
                } else {
                    sc = tokenOverlap(nl, v);
                }
                if (it.clickable) sc += 0.03;
                if (sc > bs) {
                    bs = sc;
                    best = it;
                }
            }
        }
        matchScore = bs;
        return bs >= 0.55 ? best : null;
    }

    private boolean hasTarget(JSONObject j, String ki, String kx, String ky, List<Item> items) {
        int idx = j.optInt(ki, -1);
        if (idx >= 0 && idx < items.size()) return true;
        return !j.isNull(kx) && !j.isNull(ky) && j.has(kx) && j.has(ky)
                && j.optDouble(kx, -1) >= 0 && j.optDouble(ky, -1) >= 0;
    }

    private void clickTarget(JSONObject j, String ki, String kx, String ky, List<Item> items) {
        int idx = j.optInt(ki, -1);
        if (idx >= 0 && idx < items.size()) {
            clickItem(items.get(idx));
            return;
        }
        Rect full = fullBounds();
        tap((float) j.optDouble(kx) * full.width(), (float) j.optDouble(ky) * full.height(), null);
    }

    private void finish(int kind, String label, String msg) {
        busy = false;
        capturing = false;
        ocrMode = false;
        if (thinking && kind == K_OK) {
            msg = msg + " (" + ((System.currentTimeMillis() - thinkStart) / 100 / 10.0) + " dtk"
                    + (GeminiClient.lastProvider.length() > 0 ? ", " + GeminiClient.lastProvider : "") + ")";
        }
        thinking = false;
        if (mode == MODE_MANUAL || kind != K_OK) toast(msg); // Auto Klik: sukses tanpa popup/toast
        setStatus(msg);
        setBubbleState(label, kind == K_OK ? C_GREEN : kind == K_WARN ? C_ORANGE : kind == K_ERR ? C_RED : C_BLUE);
        refreshPanel();
        applyVisibility();
        main.removeCallbacks(resetState);
        main.postDelayed(resetState, 1800);
    }

    // ---------- Klik ----------

    private void clickItem(Item item) {
        // Utamakan tap sentuhan nyata di tengah elemen (andal untuk konten web seperti Kahoot);
        // performAction jadi cadangan kalau gesture dibatalkan / tidak bisa dikirim.
        if (!item.rect.isEmpty()) {
            tap(item.rect.exactCenterX(), item.rect.exactCenterY(), item.node);
        } else {
            performClickUp(item.node);
        }
    }

    private boolean performClickUp(AccessibilityNodeInfo n) {
        int depth = 0;
        while (n != null && depth < 6) {
            try {
                if (n.isClickable() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            } catch (Throwable ignored) {
            }
            n = n.getParent();
            depth++;
        }
        return false;
    }

    private final Runnable restoreOverlays = new Runnable() {
        @Override
        public void run() {
            setOverlaysTouchable(true);
        }
    };

    /** Bubble / menu / panel milik sendiri tidak boleh menangkap tap yang ditujukan ke aplikasi di bawahnya. */
    private void setOverlaysTouchable(boolean touchable) {
        try {
            if (bubble != null && bubbleLp != null) setTouchable(bubble, bubbleLp, touchable);
            if (panel != null && panelLp != null && panelAttached) setTouchable(panel, panelLp, touchable);
            if (menu != null && menuLp != null && menuAttached) setTouchable(menu, menuLp, touchable);
            if (calcWin != null && calcLp != null && calcAttached) setTouchable(calcWin, calcLp, touchable);
            if (aiPop != null && aiPopLp != null && aiPopAttached) setTouchable(aiPop, aiPopLp, touchable);
        } catch (Throwable ignored) {
        }
    }

    private void setTouchable(View v, WindowManager.LayoutParams lp, boolean touchable) {
        if (touchable) lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try {
            wm.updateViewLayout(v, lp);
        } catch (Exception ignored) {
        }
    }

    private Rect fullBounds() {
        try {
            return wm.getMaximumWindowMetrics().getBounds();
        } catch (Throwable t) {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            return new Rect(0, 0, dm.widthPixels, dm.heightPixels);
        }
    }

    /** Lingkaran kecil sesaat di titik yang diketuk, supaya kelihatan klik jatuh di mana. */
    private void showTapMarker(float x, float y) {
        try {
            final View v = new View(this);
            v.setBackground(circle(0x996D7CFF));
            final int sz = dp(44);
            WindowManager.LayoutParams mlp = new WindowManager.LayoutParams(
                    sz, sz,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            mlp.gravity = Gravity.TOP | Gravity.START;
            mlp.x = (int) x - sz / 2;
            mlp.y = (int) y - sz / 2;
            wm.addView(v, mlp);
            v.setScaleX(0.4f);
            v.setScaleY(0.4f);
            v.animate().scaleX(1.2f).scaleY(1.2f).alpha(0f).setDuration(550).withEndAction(new Runnable() {
                @Override
                public void run() {
                    try {
                        wm.removeView(v);
                    } catch (Exception ignored) {
                    }
                }
            }).start();
        } catch (Throwable ignored) {
        }
    }

    private void tap(float x0, float y0, final AccessibilityNodeInfo fallback) {
        Rect full = fullBounds();
        final float x = Math.max(1f, Math.min(x0, full.width() - 1f));
        final float y = Math.max(1f, Math.min(y0, full.height() - 1f));
        setOverlaysTouchable(false);
        main.removeCallbacks(restoreOverlays);
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                showTapMarker(x, y);
                Path path = new Path();
                path.moveTo(x, y);
                GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 70);
                boolean ok;
                try {
                    ok = dispatchGesture(new GestureDescription.Builder().addStroke(stroke).build(),
                            new AccessibilityService.GestureResultCallback() {
                                @Override
                                public void onCompleted(GestureDescription d) {
                                    main.postDelayed(restoreOverlays, 150);
                                }

                                @Override
                                public void onCancelled(GestureDescription d) {
                                    main.post(restoreOverlays);
                                    if (fallback != null) performClickUp(fallback);
                                }
                            }, main);
                } catch (Throwable t) {
                    ok = false;
                }
                if (!ok) {
                    main.post(restoreOverlays);
                    if (fallback != null) performClickUp(fallback);
                }
                main.postDelayed(restoreOverlays, 900); // pengaman
            }
        }, 80);
    }

    // =====================================================================
    // SCAN TEKS LAYAR: kotak pilih soal -> popup Google AI
    // =====================================================================

    /** Awalan yang ditambahkan ke soal sebelum dikirim ke Google AI (boleh diubah). */
    private static final String AI_PREFIX = "Jawab soal ini: ";

    private FrameLayout scanRoot;
    private boolean scanning = false;

    // popup Google AI
    private LinearLayout aiPop;
    private WindowManager.LayoutParams aiPopLp;
    private boolean aiPopAttached = false;
    private boolean aiPopFull = false;
    private boolean aiTabWeb = true;
    private boolean aiApiRequested = false;
    private String aiQuery = "";
    private WebView aiWeb;
    private TextView aiPopTitle, aiTabWebBtn, aiTabSearchBtn, aiTabApiBtn, aiApiText;
    private int aiMode = 0;   // 0 = Google AI, 1 = Google Search, 2 = AI cadangan
    private int aiLoaded = -1;
    private ScrollView aiApiScroll;

    private static class MaxHeightScroll extends ScrollView {
        private int maxH;

        MaxHeightScroll(Context c, int maxH) {
            super(c);
            this.maxH = maxH;
        }

        void setMaxH(int h) {
            maxH = h;
            requestLayout();
        }

        int getMaxH() {
            return maxH;
        }

        @Override
        protected void onMeasure(int w, int h) {
            super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        }
    }

    private TextView pill(String label, int bgColor, View.OnClickListener l) {
        TextView t = text(label, 12f, bgColor == C_ACCENT ? C_ON : C_TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(7), dp(12), dp(7));
        t.setBackground(round(bgColor, 14));
        t.setOnClickListener(l);
        return t;
    }

    /** Menu "Scan Teks": muncul kotak pilihan (geser / ubah ukuran), tekan centang untuk membaca teks di dalamnya. */
    private void startScanText() {
        closeMenu(false);
        closePanel(false);
        if (busy) {
            toast("AI masih memproses...");
            return;
        }
        closeScan();
        final List<Item> items = collectNodes(400, 1000);
        if (items.isEmpty()) {
            toast("Teks layar tidak terbaca, memakai AI gambar");
            startMode(MODE_MANUAL);
            return;
        }
        scanning = true;
        applyVisibility();

        FrameLayout root = new FrameLayout(this);
        root.addView(new SelectView(items), new FrameLayout.LayoutParams(-1, -1));

        WindowManager.LayoutParams wlp = new WindowManager.LayoutParams(
                -1, -1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        wlp.gravity = Gravity.TOP | Gravity.START;
        try {
            wm.addView(root, wlp);
            scanRoot = root;
        } catch (Throwable t) {
            scanning = false;
            applyVisibility();
            toastForce("Gagal membuka scan teks");
        }
    }

    private void closeScan() {
        if (scanRoot != null && wm != null) {
            try {
                wm.removeView(scanRoot);
            } catch (Exception ignored) {
            }
        }
        scanRoot = null;
        if (scanning) {
            scanning = false;
            applyVisibility();
        }
    }

    private void onScanPicked(final String text) {
        main.post(new Runnable() {
            @Override
            public void run() {
                closeScan();
                if (text != null && text.trim().length() > 0) openGoogleAi(text);
            }
        });
    }

    private List<Item> itemsIn(Rect sel, List<Item> list) {
        List<Item> res = new ArrayList<Item>();
        Rect inter = new Rect();
        for (Item it : list) {
            if (inter.setIntersect(it.rect, sel)) {
                long ia = (long) inter.width() * inter.height();
                long a = Math.max(1L, (long) it.rect.width() * it.rect.height());
                if (ia * 100 >= a * 40) res.add(it);
            }
        }
        return res;
    }

    /** Gabungkan teks dari beberapa kotak, urut dari atas ke bawah lalu kiri ke kanan. */
    private String joinLabels(List<Item> sel) {
        List<Item> s = new ArrayList<Item>(sel);
        final int band = Math.max(1, dp(10));
        java.util.Collections.sort(s, new java.util.Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                int ba = a.rect.top / band;
                int bb = b.rect.top / band;
                if (ba != bb) return ba < bb ? -1 : 1;
                if (a.rect.left != b.rect.left) return a.rect.left < b.rect.left ? -1 : 1;
                return 0;
            }
        });
        List<String> seen = new ArrayList<String>();
        StringBuilder sb = new StringBuilder();
        for (Item it : s) {
            if (seen.contains(it.label)) continue;
            seen.add(it.label);
            if (sb.length() > 0) sb.append('\n');
            sb.append(it.label);
        }
        return sb.toString();
    }

    /**
     * Kotak pilihan seperti di galeri: tarik sudut untuk mengubah ukuran, tarik isi kotak untuk memindahkan,
     * tombol merah = batal, tombol hijau = scan teks di dalam kotak.
     */
    private class SelectView extends View {
        private final List<Item> list;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] loc = new int[2];
        private final RectF box = new RectF();   // koordinat layar
        private int drag = 0;                    // 0 tidak ada, 1 geser, 2 kiri-atas, 3 kanan-atas, 4 kiri-bawah, 5 kanan-bawah
        private int pressBtn = 0;                // 1 batal, 2 centang
        private float lastX, lastY;
        private final float minW = dp(80);
        private final float minH = dp(60);

        SelectView(List<Item> list) {
            super(AutoAnswerService.this);
            this.list = list;
            initBox();
        }

        /** Kotak awal membungkus teks terpanjang (biasanya soal); kalau tidak ada, pakai area tengah layar. */
        private void initBox() {
            int sw = screenW();
            int sh = screenH();
            Item best = null;
            for (Item it : list) {
                if (best == null || it.label.length() > best.label.length()) best = it;
            }
            if (best != null && best.label.length() >= 12) {
                float pad = dp(12);
                float l = Math.max(dp(6), best.rect.left - pad);
                float t = Math.max(dp(6), best.rect.top - pad);
                float r = Math.min(sw - dp(6), best.rect.right + pad);
                float b = Math.min(sh - dp(6), best.rect.bottom + pad);
                if (b - t < dp(120)) b = Math.min(sh - dp(6), t + dp(120));
                box.set(l, t, r, b);
            } else {
                box.set(sw * 0.06f, sh * 0.22f, sw * 0.94f, sh * 0.50f);
            }
        }

        private RectF barRect() {
            float bw = dp(168);
            float bh = dp(46);
            float cx = Math.max(bw / 2 + dp(4), Math.min((box.left + box.right) / 2, screenW() - bw / 2 - dp(4)));
            float top = box.bottom - bh / 2;
            if (top + bh > screenH() - dp(8)) top = box.bottom - bh - dp(10);
            return new RectF(cx - bw / 2, top, cx + bw / 2, top + bh);
        }

        private float clamp(float v, float lo, float hi) {
            return Math.max(lo, Math.min(v, Math.max(lo, hi)));
        }

        @Override
        protected void onDraw(Canvas c) {
            getLocationOnScreen(loc);
            float ox = loc[0];
            float oy = loc[1];
            RectF r = new RectF(box.left - ox, box.top - oy, box.right - ox, box.bottom - oy);
            float w = getWidth();
            float h = getHeight();

            // redupkan area di luar kotak
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x66000000);
            c.drawRect(0, 0, w, r.top, p);
            c.drawRect(0, r.bottom, w, h, p);
            c.drawRect(0, r.top, r.left, r.bottom, p);
            c.drawRect(r.right, r.top, w, r.bottom, p);

            // garis kotak: garis tipis + sudut siku tebal (gaya viewfinder), tanpa bulatan pegangan
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(dp(1));
            p.setColor(0xB3FFFFFF);
            float rad = dp(10);
            c.drawRoundRect(r, rad, rad, p);
            float cl = Math.min(dp(26), Math.min(r.width(), r.height()) / 3f);
            p.setStrokeWidth(dp(4));
            p.setColor(C_BLUE);
            android.graphics.Path cp = new android.graphics.Path();
            cp.moveTo(r.left, r.top + cl);
            cp.lineTo(r.left, r.top + rad);
            cp.quadTo(r.left, r.top, r.left + rad, r.top);
            cp.lineTo(r.left + cl, r.top);
            cp.moveTo(r.right - cl, r.top);
            cp.lineTo(r.right - rad, r.top);
            cp.quadTo(r.right, r.top, r.right, r.top + rad);
            cp.lineTo(r.right, r.top + cl);
            cp.moveTo(r.left, r.bottom - cl);
            cp.lineTo(r.left, r.bottom - rad);
            cp.quadTo(r.left, r.bottom, r.left + rad, r.bottom);
            cp.lineTo(r.left + cl, r.bottom);
            cp.moveTo(r.right - cl, r.bottom);
            cp.lineTo(r.right - rad, r.bottom);
            cp.quadTo(r.right, r.bottom, r.right, r.bottom - rad);
            cp.lineTo(r.right, r.bottom - cl);
            c.drawPath(cp, p);
            p.setStrokeCap(Paint.Cap.BUTT);

            // bar aksi: pil tipis, tombol kiri batal, tengah salin, kanan centang (utama)
            RectF bar = barRect();
            RectF bs = new RectF(bar.left - ox, bar.top - oy, bar.right - ox, bar.bottom - oy);
            float full = bs.height() / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(C_DARK ? 0xF2141519 : 0xF2FFFFFF);
            c.drawRoundRect(bs, full, full, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(C_BORDER);
            c.drawRoundRect(bs, full, full, p);
            p.setStyle(Paint.Style.FILL);
            float seg = bs.width() / 3f;
            float in = dp(4);
            RectF bx = new RectF(bs.left, bs.top, bs.left + seg, bs.bottom);
            RectF bc = new RectF(bx.right, bs.top, bx.right + seg, bs.bottom);
            RectF bo = new RectF(bc.right, bs.top, bs.right, bs.bottom);
            if (pressBtn == 1 || pressBtn == 3) {
                RectF hl = new RectF(pressBtn == 1 ? bx : bc);
                hl.inset(in, in);
                p.setColor(C_CHIP);
                c.drawRoundRect(hl, hl.height() / 2f, hl.height() / 2f, p);
            }
            RectF ok = new RectF(bo);
            ok.inset(in, in);
            p.setColor(pressBtn == 2 ? 0xFF2563EB : C_BLUE);
            c.drawRoundRect(ok, ok.height() / 2f, ok.height() / 2f, p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setFakeBoldText(true);
            p.setTextSize(dp(16));
            p.setColor(C_TEXT);
            float ty = bx.centerY() - (p.descent() + p.ascent()) / 2;
            c.drawText("\u2715", bx.centerX(), ty, p);
            p.setTextSize(dp(13));
            float ty2 = bc.centerY() - (p.descent() + p.ascent()) / 2;
            c.drawText("Salin", bc.centerX(), ty2, p);
            p.setTextSize(dp(19));
            p.setColor(C_ON);
            float ty3 = bo.centerY() - (p.descent() + p.ascent()) / 2;
            c.drawText("\u2713", bo.centerX(), ty3, p);
            p.setFakeBoldText(false);

            // petunjuk singkat (kapsul tipis di atas/bawah kotak)
            String hint = "Atur kotak di teks \u2022 Salin = copy \u2022 \u2713 = tanya AI";
            p.setTextSize(dp(12));
            float tw = p.measureText(hint);
            float hy = Math.max(dp(56), r.top - dp(24));
            if (r.top < dp(90)) hy = Math.min(h - dp(60), r.bottom + dp(48) + dp(30));
            RectF hb = new RectF(w / 2 - tw / 2 - dp(12), hy - dp(16), w / 2 + tw / 2 + dp(12), hy + dp(8));
            p.setColor(0x99000000);
            c.drawRoundRect(hb, dp(12), dp(12), p);
            p.setColor(0xE6FFFFFF);
            c.drawText(hint, w / 2, hy, p);
        }

        private boolean near(float x, float y, float cx, float cy) {
            float t = dp(32);
            return Math.abs(x - cx) < t && Math.abs(y - cy) < t;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getRawX();
            float y = e.getRawY();
            int sw = screenW();
            int sh = screenH();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    lastX = x;
                    lastY = y;
                    drag = 0;
                    pressBtn = 0;
                    RectF bar = barRect();
                    if (bar.contains(x,
