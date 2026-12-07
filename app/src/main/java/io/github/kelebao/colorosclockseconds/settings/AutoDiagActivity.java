package io.github.kelebao.colorosclockseconds.settings;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import io.github.kelebao.colorosclockseconds.BuildConfig;
import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;

/** vc642: debug 专用前台自动诊断入口。 */
public final class AutoDiagActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!BuildConfig.DEBUG) {
            finish();
            return;
        }
        try {
            Intent it = new Intent(ClockSecondsConfig.ACTION_AUTO_DIAG);
            it.setPackage(getPackageName());
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                finish();
            }
        }, 25000L);
    }
}
