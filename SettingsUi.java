package com.autoanswer.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ProgressBar;
import android.os.Handler;
import android.os.Looper;

/** Layar pengaturan dibuat lewat kode supaya proyek tidak bergantung pada editor view Sketchware. */
public class SettingsUi {

    private static final String LOGO_B64 = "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";
    private static int BG, CARD, FIELD, BORDER, TEXT, MUTED, ACCENT, BLUE, GREEN, RED, ORANGE, NEUTRAL, HINT;
    private static boolean DARK;

    /** Pilih tema: pilihan pengguna (cfg/theme_dark), kalau belum ada ikut tema sistem. */
    private static void applyTheme(Activity a) {
        SharedPreferences sp = a.getSharedPreferences("cfg", Activity.MODE_PRIVATE);
        boolean sys = (a.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        DARK = sp.getBoolean("theme_dark", sys);
        if (DARK) {
            BG = 0xFF0B0C10; CARD = 0xFF14161D; FIELD = 0xFF0E1015; BORDER = 0xFF262A36;
            TEXT = 0xFFF1F4FA; MUTED = 0xFF8F98AC; ACCENT = 0xFF4F8BFF; BLUE = 0xFF2563EB;
            GREEN = 0xFF16A34A; RED = 0xFFDC2626; ORANGE = 0xFFF59E0B; NEUTRAL = 0xFF2A2E3B; HINT = 0xFF5B6275;
        } else {
            BG = 0xFFF3F6FB; CARD = 0xFFFFFFFF; FIELD = 0xFFF5F8FC; BORDER = 0xFFD3DBE8;
            TEXT = 0xFF0F1B2D; MUTED = 0xFF5B6B82; ACCENT = 0xFF1D4ED8; BLUE = 0xFF1D4ED8;
            GREEN = 0xFF15803D; RED = 0xFFC62828; ORANGE = 0xFFB45309; NEUTRAL = 0xFF3F4A5A; HINT = 0xFF93A0B5;
        }
    }

    private static int dp(Activity a, int v) {
        return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static GradientDrawable rounded(Activity a, int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(a, radiusDp));
        return g;
    }

    private static int shade(int c, float f) {
        int r = Math.min(255, (int) (((c >> 16) & 0xFF) * f));
        int g = Math.min(255, (int) (((c >> 8) & 0xFF) * f));
        int b = Math.min(255, (int) ((c & 0xFF) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static GradientDrawable gradient(Activity a, int c1, int c2, int radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{c1, c2});
        g.setCornerRadius(dp(a, radiusDp));
        return g;
    }

    private static LinearLayout card(Activity a) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(a, 18), dp(a, 16), dp(a, 18), dp(a, 18));
        GradientDrawable bg = rounded(a, CARD, 8);
        bg.setStroke(dp(a, 1), BORDER);
        c.setBackground(bg);
        return c;
    }

    private static TextView label(Activity a, String s, float size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    private static EditText field(Activity a, String hint, String value, int inputType) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setText(value);
        e.setInputType(inputType);
        e.setTextColor(TEXT);
        e.setHintTextColor(HINT);
        e.setTypeface(Typeface.MONOSPACE);
        e.setTextSize(14f);
        e.setSingleLine(true);
        e.setPadding(dp(a, 12), dp(a, 10), dp(a, 12), dp(a, 10));
        GradientDrawable fb = rounded(a, FIELD, 6);
        fb.setStroke(dp(a, 1), BORDER);
        e.setBackground(fb);
        return e;
    }

    private static Button button(Activity a, String text, int color) {
        Button b = new Button(a);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(13f);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        GradientDrawable bbg = rounded(a, color, 6);
        bbg.setStroke(dp(a, 1), shade(color, 0.7f));
        b.setBackground(bbg);
        return b;
    }

    private static TextView heading(Activity a, String s) {
        return label(a, "$ " + s, 14f, TEXT, true);
    }

    private static void lightBars(Activity a) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                a.getWindow().setStatusBarColor(BG);
                a.getWindow().getDecorView().setSystemUiVisibility(DARK ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        } catch (Throwable ignored) {}
    }

