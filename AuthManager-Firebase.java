package com.autoanswer.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * AuthManager versi Firebase Realtime Database
 *
 * - Login hanya dengan Username + Password yang dibuat admin di website
 * - Cek ke Firebase Realtime Database
 * - Binding device + blacklist + global enable/disable
 * - Mengirim IP & Device ID saat login berhasil
 *
 * Database structure:
 *   users/{username} = { password, active, note, lastLogin, lastDevice, lastIp, ... }
 *   blacklist/{deviceId} = { reason, addedAt }
 *   settings = { enabled, maxDevices }
 *   devices/{deviceId} = { username, ip, location, lastSeen }
 *   apikeys/{id} = { provider: "groq"|"gemini", label, key, active, addedAt }
 */
public final class AuthManager {

    private static final String TAG = "AuthManager";
    private static final String PREFS = "cfg";

    // Firebase Realtime Database
    private static final String DB_URL = "https://vault-929d6-default-rtdb.firebaseio.com";

    // Cache API key dari admin panel (SharedPreferences "cfg")
    private static final String KEY_GROQ = "remote_groq_keys";
    private static final String KEY_GEMINI = "remote_gemini_keys";
    private static final String KEY_SYNC_AT = "remote_keys_at";

    private static final long CHECK_INTERVAL_MS = 5 * 60 * 1000L; // 5 menit

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());

    private AuthManager() {}

    public static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Device ID unik per perangkat */
    public static String getDeviceId(Context c) {
        String id = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
        return id != null ? id : "unknown";
    }

    public static boolean isLoggedIn(Context c) {
        SharedPreferences p = prefs(c);
        return p.getBoolean("auth_logged", false)
                && p.getString("auth_user", "").length() > 0;
    }

    public static String getLoggedUsername(Context c) {
        return prefs(c).getString("auth_user", "");
    }

    public static String getBoundDeviceId(Context c) {
        return prefs(c).getString("auth_device", "");
    }

    public interface LoginCallback {
        void onResult(boolean success, String message);
    }

    /**
     * Login dengan username + password.
     * Mengecek ke Firebase Realtime Database.
     */
    public static void login(final Context c, final String username, final String password, final LoginCallback cb) {
        final Context app = c.getApplicationContext();
        final String user = username == null ? "" : username.trim().toLowerCase();
        final String pass = password == null ? "" : password.trim();
        final String deviceId = getDeviceId(app);

        if (user.length() < 3 || pass.length() < 4) {
            if (cb != null) cb.onResult(false, "Username / password terlalu pendek");
            return;
        }

        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    // 1. Cek global settings
                    JSONObject settings = getJson(DB_URL + "/settings.json");
                    if (settings != null && settings.has("enabled") && !settings.optBoolean("enabled", true)) {
                        postResult(cb, false, "Aplikasi sedang dinonaktifkan oleh admin");
                        return;
                    }

                    // 2. Cek blacklist device
                    JSONObject black = getJson(DB_URL + "/blacklist/" + urlEncode(deviceId) + ".json");
                    if (black != null && black.has("reason")) {
                        forceLogout(app, "Perangkat ini diblacklist: " + black.optString("reason", ""));
                        postResult(cb, false, "Perangkat ini diblacklist oleh admin");
                        return;
                    }

                    // 3. Ambil data user
                    JSONObject userData = getJson(DB_URL + "/users/" + urlEncode(user) + ".json");
                    if (userData == null || !userData.has("password")) {
                        postResult(cb, false, "Username tidak ditemukan");
                        return;
                    }

                    if (userData.optBoolean("active", true) == false) {
                        postResult(cb, false, "Akun ini dinonaktifkan oleh admin");
                        return;
                    }

                    String storedPass = userData.optString("password", "");
                    if (!storedPass.equals(pass)) {
                        postResult(cb, false, "Password salah");
                        return;
                    }

                    // 4. Login sukses → simpan lokal
                    SharedPreferences p = prefs(app);
                    p.edit()
                            .putBoolean("auth_logged", true)
                            .putString("auth_user", user)
                            .putString("auth_device", deviceId)
                            .putLong("auth_login_at", System.currentTimeMillis())
                            .remove("auth_block_reason")
                            .apply();

                    // 5. Update last login + device di database (best effort)
                    String ip = getPublicIp();
                    long now = System.currentTimeMillis();

                    // Update user
                    JSONObject updateUser = new JSONObject();
                    updateUser.put("lastLogin", now);
                    updateUser.put("lastDevice", deviceId);
                    updateUser.put("lastIp", ip != null ? ip : "");
                    patchJson(DB_URL + "/users/" + urlEncode(user) + ".json", updateUser);

                    // Update devices node
                    JSONObject deviceInfo = new JSONObject();
                    deviceInfo.put("username", user);
                    deviceInfo.put("ip", ip != null ? ip : "");
                    deviceInfo.put("lastSeen", now);
                    deviceInfo.put("deviceId", deviceId);
                    putJson(DB_URL + "/devices/" + urlEncode(deviceId) + ".json", deviceInfo);

                    // 6. Ambil API key dari admin panel (best effort)
                    try { fetchApiKeys(app); } catch (Exception ignored) {}

                    postResult(cb, true, "Login berhasil");

                } catch (Exception e) {
                    Log.e(TAG, "login error", e);
                    postResult(cb, false, "Gagal terhubung ke server: " + e.getMessage());
                }
            }
        });
    }

    public static void logout(Context c) {
        prefs(c).edit()
                .putBoolean("auth_logged", false)
                .remove("auth_user")
                .remove(KEY_GROQ)
                .remove(KEY_GEMINI)
                .apply();
    }

    public static void forceLogout(Context c, String reason) {
        prefs(c).edit()
                .putBoolean("auth_logged", false)
                .putString("auth_block_reason", reason != null ? reason : "Diblokir oleh admin")
                .remove(KEY_GROQ)
                .remove(KEY_GEMINI)
                .apply();
    }

    public static String getBlockReason(Context c) {
        return prefs(c).getString("auth_block_reason", "");
    }

    public static void clearBlockReason(Context c) {
        prefs(c).edit().remove("auth_block_reason").apply();
    }

    public interface CheckCallback {
        void onResult(boolean allowed, String message);
    }

    /**
     * Cek berkala: apakah masih boleh dipakai (blacklist / global disabled / akun nonaktif)
     */
    public static void checkRemoteAsync(final Context c, final CheckCallback cb) {
        final Context app = c.getApplicationContext();
        if (!isLoggedIn(app)) {
            if (cb != null) main.post(new Runnable() {
                @Override public void run() { cb.onResult(false, "Belum login"); }
            });
            return;
        }

        final String user = getLoggedUsername(app);
        final String deviceId = getDeviceId(app);

        executor.execute(new Runnable() { @Override public void run() {
            try {
                // Global
                JSONObject settings = getJson(DB_URL + "/settings.json");
                if (settings != null && settings.has("enabled") && !settings.optBoolean("enabled", true)) {
                    forceLogout(app, "Aplikasi dinonaktifkan oleh admin");
                    postCheck(cb, false, "Aplikasi dinonaktifkan oleh admin");
                    return;
                }

                // Blacklist
                JSONObject black = getJson(DB_URL + "/blacklist/" + urlEncode(deviceId) + ".json");
                if (black != null && black.has("reason")) {
                    forceLogout(app, "Perangkat diblacklist: " + black.optString("reason", ""));
                    postCheck(cb, false, "Perangkat ini diblacklist");
                    return;
                }

                // User masih aktif?
                JSONObject userData = getJson(DB_URL + "/users/" + urlEncode(user) + ".json");
                if (userData == null || !userData.has("password")) {
                    forceLogout(app, "Akun tidak ditemukan");
                    postCheck(cb, false, "Akun tidak ditemukan");
                    return;
                }
                if (userData.optBoolean("active", true) == false) {
                    forceLogout(app, "Akun dinonaktifkan oleh admin");
                    postCheck(cb, false, "Akun dinonaktifkan");
                    return;
                }

                // Update lastSeen (best effort)
                String ip = getPublicIp();
                JSONObject deviceInfo = new JSONObject();
                deviceInfo.put("username", user);
                deviceInfo.put("ip", ip != null ? ip : "");
                deviceInfo.put("lastSeen", System.currentTimeMillis());
                deviceInfo.put("deviceId", deviceId);
                putJson(DB_URL + "/devices/" + urlEncode(deviceId) + ".json", deviceInfo);

                // Perbarui API key dari admin panel
                try { fetchApiKeys(app); } catch (Exception e) { Log.w(TAG, "sync keys: " + e.getMessage()); }

                prefs(app).edit().putLong("auth_last_check", System.currentTimeMillis()).apply();
                postCheck(cb, true, "OK");

            } catch (Exception e) {
                Log.e(TAG, "checkRemote error", e);
                // Offline → jangan force logout
                postCheck(cb, true, "Offline, skip check");
            }
        }});
    }

    /** Mulai pengecekan berkala */
    public static void startPeriodicCheck(final Context c) {
        final Context app = c.getApplicationContext();
        main.post(new Runnable() {
            @Override
            public void run() {
                if (isLoggedIn(app)) {
                    checkRemoteAsync(app, null);
                }
                main.postDelayed(this, CHECK_INTERVAL_MS);
            }
        });
    }

    // ===================== API KEY DARI ADMIN PANEL =====================

    public interface SyncCallback {
        void onResult(boolean ok, String message);
    }

    /** Ambil daftar API key aktif dari Firebase (apikeys/) lalu simpan di cache lokal. Dipanggil di thread background. */
    private static void fetchApiKeys(Context app) throws Exception {
        JSONObject all = getJson(DB_URL + "/apikeys.json");
        ArrayList<String> ids = new ArrayList<String>();
        if (all != null) {
            Iterator<String> it = all.keys();
            while (it.hasNext()) ids.add(it.next());
            Collections.sort(ids); // urutan stabil supaya pembagian key antar perangkat konsisten
        }
        JSONArray groq = new JSONArray();
        JSONArray gemini = new JSONArray();
        for (String id : ids) {
            JSONObject o = all.optJSONObject(id);
            if (o == null) continue;
            if (!o.optBoolean("active", true)) continue;
            String key = o.optString("key", "").trim();
            if (key.length() == 0) continue;
            String prov = o.optString("provider", "").trim().toLowerCase();
            if (prov.equals("groq")) groq.put(key);
            else if (prov.equals("gemini")) gemini.put(key);
        }
        prefs(app).edit()
                .putString(KEY_GROQ, groq.toString())
                .putString(KEY_GEMINI, gemini.toString())
                .putLong(KEY_SYNC_AT, System.currentTimeMillis())
                .apply();
    }

    /** Sinkronkan API key sekarang (async). Hasil dikirim ke main thread. */
    public static void syncApiKeys(final Context c, final SyncCallback cb) {
        final Context app = c.getApplicationContext();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                String err = null;
                try {
                    fetchApiKeys(app);
                } catch (Exception e) {
                    err = String.valueOf(e.getMessage());
                    Log.w(TAG, "syncApiKeys failed: " + err);
                }
                if (cb == null) return;
                final boolean ok = err == null;
                final String msg = ok ? "OK" : err;
                main.post(new Runnable() {
                    @Override public void run() { cb.onResult(ok, msg); }
                });
            }
        });
    }

    private static String pick(Context c, String prefKey) {
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(prefKey, "[]"));
            int n = arr.length();
            if (n == 0) return "";
            // tiap perangkat memakai satu key tetap -> beban terbagi rata
            int idx = Math.abs(getDeviceId(c).hashCode() % n);
            return arr.optString(idx, "").trim();
        } catch (Exception e) {
            return "";
        }
    }

    public static String getGroqKey(Context c) {
        return pick(c, KEY_GROQ);
    }

    public static String getGeminiKey(Context c) {
        return pick(c, KEY_GEMINI);
    }

    public static int getKeyCount(Context c, boolean groq) {
        try {
            return new JSONArray(prefs(c).getString(groq ? KEY_GROQ : KEY_GEMINI, "[]")).length();
        } catch (Exception e) {
            return 0;
        }
    }

    public static long getKeysSyncedAt(Context c) {
        return prefs(c).getLong(KEY_SYNC_AT, 0L);
    }

    // ===================== HTTP HELPERS =====================

    private static JSONObject getJson(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(12000);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/json");

        int code = conn.getResponseCode();
        if (code == 404) return null;
        if (code != 200) throw new Exception("HTTP " + code);

        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        conn.disconnect();

        String body = sb.toString().trim();
        if (body.isEmpty() || body.equals("null")) return null;
        return new JSONObject(body);
    }

    private static void putJson(String urlStr, JSONObject data) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestMethod("PUT");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            byte[] bytes = data.toString().getBytes(StandardCharsets.UTF_8);
            conn.getOutputStream().write(bytes);
            conn.getResponseCode();
            conn.disconnect();
        } catch (Exception e) {
            Log.w(TAG, "putJson failed: " + e.getMessage());
        }
    }

    private static void patchJson(String urlStr, JSONObject data) {
        try {
            // Realtime Database supports PATCH
            HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestMethod("PATCH");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            byte[] bytes = data.toString().getBytes(StandardCharsets.UTF_8);
            conn.getOutputStream().write(bytes);
            conn.getResponseCode();
            conn.disconnect();
        } catch (Exception e) {
            Log.w(TAG, "patchJson failed: " + e.getMessage());
        }
    }

    private static String getPublicIp() {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL("https://api.ipify.org").openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            String ip = br.readLine();
            br.close();
            conn.disconnect();
            return ip != null ? ip.trim() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String urlEncode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static void postResult(final LoginCallback cb, final boolean success, final String msg) {
        if (cb == null) return;
        main.post(new Runnable() {
            @Override public void run() { cb.onResult(success, msg); }
        });
    }

    private static void postCheck(final CheckCallback cb, final boolean allowed, final String msg) {
        if (cb == null) return;
        main.post(new Runnable() {
            @Override public void run() { cb.onResult(allowed, msg); }
        });
    }
}
