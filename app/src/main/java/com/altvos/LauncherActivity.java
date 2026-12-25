package com.altvos;

import android.app.ActivityOptions;
import android.app.NativeActivity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.text.format.DateFormat;
import java.util.Date;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

import java.util.LinkedHashMap;
import java.util.Map;

public final class LauncherActivity extends NativeActivity {


    // Lite build: no onboarding wizard. Rust setup() is stubbed closed.
    public int setupAction(int command) { return -1; }

    Wallpapers walls;
    public int wallpaperFrame(int current, int w, int h, int art, int soft) {
        return walls.frame(current, w, h, art, soft);
    }
    public int wallpaperChanged() {
        return walls.changed.getAndSet(false) ? 2 : walls.needsFrame() ? 1 : 0;
    }
    private DeviceSettings deviceSettings;
    private volatile long lastInteraction;
    private volatile long saverStarted;
    private volatile long lastSaverAdvance;
    private volatile boolean saverEnabled;

    DeviceSettings settings() {
        if (deviceSettings == null) deviceSettings = new DeviceSettings(this);
        return deviceSettings;
    }

    private final QuickControls quick = new QuickControls(this);

    public DeviceSettings.Row[] settingsRows(String page) {
        if (page.startsWith("panel") || page.startsWith("quick"))
            return quick.rows(Integer.parseInt(page.substring(5)), settings(), page.startsWith("panel"));
        return settings().list(page);
    }

