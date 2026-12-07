package io.github.kelebao.colorosclockseconds.settings;

import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;

import org.json.JSONObject;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import io.github.kelebao.colorosclockseconds.BuildConfig;
import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;

/**
 * vc638: debug 专用无界面自动诊断。
 *
 * <p>用法：adb broadcast ACTION_AUTO_DIAG。接收器向 SystemUI 连续发起两次
 * RUN_DIAGNOSTIC：第一次让模块抓取电池/锁屏快照，第二次把带快照的 JSON 回传；
 * 随后直接写入 Download/ClockSeconds，无需在设置页找按钮。</p>
 */
public final class AutoDiagReceiver extends BroadcastReceiver {
    private static final String TAG = "ClockSecondsAutoDiag";
    private static final long TIMEOUT_MS = 15000L;

    private PendingResult pending;
    private Context app;
    private boolean finished;
    private int resultCount;
    private String firstJson;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver response = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (finished || !ClockSecondsConfig.ACTION_DIAG_RESULT.equals(intent.getAction())) {
                return;
            }
            String json = intent.getStringExtra(ClockSecondsConfig.EXTRA_DIAG_JSON);
            if (json == null) return;
            resultCount++;
            if (resultCount == 1) {
                firstJson = json;
                sendRun(app);
            } else {
                save(app, json);
                finish();
            }
        }
    };

    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            if (finished) return;
            if (firstJson != null) {
                save(app, firstJson);
            } else {
                saveTimeout(app);
            }
            finish();
        }
    };

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!BuildConfig.DEBUG
                || !ClockSecondsConfig.ACTION_AUTO_DIAG.equals(intent.getAction())) {
            return;
        }
        app = context.getApplicationContext();
        pending = goAsync();
        try {
            IntentFilter filter = new IntentFilter(ClockSecondsConfig.ACTION_DIAG_RESULT);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(response, filter, null, null, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(response, filter);
            }
        } catch (Throwable t) {
            Log.w(TAG, "register result receiver failed", t);
        }
        // vc641: 与设置页按钮一致，先等 SystemUI setText hook 完成 receiver 注册再发。
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!finished) sendRun(app);
            }
        }, 3000L);
        handler.postDelayed(timeout, TIMEOUT_MS);
    }

    private static void sendRun(Context context) {
        try {
            Intent it = new Intent(ClockSecondsConfig.ACTION_AUTO_RUN_DIAGNOSTIC);
            it.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
            context.sendBroadcast(it);
        } catch (Throwable t) {
            Log.w(TAG, "send RUN_DIAGNOSTIC failed", t);
        }
    }

    private void finish() {
        if (finished) return;
        finished = true;
        handler.removeCallbacks(timeout);
        try {
            app.unregisterReceiver(response);
        } catch (Throwable ignored) {
        }
        if (pending != null) {
            pending.finish();
            pending = null;
        }
    }

    private static String safeFileName(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            b.append(Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.' ? c : '_');
        }
        return b.toString();
    }

    private static void save(Context context, String json) {
        try {
            String model = safeFileName(Build.MODEL);
            String version = safeFileName(BuildConfig.VERSION_NAME);
            String time = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault())
                    .format(new Date());
            String name = time + "-vc" + BuildConfig.VERSION_CODE + "-" + version
                    + "-ClockSeconds-" + model + "-AUTO.txt";
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/ClockSeconds");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            ContentResolver cr = context.getContentResolver();
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("insert failed");
            OutputStream os = cr.openOutputStream(uri);
            if (os == null) throw new IllegalStateException("openOutputStream failed");
            try {
                os.write(json.getBytes("UTF-8"));
                os.flush();
            } finally {
                os.close();
            }
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, values, null, null);
            Log.i(TAG, "saved " + name);
        } catch (Throwable t) {
            Log.e(TAG, "save diagnostic failed", t);
        }
    }

    private static void saveTimeout(Context context) {
        try {
            JSONObject o = new JSONObject();
            o.put("diagnosticType", "auto-timeout");
            o.put("moduleResponded", false);
            o.put("timestamp", System.currentTimeMillis());
            o.put("appVersion", BuildConfig.VERSION_NAME);
            o.put("appVersionCode", BuildConfig.VERSION_CODE);
            save(context, o.toString());
        } catch (Throwable t) {
            Log.e(TAG, "save timeout failed", t);
        }
    }
}
