package io.github.kelebao.colorosclockseconds.settings;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.res.TypedArray;
import android.view.View;
import android.view.Window;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.RemoteViews;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;
import io.github.kelebao.colorosclockseconds.R;
import io.github.kelebao.colorosclockseconds.widget.DesktopClockWidgetProvider;
import io.github.kelebao.colorosclockseconds.widget.WeatherClockWidgetProvider;
import io.github.kelebao.colorosclockseconds.widget.WeatherFetcher;

/** vc435：天气组件的定位授权 / 预览页。只有系统定位，没有城市手选。 */
public class WeatherWidgetActivity extends Activity {
    private static final int REQ_LOCATION = 4301;
    private static final long LOCATE_TIMEOUT_MS = 10_000L;
    private static final int WEATHER_RETRY_MAX = 2;
    private static final long WEATHER_RETRY_DELAY_MS = 600L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable pendingPreviewDraw = this::redrawPreview;
    private boolean weatherRefreshing;
    private Runnable pendingWeatherRetry;
    private TextView statusView;
    private FrameLayout cardHolder;
    private FrameLayout coastHolder;
    private FrameLayout limeHolder;
    private FrameLayout treeHolder;
    private FrameLayout desktopHolder;
    private LocationManager locationManager;
    private LocationListener activeListener;
    private final Runnable locateTimeout = () -> {
        if (isFinishing() || isDestroyed()) return;
        stopLocationUpdates();
        statusView.setText(R.string.weather_widget_failed);
        schedulePreviewDrawOnce();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.activity_weather_widget);
        statusView = findViewById(R.id.weather_preview_status);
        desktopHolder = findViewById(R.id.weather_preview_desktop_holder);
        cardHolder = findViewById(R.id.weather_preview_card_holder);
        coastHolder = findViewById(R.id.weather_preview_coast_holder);
        limeHolder = findViewById(R.id.weather_preview_lime_holder);
        treeHolder = findViewById(R.id.weather_preview_tree_holder);
        ViewGroup toolbar = findViewById(R.id.weather_preview_toolbar);
        ImageButton back = findViewById(R.id.weather_preview_back);
        Button locate = findViewById(R.id.weather_preview_locate);
        Button refresh = findViewById(R.id.weather_preview_refresh);
        View dividerStart = findViewById(R.id.weather_preview_divider_start);
        View dividerEnd = findViewById(R.id.weather_preview_divider_end);
        stylePreviewToolbar(toolbar, back, locate, refresh, dividerStart, dividerEnd);
        back.setOnClickListener(v -> finish());
        locate.setOnClickListener(v -> requestLocation());
        refresh.setOnClickListener(v -> refreshWeatherWithRetry(WEATHER_RETRY_MAX));
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        schedulePreviewDrawOnce();
        if (getIntent() != null
                && getIntent().getBooleanExtra(WeatherClockWidgetProvider.EXTRA_REQUEST_LOCATION, false)) {
            requestLocation();
        }
        if (getIntent() != null && "pin".equals(getIntent().getStringExtra("action"))) {
            WeatherClockWidgetProvider.requestPin(this);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(pendingPreviewDraw);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(pendingPreviewDraw);
        handler.removeCallbacks(locateTimeout);
        if (pendingWeatherRetry != null) handler.removeCallbacks(pendingWeatherRetry);
        stopLocationUpdates();
        super.onDestroy();
    }