    public void enterWifi() { quick.enterWifi(); }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == QuickControls.WIFI_PERMISSION) quick.afterPermission();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == Wallpapers.PICK && result == RESULT_OK && data != null) walls.result(data);
        if (request == QuickControls.ADD) quick.result(result, data);
    }
    public boolean settingsApply(String action, int direction) { return action.startsWith("q:") ? quick.apply(action.substring(2)) : settings().apply(action, direction); }
    public int settingsFlags() { return settings().flags(); }

    static final class AppEntry {
        final String packageName;
        final String activityName;
        final String category;
        final String title;
        final ActivityInfo info;
        final long revision;

        AppEntry() {
            packageName = "com.altvos.settings";
            title = "Cài đặt";
            activityName = category = "";
            info = null;
            revision = 0;
        }

        AppEntry(ActivityInfo activity, String category, String title) {
            packageName = activity.packageName;
            activityName = activity.name;
            this.category = category;
            this.title = title;
            this.info = activity;
            revision = new java.io.File(activity.applicationInfo.sourceDir).lastModified();
        }
    }

    // Called on the Rust UI thread. PackageManager queries do not require the Android UI thread.
    public AppEntry[] installedApps() {
        PackageManager manager = getPackageManager();
        Map<String, AppEntry> apps = new LinkedHashMap<>();
        collectApps(manager, Intent.CATEGORY_LEANBACK_LAUNCHER, apps);
        collectApps(manager, Intent.CATEGORY_LAUNCHER, apps);
        apps.put("com.altvos.settings", new AppEntry());
        return apps.values().toArray(new AppEntry[0]);
    }

    private void collectApps(PackageManager manager, String category, Map<String, AppEntry> apps) {
        Intent filter = new Intent(Intent.ACTION_MAIN).addCategory(category);
        for (ResolveInfo resolved : manager.queryIntentActivities(filter, 0)) {
            ActivityInfo activity = resolved.activityInfo;
            if (activity == null || !activity.exported || !activity.enabled
                    || getPackageName().equals(activity.packageName) || apps.containsKey(activity.packageName)) {
                continue;
            }
            if (activity.permission != null
                    && manager.checkPermission(activity.permission, getPackageName()) != PackageManager.PERMISSION_GRANTED) {
                continue;
            }

            CharSequence label = resolved.loadLabel(manager);
            String title = label == null ? activity.packageName : label.toString();
            apps.put(activity.packageName, new AppEntry(activity, category, title));
        }
    }

    public int[] loadIcon(AppEntry entry, int size) {
        try {
            PackageManager manager = getPackageManager();
            ActivityInfo info = entry.info;
            Drawable icon = info.loadBanner(manager);
            if (icon == null) icon = info.applicationInfo.loadBanner(manager);
            if (icon == null) icon = info.loadIcon(manager);
            return readIcon(icon, size);
        } catch (RuntimeException unavailable) {
            return new int[0];
        }
    }

    private static int[] readIcon(Drawable icon, int size) {
        if (icon == null) {
            return new int[0];
        }
        boolean wide = icon.getIntrinsicWidth() > 1.4 * icon.getIntrinsicHeight();
        int height = wide ? size * 9 / 8 : size;
        int width = wide ? height * 5 / 3 : size;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        int inset = wide ? (width - size * 2) / 2 : 0;
        icon.setBounds(inset, 0, width - inset, height);
        icon.draw(new Canvas(bitmap));
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        bitmap.recycle();
        return pixels;
    }

    public boolean openApp(String packageName, String activityName, String category) {
        Intent intent = new Intent(Intent.ACTION_MAIN)
                .setClassName(packageName, activityName)
                .addCategory(category)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            ActivityOptions transition = ActivityOptions.makeCustomAnimation(
                    this, R.anim.app_enter, R.anim.launcher_hold);
            getApplicationContext().startActivity(intent, transition.toBundle());
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    public String clockText() {
        return DateFormat.getTimeFormat(this).format(new Date());
    }

    public String network() {
        try {
            android.net.wifi.WifiManager wifi = getApplicationContext()
                    .getSystemService(android.net.wifi.WifiManager.class);
            if (wifi == null || !wifi.isWifiEnabled()) return "";
            String name = wifi.getConnectionInfo().getSSID();
            if (name == null || "<unknown ssid>".equals(name)) return "";
            return name.replace("\"", "");
        } catch (RuntimeException unavailable) { return ""; }
    }

    private final java.util.concurrent.atomic.AtomicBoolean entrance = new java.util.concurrent.atomic.AtomicBoolean(true);
    private final BroadcastReceiver sleepReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            entrance.set(true);
        }
    };

    @Override protected void onCreate(android.os.Bundle state) {
        // The launcher canvas has no editor. Text entry uses separate dialog windows.
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        walls = new Wallpapers(this);
        super.onCreate(state);
        lastInteraction = android.os.SystemClock.elapsedRealtime();
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_DREAMING_STARTED);
        registerReceiver(sleepReceiver, filter);
    }

    public boolean takeEntrance() {
        return getSystemService(android.os.PowerManager.class).isInteractive()
                && entrance.getAndSet(false);
    }

    public String dateText() {
        Date now = new Date();
        SimpleDateFormat format = new SimpleDateFormat("EEEE, dd/MM/yyyy", new Locale("vi", "VN"));
        format.setTimeZone(TimeZone.getTimeZone("GMT+07:00"));
        String date = format.format(now);
        java.util.Calendar calendar = java.util.Calendar.getInstance(TimeZone.getTimeZone("GMT+07:00"));
        calendar.setTime(now);
        return date + " * " + LunarCalendar.display(
                calendar.get(java.util.Calendar.DAY_OF_MONTH),
                calendar.get(java.util.Calendar.MONTH) + 1,
                calendar.get(java.util.Calendar.YEAR));
    }

    public int screenSaverState() {
        int timeout = getPreferences(MODE_PRIVATE).getInt("screensaverTimeout", 10);
        long now = android.os.SystemClock.elapsedRealtime();
        boolean active = timeout > 0 && now - lastInteraction >= timeout * 60_000L;
        if (active && saverEnabled && now - lastSaverAdvance >= 240_000L) {
            lastSaverAdvance = now;
            walls.advanceScreensaver();
        }
        return active ? 1 | ((int) (Math.max(0, now - saverStarted) / 60_000L) << 1) : 0;
    }

    public void setScreenSaver(boolean enabled) {
        if (saverEnabled == enabled) return;
        saverEnabled = enabled;
        long now = android.os.SystemClock.elapsedRealtime();
        saverStarted = now;
        lastSaverAdvance = now;
        walls.setScreensaver(enabled);
    }

    @Override public void onUserInteraction() {
        markInteraction();
        super.onUserInteraction();
    }

    private void markInteraction() {
        lastInteraction = android.os.SystemClock.elapsedRealtime();
    }

    @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent event) {
        markInteraction();
        return super.dispatchGenericMotionEvent(event);
    }

    public String connection() {
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        NetworkCapabilities caps = manager.getNetworkCapabilities(manager.getActiveNetwork());
        if (caps == null) return "Không có mạng";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
        String ssid = network();
        return ssid.isEmpty() ? "Đã kết nối" : ssid;
    }

    public boolean hasParentalControls() {
        return new Intent("android.settings.PARENTAL_CONTROLS").resolveActivity(getPackageManager()) != null;
    }

    public boolean control(int index) {
        try {
            switch (index) {
                case 2: return settings().apply(DeviceSettings.W2 ? Settings.ACTION_SYNC_SETTINGS : "android.settings.USER_SETTINGS", 0);
                case 3:
                    // Lite build: no Accessibility power service on Sony.
                    runOnUiThread(() -> android.widget.Toast.makeText(this,
                            "Dùng nút nguồn trên remote để tắt TV", android.widget.Toast.LENGTH_SHORT).show());
                    return true;
                case 4: return settings().apply(Settings.ACTION_WIFI_SETTINGS, 0);
                case 5: return settings().apply("android.settings.ZEN_MODE_SETTINGS", 0);
                case 6: return settings().apply(Settings.ACTION_SOUND_SETTINGS, 0);
                case 8: return settings().apply(Settings.ACTION_BLUETOOTH_SETTINGS, 0);
                case 9: return settings().apply(Settings.ACTION_ACCESSIBILITY_SETTINGS, 0);
                case 10: return settings().apply(hasParentalControls() ?
                        "android.settings.PARENTAL_CONTROLS" : Settings.ACTION_SECURITY_SETTINGS, 0);
                case 11:
                    Intent search = new Intent(android.app.SearchManager.INTENT_ACTION_GLOBAL_SEARCH);
                    if (DeviceSettings.W2) {
                        Intent alternative = new Intent(search).setPackage("com.ugoos.suggestions");
                        if (alternative.resolveActivity(getPackageManager()) != null) search = alternative;
                    }
                    startActivity(search);
                    return true;
                default: return false;
            }
        } catch (RuntimeException unavailable) { return false; }
    }

    // Lite build: no contacts avatar. The UI draws its placeholder.
    public int[] profilePhoto() { return null; }

    public void requestPhoto() { }

    public String order() {
        return getPreferences(MODE_PRIVATE).getString("order", "");
    }

    public void saveOrder(String value) {
        if (!order().equals(value)) getPreferences(MODE_PRIVATE).edit().putString("order", value).apply();
    }

    private final Shelf shelf = new Shelf();
    private long shelfEpoch;

    // Lite build: Top Shelf removed. Stubs keep the Rust JNI surface.
    public void prepareShelf(String packages) { }
    public synchronized boolean requestShelf(String pkg, long epoch, boolean haveModel, boolean force) {
        shelfEpoch = epoch;
        return false;
    }
    public void enableShelf() { }
    public synchronized Shelf.Card[] shelfCards(long epoch) {
        return epoch == shelfEpoch ? shelf.cards() : null;
    }
    public boolean openCard(String pkg, String link) { return false; }
    public int previewFrame(int id, String path, boolean sound, boolean hold, float[] transform) {
        return -1;
    }
    public void stopPreview() { }
    @Override protected void onPause() { walls.pause(true); super.onPause(); }
    @Override protected void onResume() {
        walls.pause(false);
        super.onResume();
    }

    @Override protected void onStop() {
        super.onStop();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) shelf.trim();
    }

    @Override protected void onDestroy() {
        walls.close();
        unregisterReceiver(sleepReceiver);
        shelf.close();
        super.onDestroy();
    }
}