    private static View logoView(final Activity a) {
        ImageView iv = new ImageView(a);
        try {
            byte[] d = android.util.Base64.decode(LOGO_B64, android.util.Base64.DEFAULT);
            iv.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(d, 0, d.length));
        } catch (Throwable ignored) {}
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(a, 12));
            }
        });
        iv.setClipToOutline(true);
        return iv;
    }

    private static Button themeButton(final Activity a) {
        Button b = button(a, DARK ? "\u2600 Terang" : "\u263E Gelap", NEUTRAL);
        b.setTextSize(12f);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(a, 12), dp(a, 7), dp(a, 12), dp(a, 7));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences sp = a.getSharedPreferences("cfg", Activity.MODE_PRIVATE);
                sp.edit().putBoolean("theme_dark", !DARK).apply();
                try { a.recreate(); } catch (Exception e) {
                    Intent i = a.getIntent();
                    a.finish();
                    a.startActivity(i);
                }
            }
        });
        return b;
    }

    private static LinearLayout.LayoutParams lp(Activity a, int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(a, l), dp(a, t), dp(a, r), dp(a, b));
        return p;
    }

    public static View build(final Activity a) {
        final SharedPreferences p = a.getSharedPreferences("cfg", Activity.MODE_PRIVATE);
        applyTheme(a);
        lightBars(a);
        if (!p.contains("g_key")) {
            p.edit().putString("g_key", GeminiClient.DEFAULT_KEY).apply();
        }
        if (!p.contains("q_key")) {
            p.edit().putString("q_key", GeminiClient.DEFAULT_GROQ_KEY).apply();
        }
        final int MW = LinearLayout.LayoutParams.MATCH_PARENT;
        final int WC = LinearLayout.LayoutParams.WRAP_CONTENT;

        // ===== AUTH GATE =====
        if (!AuthManager.isLoggedIn(a)) {
            return buildLogin(a);
        }
        // Cek remote di background
        AuthManager.checkRemoteAsync(a, new AuthManager.CheckCallback() {
            @Override
            public void onResult(boolean allowed, String message) {
                if (!allowed) {
                    Toast.makeText(a, message, Toast.LENGTH_LONG).show();
                    // Refresh UI ke login
                    try {
                        a.recreate();
                    } catch (Exception ignored) {}
                }
            }
        });

        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(a, 18), dp(a, 40), dp(a, 18), dp(a, 32));
        root.setBackgroundColor(BG);

        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        View logo = logoView(a);
        head.addView(logo, lp(a, dp(a, 44), dp(a, 44), 0, 0, 12, 0));
        LinearLayout headText = new LinearLayout(a);
        headText.setOrientation(LinearLayout.VERTICAL);
        headText.addView(label(a, "FLUX AI", 22f, TEXT, true));
        headText.addView(label(a, "# Groq (utama) + Gemini (cadangan)", 12f, MUTED, false));
        head.addView(headText, new LinearLayout.LayoutParams(0, WC, 1f));
        head.addView(themeButton(a), new LinearLayout.LayoutParams(WC, WC));
        root.addView(head, lp(a, MW, WC, 0, 0, 0, 14));
        View line = new View(a);
        line.setBackgroundColor(BORDER);
        root.addView(line, lp(a, MW, 1, 0, 0, 0, 16));

        // ---- Status layanan ----
        LinearLayout statusCard = card(a);
        final TextView statusTitle = label(a, "", 15f, TEXT, true);
        final TextView statusSub = label(a, "", 12f, MUTED, false);
        statusCard.addView(statusTitle);
        statusCard.addView(statusSub, lp(a, MW, WC, 0, 2, 0, 10));
        Button access = button(a, "Buka pengaturan Aksesibilitas", BLUE);
        access.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        statusCard.addView(access, lp(a, MW, WC, 0, 0, 0, 0));
        root.addView(statusCard, lp(a, MW, WC, 0, 0, 0, 14));

        // ---- Akun & Device ----
        LinearLayout authCard = card(a);
        authCard.addView(heading(a, "Akun terlogin"));
        authCard.addView(label(a, "User: " + AuthManager.getLoggedUsername(a), 13f, MUTED, false), lp(a, MW, WC, 0, 4, 0, 2));
        TextView devInfo = label(a, "Device: " + AuthManager.getDeviceId(a), 12f, MUTED, false);
        devInfo.setTextIsSelectable(true);
        authCard.addView(devInfo, lp(a, MW, WC, 0, 0, 0, 10));
        Button logoutBtn = button(a, "Keluar / Logout", RED);
        logoutBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AuthManager.logout(a);
                Toast.makeText(a, "Berhasil logout", Toast.LENGTH_SHORT).show();
                try { a.recreate(); } catch (Exception e) {
                    Intent i = a.getIntent();
                    a.finish();
                    a.startActivity(i);
                }
            }
        });
        authCard.addView(logoutBtn, lp(a, MW, WC, 0, 0, 0, 0));
        root.addView(authCard, lp(a, MW, WC, 0, 0, 0, 14));

        // ---- Tombol melayang ----
        LinearLayout floatCard = card(a);
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout rowText = new LinearLayout(a);
        rowText.setOrientation(LinearLayout.VERTICAL);
        rowText.addView(heading(a, "Tombol melayang"));
        rowText.addView(label(a, "Matikan untuk menghapus tombol AI dari layar", 12f, MUTED, false));
        row.addView(rowText, new LinearLayout.LayoutParams(0, WC, 1f));
        final Switch sw = new Switch(a);
        sw.setChecked(p.getBoolean("float_enabled", true));
        row.addView(sw);
        floatCard.addView(row);

        final Button show = button(a, "Munculkan tombol AI (jika disembunyikan)", NEUTRAL);
        show.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                p.edit().putBoolean("float_enabled", true).putBoolean("hidden", false).apply();
                sw.setChecked(true);
                Toast.makeText(a, AutoAnswerService.running
                        ? "Tombol AI dimunculkan"
                        : "Aktifkan layanan Aksesibilitas dulu", Toast.LENGTH_SHORT).show();
            }
        });
        floatCard.addView(show, lp(a, MW, WC, 0, 10, 0, 0));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                SharedPreferences.Editor ed = p.edit().putBoolean("float_enabled", checked);
                if (checked) ed.putBoolean("hidden", false);
                ed.apply();
                Toast.makeText(a, checked ? "Tombol melayang dinyalakan" : "Tombol melayang dimatikan",
                        Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(floatCard, lp(a, MW, WC, 0, 0, 0, 14));

        // ---- API ----
        LinearLayout apiCard = card(a);
        apiCard.addView(heading(a, "Pengaturan API"));
        apiCard.addView(label(a, "Groq dipakai lebih dulu. Kalau Groq gagal atau tidak bisa membaca gambar, otomatis pindah ke Gemini.", 12f, MUTED, false),
                lp(a, MW, WC, 0, 2, 0, 0));

        final EditText gkey = field(a, "Groq API key (utama)", p.getString("q_key", GeminiClient.DEFAULT_GROQ_KEY),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        apiCard.addView(gkey, lp(a, MW, WC, 0, 12, 0, 0));
        final EditText key = field(a, "Gemini API key (cadangan)", p.getString("g_key", GeminiClient.DEFAULT_KEY),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        apiCard.addView(key, lp(a, MW, WC, 0, 8, 0, 0));

        LinearLayout btnRow = new LinearLayout(a);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button save = button(a, "Simpan", GREEN);
        Button test = button(a, "Tes API", BLUE);
        btnRow.addView(save, lp(a, 0, WC, 0, 0, 4, 0));
        btnRow.addView(test, lp(a, 0, WC, 4, 0, 0, 0));
        ((LinearLayout.LayoutParams) save.getLayoutParams()).weight = 1f;
        ((LinearLayout.LayoutParams) test.getLayoutParams()).weight = 1f;
        apiCard.addView(btnRow, lp(a, MW, WC, 0, 12, 0, 0));

        final TextView testResult = label(a, "", 12f, MUTED, false);
        testResult.setVisibility(View.GONE);
        apiCard.addView(testResult, lp(a, MW, WC, 0, 10, 0, 0));
        root.addView(apiCard, lp(a, MW, WC, 0, 0, 0, 14));

        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                p.edit()
                        .putString("g_key", key.getText().toString().trim())
                        .putString("q_key", gkey.getText().toString().trim())
                        .apply();
                Toast.makeText(a, "Tersimpan", Toast.LENGTH_SHORT).show();
            }
        });

        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String k = key.getText().toString().trim();
                String gk = gkey.getText().toString().trim();
                final String useKey = k.length() == 0 ? GeminiClient.DEFAULT_KEY : k;
                final String useGroq = gk.length() == 0 ? GeminiClient.DEFAULT_GROQ_KEY : gk;
                testResult.setVisibility(View.VISIBLE);
                testResult.setTextColor(ORANGE);
                testResult.setText("Menguji koneksi...");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        String[] res;
                        try {
                            res = GeminiClient.test(useKey, useGroq, new GeminiClient.Progress() {
                                @Override
                                public void update(final String t) {
                                    a.runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            testResult.setText(t);
                                        }
                                    });
                                }
                            });
                        } catch (Throwable t) {
                            res = new String[]{"fail", "\u2717 Error: " + t, null};
                        }
                        final String[] r = res;
                        a.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                testResult.setTextColor("ok".equals(r[0]) ? GREEN : RED);
                                String msg = r[1];
                                if (r[2] != null) {
                                    p.edit().putString("g_model", r[2]).apply();
                                    msg += "\nModel tercepat otomatis dipilih & disimpan.";
                                }
                                testResult.setText(msg);
                            }
                        });
                    }
                }).start();
            }
        });

        // ---- Cara pakai ----
        LinearLayout helpCard = card(a);
        helpCard.addView(heading(a, "Cara pakai"));
        helpCard.addView(label(a,
                "1. Isi API key Groq (utama) dan Gemini (cadangan), lalu Simpan. Tekan Tes API untuk memastikan jalan.\n"
                        + "2. Aktifkan \"FLUX AI\" di Aksesibilitas.\n"
                        + "3. Tombol \"AI\" melayang muncul di layar:\n"
                        + "   \u2022 Ketuk 1x = tampilkan menu Manual / Auto Klik / Scan Teks / Salin Teks / Kalkulator\n"
                        + "   \u2022 Ketuk 3x = sembunyikan tombol AI\n"
                        + "   \u2022 Ketuk 2x di titik terakhir = munculkan lagi\n"
                        + "   \u2022 Geser = pindahkan tombol\n\n"
                        + "Mode:\n"
                        + "   \u2022 Manual: AI scan layar, jawabannya muncul di popup\n"
                        + "   \u2022 Auto Klik: AI scan lalu klik jawaban 1x (tanpa popup)\n"
                        + "   \u2022 Salin Teks: AI membaca semua teks di layar (termasuk teks di gambar) lalu menyalinnya ke clipboard\n"
                        + "   \u2022 Kalkulator: mode Dasar dan Ilmiah (sin, cos, tan, log, ln, akar, pangkat, faktorial). Header bisa ditarik\n"
                        + "   \u2022 Scan Teks: muncul kotak biru. Geser kotaknya, tarik sudut untuk mengubah ukuran sampai pas di soal, lalu tekan \u2713 (\u2715 = batal). \u2713 = tanya Google AI, Salin = salin teks di dalam kotak. Di popup ada tab Google untuk pencarian biasa\n\n"

                        + "Soal tanpa pilihan ganda tetap dijawab (jawabannya tampil di popup).\n\n"
                        + "AI memakai Groq lebih dulu. Kalau Groq gagal atau tidak bisa membaca gambar, otomatis pindah ke Gemini.\n\n"
                        + "Android 13+: kalau Aksesibilitas abu-abu, buka Info Aplikasi > menu titik tiga > "
                        + "Izinkan pengaturan terbatas.", 12f, MUTED, false), lp(a, MW, WC, 0, 8, 0, 0));
        root.addView(helpCard, lp(a, MW, WC, 0, 0, 0, 0));

        final ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        sv.addView(root);

        // Perbarui status layanan secara berkala selama layar terbuka
        final Runnable poll = new Runnable() {
            @Override
            public void run() {
                boolean on = AutoAnswerService.running;
                statusTitle.setText(on ? "[ ON ] Layanan aktif" : "[ OFF ] Layanan belum aktif");
                statusTitle.setTextColor(on ? GREEN : RED);
                String pop;
                if (!p.getBoolean("float_enabled", true)) pop = "Tombol melayang: dimatikan";
                else if (p.getBoolean("hidden", false)) pop = "Tombol melayang: disembunyikan (ketuk 2x di titik terakhir)";
                else pop = "Tombol melayang: tampil";
                statusSub.setText(on ? pop : "Aktifkan \"FLUX AI\" di pengaturan Aksesibilitas");
                if (sv.isAttachedToWindow()) sv.postDelayed(this, 1000);
            }
        };
        sv.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                v.post(poll);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
            }
        });
        poll.run();
        return sv;
    }

    /** Layar login sederhana. */
    private static View buildLogin(final Activity a) {
        lightBars(a);
        final int MW = LinearLayout.LayoutParams.MATCH_PARENT;
        final int WC = LinearLayout.LayoutParams.WRAP_CONTENT;

        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(a, 24), dp(a, 60), dp(a, 24), dp(a, 28));
        root.setBackgroundColor(BG);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(WC, WC);
        tp.gravity = Gravity.END;
        tp.bottomMargin = dp(a, 20);
        root.addView(themeButton(a), tp);

        View logo = logoView(a);
        root.addView(logo, lp(a, dp(a, 64), dp(a, 64), 0, 0, 0, 16));

        root.addView(label(a, "FLUX AI", 24f, TEXT, true), lp(a, MW, WC, 0, 0, 0, 4));
        root.addView(label(a, "# Login diperlukan", 13f, MUTED, false), lp(a, MW, WC, 0, 0, 0, 28));

        LinearLayout card = card(a);
        card.addView(label(a, "Username", 13f, MUTED, false));
        final EditText user = field(a, "username", "", InputType.TYPE_CLASS_TEXT);
        card.addView(user, lp(a, MW, WC, 0, 4, 0, 12));

        card.addView(label(a, "Password", 13f, MUTED, false));
        final EditText pass = field(a, "••••••••", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(pass, lp(a, MW, WC, 0, 4, 0, 16));

        final TextView err = label(a, "", 12f, RED, false);
        err.setVisibility(View.GONE);
        card.addView(err, lp(a, MW, WC, 0, 0, 0, 8));

        final Button btn = button(a, "Masuk", BLUE);
        card.addView(btn, lp(a, MW, WC, 0, 0, 0, 0));
        root.addView(card, lp(a, MW, WC, 0, 0, 0, 20));

        // Device ID info
        LinearLayout info = card(a);
        info.addView(label(a, "Device ID perangkat ini", 13f, MUTED, false));
        TextView devId = label(a, AuthManager.getDeviceId(a), 12f, TEXT, false);
        devId.setTextIsSelectable(true);
        info.addView(devId, lp(a, MW, WC, 0, 4, 0, 8));
        info.addView(label(a, "Kirim Device ID ini ke admin jika akun dibatasi / ingin di-whitelist.", 11f, MUTED, false));
        root.addView(info, lp(a, MW, WC, 0, 0, 0, 0));

        String reason = AuthManager.getBlockReason(a);
        if (reason != null && reason.length() > 0) {
            err.setText(reason);
            err.setVisibility(View.VISIBLE);
        }

        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                err.setVisibility(View.GONE);
                btn.setEnabled(false);
                btn.setText("Memeriksa...");
                final String u = user.getText().toString().trim();
                final String p = pass.getText().toString().trim();
                AuthManager.login(a, u, p, new AuthManager.LoginCallback() {
                    @Override
                    public void onResult(boolean success, String message) {
                        btn.setEnabled(true);
                        btn.setText("Masuk");
                        if (success) {
                            AuthManager.clearBlockReason(a);
                            Toast.makeText(a, "Login berhasil", Toast.LENGTH_SHORT).show();
                            try {
                                a.recreate();
                            } catch (Exception e) {
                                Intent i = a.getIntent();
                                a.finish();
                                a.startActivity(i);
                            }
                        } else {
                            err.setText(message);
                            err.setVisibility(View.VISIBLE);
                            Toast.makeText(a, message, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        });

        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        sv.addView(root);
        return sv;
    }

}