    private boolean hasPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocation() {
        if (!hasPermission()) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOCATION);
            return;
        }
        locateNow();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_LOCATION) return;
        if (hasPermission()) {
            locateNow();
        } else {
            Toast.makeText(this, R.string.weather_widget_failed, Toast.LENGTH_SHORT).show();
            statusView.setText(R.string.weather_widget_failed);
        }
    }

    private void locateNow() {
        if (locationManager == null || !hasPermission()) {
            statusView.setText(R.string.weather_widget_failed);
            return;
        }
        statusView.setText(R.string.weather_widget_locating);
        Location best = null;
        for (String provider : new String[]{
                LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER}) {
            try {
                Location candidate = locationManager.getLastKnownLocation(provider);
                if (candidate != null && (best == null
                        || candidate.getTime() > best.getTime())) best = candidate;
            } catch (Throwable ignored) {
            }
        }
        if (best != null) {
            onLocated(best);
            return;
        }
        stopLocationUpdates();
        activeListener = new LocationListener() {
            @Override public void onLocationChanged(Location location) { onLocated(location); }
            @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
            @Override public void onProviderEnabled(String provider) {}
            @Override public void onProviderDisabled(String provider) {}
        };
        try {
            String provider = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                    ? LocationManager.NETWORK_PROVIDER : LocationManager.GPS_PROVIDER;
            locationManager.requestSingleUpdate(provider, activeListener, Looper.getMainLooper());
            handler.removeCallbacks(locateTimeout);
            handler.postDelayed(locateTimeout, LOCATE_TIMEOUT_MS);
        } catch (Throwable t) {
            stopLocationUpdates();
            statusView.setText(R.string.weather_widget_failed);
        }
    }

    private void stopLocationUpdates() {
        handler.removeCallbacks(locateTimeout);
        if (locationManager != null && activeListener != null) {
            try { locationManager.removeUpdates(activeListener); } catch (Throwable ignored) {}
            activeListener = null;
        }
    }

    private void onLocated(Location location) {
        if (location == null || isFinishing() || isDestroyed()) return;
        stopLocationUpdates();
        WeatherFetcher.prefs(this).edit()
                .putString(WeatherFetcher.KEY_LAT, String.valueOf(location.getLatitude()))
                .putString(WeatherFetcher.KEY_LON, String.valueOf(location.getLongitude()))
                .putLong(WeatherFetcher.KEY_LOCATED_AT, System.currentTimeMillis())
                .apply();
        refreshWeatherWithRetry(WEATHER_RETRY_MAX, false);
        WeatherClockWidgetProvider.refreshAll(this);
        io.github.kelebao.colorosclockseconds.widget.LimeWeatherClockWidgetProvider.refreshAll(this);
        io.github.kelebao.colorosclockseconds.widget.AutumnTreeClockWidgetProvider.refreshAll(this);
        schedulePreviewDrawOnce();
    }

    private void refreshWeatherWithRetry(int retriesLeft) {
        refreshWeatherWithRetry(retriesLeft, true);
    }

    private void refreshWeatherWithRetry(int retriesLeft, boolean redrawWhenDone) {
        if (isFinishing() || isDestroyed() || weatherRefreshing) return;
        if (!WeatherFetcher.hasLocation(this)) {
            requestLocation();
            return;
        }
        if (pendingWeatherRetry != null) {
            handler.removeCallbacks(pendingWeatherRetry);
            pendingWeatherRetry = null;
        }
        weatherRefreshing = true;
        refreshWeatherAttempt(retriesLeft, redrawWhenDone);
    }

    private void refreshWeatherAttempt(final int retriesLeft, final boolean redrawWhenDone) {
        if (isFinishing() || isDestroyed()) {
            weatherRefreshing = false;
            return;
        }
        if (retriesLeft < WEATHER_RETRY_MAX) {
            statusView.setText(getString(R.string.weather_preview_retrying,
                    WEATHER_RETRY_MAX - retriesLeft, WEATHER_RETRY_MAX));
        } else {
            statusView.setText(R.string.weather_preview_refreshing);
        }
        WeatherFetcher.fetchIfNeeded(this, true, () -> {
            if (isFinishing() || isDestroyed()) {
                weatherRefreshing = false;
                return;
            }
            String error = WeatherFetcher.error(this);
            if (error != null && !error.isEmpty() && retriesLeft > 0) {
                pendingWeatherRetry = () -> refreshWeatherAttempt(retriesLeft - 1, redrawWhenDone);
                handler.postDelayed(pendingWeatherRetry, WEATHER_RETRY_DELAY_MS);
            } else {
                weatherRefreshing = false;
                if (redrawWhenDone) {
                    schedulePreviewDrawOnce();
                } else {
                    updateStatus();
                }
            }
        });
    }

    /** 两张卡都用组件自己的 RemoteViews 渲染，预览与实际桌面效果同源。 */
    private void redrawPreview() {
        if (isFinishing() || isDestroyed()) return;
        drawPreviews();
        updateStatus();
    }

    private void schedulePreviewDrawOnce() {
        handler.removeCallbacks(pendingPreviewDraw);
        handler.post(pendingPreviewDraw);
    }

    private void drawPreviews() {
        if (isFinishing() || isDestroyed()) return;
        int widthPx = cardHolder != null ? cardHolder.getWidth() : 0;
        if (widthPx <= 0 && desktopHolder != null) widthPx = desktopHolder.getWidth();
        if (widthPx <= 0) {
            widthPx = getResources().getDisplayMetrics().widthPixels
                    - Math.round(40 * getResources().getDisplayMetrics().density);
        }
        float density = getResources().getDisplayMetrics().density;
        int desktopHeightPx = Math.round(widthPx * 0.36f);
        int weatherHeightPx = Math.round(widthPx * 0.47f);
        int coastHeightPx = Math.round(widthPx * 0.41f);
        int limeHeightPx = Math.round(widthPx * 0.42f);
        int treeHeightPx = Math.round(widthPx * 0.52f);
        drawCard(desktopHolder, widthPx, desktopHeightPx,
                DesktopClockWidgetProvider.buildPreviewViews(this,
                        Math.round(widthPx / density), Math.round(desktopHeightPx / density)));
        drawCard(cardHolder, widthPx, weatherHeightPx,
                WeatherClockWidgetProvider.buildViews(this,
                        Math.round(widthPx / density), Math.round(weatherHeightPx / density)));
        drawCard(coastHolder, widthPx, coastHeightPx,
                io.github.kelebao.colorosclockseconds.widget.CoastTicketWidgetProvider.buildViews(
                        this, Math.round(widthPx / density), Math.round(coastHeightPx / density)));
        drawCard(limeHolder, widthPx, limeHeightPx,
                io.github.kelebao.colorosclockseconds.widget.LimeWeatherClockWidgetProvider.buildPreviewViews(
                        this, Math.round(widthPx / density), Math.round(limeHeightPx / density)));
        drawCard(treeHolder, widthPx, treeHeightPx,
                io.github.kelebao.colorosclockseconds.widget.AutumnTreeClockWidgetProvider.buildPreviewViews(
                        this, Math.round(widthPx / density), Math.round(treeHeightPx / density)), 28f);
    }

    private void stylePreviewToolbar(ViewGroup toolbar, ImageButton back,
                                     Button locate, Button refresh,
                                     View dividerStart, View dividerEnd) {
        float density = getResources().getDisplayMetrics().density;
        int background = resolveThemeColor(android.R.attr.colorBackground, 0xFF20203A);
        int strokeBase = resolveThemeColor(android.R.attr.colorControlNormal, 0xFFECEAFF);

        GradientDrawable bar = new GradientDrawable();
        bar.setColor(background);
        bar.setCornerRadius(18f * density);
        bar.setStroke(Math.max(1, Math.round(density)), ToolbarTint.withAlpha(strokeBase, 0x1A));
        toolbar.setBackground(bar);

        int backBase = resolveThemeColor(android.R.attr.colorControlNormal, 0xFF8FE3D2);
        int actionBase = resolveThemeColor(android.R.attr.colorAccent, 0xFF8FE3D2);
        int[] backColors = ToolbarTint.colorsFor(backBase, background);
        int[] actionColors = ToolbarTint.colorsFor(actionBase, background);
        ColorStateList backTint = toolbarStateList(backColors);
        ColorStateList actionTint = toolbarStateList(actionColors);

        int divider = ToolbarTint.withAlpha(actionColors[0], 0x33);
        dividerStart.setBackgroundColor(divider);
        dividerEnd.setBackgroundColor(divider);

        back.setBackground(toolbarRipple(backColors[0], density, true, false, 0));
        back.setImageTintList(backTint);
        back.setScaleType(ImageButton.ScaleType.CENTER_INSIDE);
        back.setPadding(12, 12, 12, 12);

        stylePreviewToolbarButton(locate, false, density, actionTint, actionColors[0], false);
        stylePreviewToolbarButton(refresh, true, density, actionTint, actionColors[0], true);
    }

    private int resolveThemeColor(int attr, int fallback) {
        TypedArray a = obtainStyledAttributes(new int[]{attr});
        try {
            return a.getColor(0, fallback);
        } finally {
            a.recycle();
        }
    }

    private ColorStateList toolbarStateList(int[] colors) {
        return new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_pressed},
                        new int[]{-android.R.attr.state_enabled},
                        new int[]{}
                },
                new int[]{colors[1], colors[2], colors[0]});
    }

    private RippleDrawable toolbarRipple(int color, float density,
                                         boolean oval, boolean rightOnly, int contentAlpha) {
        GradientDrawable content = new GradientDrawable();
        if (oval) {
            content.setShape(GradientDrawable.OVAL);
        } else if (rightOnly) {
            float radius = 18f * density;
            content.setCornerRadii(new float[]{0f, 0f, radius, radius,
                    radius, radius, 0f, 0f});
        } else {
            content.setCornerRadius(0f);
        }
        content.setColor(ToolbarTint.withAlpha(color, contentAlpha));
        ColorStateList rippleColors = new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_pressed},
                        new int[]{}
                },
                new int[]{ToolbarTint.withAlpha(color, 0x40), Color.TRANSPARENT});
        GradientDrawable mask = new GradientDrawable();
        if (oval) {
            mask.setShape(GradientDrawable.OVAL);
        } else if (rightOnly) {
            float radius = 18f * density;
            mask.setCornerRadii(new float[]{0f, 0f, radius, radius,
                    radius, radius, 0f, 0f});
        } else {
            mask.setCornerRadius(0f);
        }
        mask.setColor(ToolbarTint.withAlpha(color, 0xFF));
        return new RippleDrawable(rippleColors, content, mask);
    }

    private void stylePreviewToolbarButton(Button button, boolean emphasized, float density,
                                           ColorStateList tint, int baseColor, boolean rightOnly) {
        button.setTextColor(tint);
        button.setCompoundDrawableTintList(tint);
        button.setTextSize(14f);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setAllCaps(false);
        button.setBackground(toolbarRipple(baseColor, density, false, rightOnly,
                emphasized ? 0x1A : 0));
    }

    private void drawCard(FrameLayout holder, int widthPx, int heightPx, RemoteViews views) {
        drawCard(holder, widthPx, heightPx, views, 0f);
    }

    private void drawCard(FrameLayout holder, int widthPx, int heightPx, RemoteViews views,
                          float cornerDp) {
        if (holder == null || views == null) return;
        try {
            View card = views.apply(this, new FrameLayout(this));
            int wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY);
            int hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY);
            card.measure(wSpec, hSpec);
            card.layout(0, 0, card.getMeasuredWidth(), card.getMeasuredHeight());
            Bitmap bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
            card.draw(new Canvas(bitmap));
            if (cornerDp > 0f) {
                float radius = cornerDp * getResources().getDisplayMetrics().density;
                Path path = new Path();
                path.addRoundRect(0f, 0f, widthPx, heightPx, radius, radius, Path.Direction.CW);
                Bitmap rounded = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setShader(new BitmapShader(bitmap,
                        Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                new Canvas(rounded).drawPath(path, paint);
                bitmap = rounded;
            }
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setImageBitmap(bitmap);
            image.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            holder.removeAllViews();
            holder.addView(image);
        } catch (Throwable ignored) {
            // 预览失败不影响定位与组件刷新；状态文字仍会显示。
        }
    }

    private void updateStatus() {
        if (statusView == null || isFinishing() || isDestroyed()) return;
        if (!WeatherFetcher.hasLocation(this)) {
            statusView.setText(R.string.weather_widget_get_location);
            return;
        }
        StringBuilder sb = new StringBuilder();
        long fetchedAt = WeatherFetcher.prefs(this).getLong(WeatherFetcher.KEY_LAST_FETCH, 0L);
        if (fetchedAt > 0) {
            sb.append(getString(R.string.weather_widget_updated,
                    new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date(fetchedAt))));
        }
        String error = WeatherFetcher.error(this);
        if (error != null && error.length() > 0) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(getString(R.string.weather_widget_failed));
        }
        statusView.setText(sb.length() > 0 ? sb.toString()
                : getString(R.string.weather_widget_locating));
    }
}
