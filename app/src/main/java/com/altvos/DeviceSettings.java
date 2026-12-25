package com.altvos;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.text.format.Formatter;
import android.view.Display;
import android.view.InputDevice;
import java.util.ArrayList;
import java.util.Locale;
import java.util.TimeZone;

// The Android side owns only device queries and actions. Navigation lives in Rust.
final class DeviceSettings {
    static final class Row {
        final String label, value, action;
        final int signal; // -1 connected, 0 no indicator, 1..4 signal bars
        Row(String label, String value, String action) {
            this(label, value, action, 0);
        }
        Row(String label, String value, String action, int signal) {
            this.signal = signal;
            this.label = label;
            this.value = value;
            this.action = action;
        }
    }

    private final LauncherActivity host;
    private final SharedPreferences prefs;
    private final AudioManager audio;
    private final ArrayList<Row> rows = new ArrayList<>();
    private static final String VENDOR = "com.slimbox.tv.settings";
    private static final String[] FLAGS = {"shelf", "glass", "zoom", "clock", "youtube"};

    DeviceSettings(LauncherActivity host) {
        this.host = host;
        prefs = host.getPreferences(Activity.MODE_PRIVATE);
        audio = host.getSystemService(AudioManager.class);
    }

    int flags() {
        int bits = 0;
        for (int i = 0; i < FLAGS.length; i++) {
            if (prefs.getBoolean(FLAGS[i], true)) bits |= 1 << i;
        }
        return bits | (host.walls.enabled() || host.walls.screensaver() ? 32 : 0)
                | (host.walls.value("dim") << 6);
    }

    private static String on(boolean value) { return value ? "Bật" : "Tắt"; }
    private void add(String label, String value, String action) {
        rows.add(new Row(label, value == null ? "" : value, action));
    }
    private void info(String label, String value) { add(label, value, ""); }
    private void page(String label, String page) { add(label, "", "page:" + page); }
    private void toggle(String label, String key) {
        add(label, on(prefs.getBoolean(key, true)), "toggle:" + key);
    }

    // On the W2 firmware SlimBOX MainSettings crashes and USER_SETTINGS immediately exits.
    static final boolean W2 = "W2".equalsIgnoreCase(Build.MODEL) && Build.VERSION.SDK_INT == 30;
    private static final String TV = "com.android.tv.settings";
    private static final String ANDROID = "com.android.settings";

    boolean available(Intent target) {
        ResolveInfo result = host.getPackageManager().resolveActivity(target, PackageManager.MATCH_DEFAULT_ONLY);
        return result != null && result.activityInfo != null && result.activityInfo.exported
                && (result.activityInfo.permission == null ||
                host.checkSelfPermission(result.activityInfo.permission) == PackageManager.PERMISSION_GRANTED);
    }

    private Intent preferred(Intent target, String first, String second) {
        for (String pkg : new String[]{first, second}) {
            Intent candidate = new Intent(target).setPackage(pkg);
            if (available(candidate)) return candidate;
        }
        return target;
    }

    private Intent intent(String action) {
        if (action.startsWith("app:")) return preferred(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", action.substring(4), null)), W2 ? ANDROID : TV, W2 ? TV : ANDROID);
        if (action.equals(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                || action.equals(Settings.ACTION_MEMORY_CARD_SETTINGS))
            return preferred(new Intent(action), ANDROID, TV);
        if (W2 && (action.equals(Settings.ACTION_WIFI_SETTINGS) || action.equals(Settings.ACTION_SOUND_SETTINGS)
                || action.equals(Settings.ACTION_SECURITY_SETTINGS)))
            return preferred(new Intent(action), ANDROID, TV);
        if (action.equals("sleepSettings")) {
            Intent sleep = new Intent().setClassName(TV, TV + ".device.display.daydream.DaydreamActivity");
            return available(sleep) ? sleep : new Intent(Settings.ACTION_SETTINGS);
        }
        if (action.equals("vendor")) return new Intent(Intent.ACTION_MAIN)
                .setClassName(VENDOR, VENDOR + ".MainSettings");
        if (action.equals("write")) return new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.fromParts("package", host.getPackageName(), null));
        return new Intent(action);
    }

    private void system(String label, String action) { system(label, "", action); }
    private void system(String label, String value, String action) {
        if (W2 && action.equals("vendor")) return;
        if (available(intent(action))) add(label, value, action);
        else if (!value.isEmpty()) info(label, value);
    }

    private void network() {
        ConnectivityManager cm = host.getSystemService(ConnectivityManager.class);
        Network active = cm.getActiveNetwork();
        NetworkCapabilities caps = cm.getNetworkCapabilities(active);
        String type = caps == null ? "Chưa kết nối" :
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "Ethernet" :
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi" :
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ? "VPN" : "Đã kết nối";
        system("Mạng và Internet", type, Settings.ACTION_WIFI_SETTINGS);
        if (caps != null) {
            info("Truy cập Internet", caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    ? "Có" : "Chưa xác nhận");
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                String ssid = host.network();
                if (!ssid.isEmpty()) info("Tên mạng", ssid);
            }
            LinkProperties props = cm.getLinkProperties(active);
            if (props != null) {
                for (LinkAddress address : props.getLinkAddresses()) {
                    if (address.getAddress() instanceof java.net.Inet4Address)
                        info("Địa chỉ IP", address.getAddress().getHostAddress());
                }
                for (java.net.InetAddress address : props.getDnsServers()) {
                    if (address instanceof java.net.Inet4Address) info("DNS", address.getHostAddress());
                }
            }
        }
        system("VPN", Settings.ACTION_VPN_SETTINGS);
        system("Mạng không dây", Settings.ACTION_WIRELESS_SETTINGS);
    }

    private void storage() {
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        info("Bộ nhớ trong", Formatter.formatFileSize(host, fs.getTotalBytes()));
        info("Còn trống", Formatter.formatFileSize(host, fs.getAvailableBytes()));
        info("Đã dùng", Formatter.formatFileSize(host, fs.getTotalBytes() - fs.getAvailableBytes()));
        system("Quản lý bộ nhớ", Settings.ACTION_INTERNAL_STORAGE_SETTINGS);
        system("Bộ nhớ ngoài", Settings.ACTION_MEMORY_CARD_SETTINGS);
    }

    private static final String ORIGINAL = "originalScreenTimeout";
    private static final int[] MINUTES = {0, 5, 15, 30, 60, 120, 240};

    private Integer timeout(boolean sleep) {
        try {
            return sleep ? Settings.Secure.getInt(host.getContentResolver(), "sleep_timeout")
                    : Settings.System.getInt(host.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT);
        } catch (Settings.SettingNotFoundException | SecurityException unavailable) {
            return null;
        }
    }

    static String duration(Integer ms) {
        if (ms == null) return "Không rõ";
        if (ms < 0 || ms == Integer.MAX_VALUE) return "Không giới hạn";
        if (ms < 1000) return ms + " ms";
        if (ms % 60000 != 0) return ms / 1000 + " giây";
        return ms % 3600000 == 0 ? ms / 3600000 + " giờ" : ms / 60000 + " phút";
    }

    private void sleepRows() {
        Integer screen = timeout(false), sleep = timeout(true);
        system("Màn hình chờ", Settings.ACTION_DREAM_SETTINGS);
        String sleepValue = sleep != null && sleep == 0 ? "Không giới hạn" : duration(sleep);
        // W2 TvSettings crashes creating DaydreamActivity even though it is exported.
        if (W2) info("Ngủ thiết bị", sleepValue);
        else system("Ngủ thiết bị", sleepValue, "sleepSettings");
        add("Tắt màn hình", duration(screen), "page:interval");
        if (sleep != null && sleep > 0 && screen != null && (screen < 0 || sleep < screen))
            info("Bị giới hạn bởi hẹn giờ ngủ", duration(sleep));
        if (prefs.contains(ORIGINAL) && Settings.System.canWrite(host))
            add("Khôi phục thời gian tắt màn hình", duration(prefs.getInt(ORIGINAL, 0)), "timeout:restore");
    }

    private void intervalRows() {
        Integer screen = timeout(false);
        if (screen != null && Settings.System.canWrite(host)) {
            boolean matched = false;
            for (int minutes : MINUTES) {
                boolean checked = minutes == 0 ? screen < 0 || screen == Integer.MAX_VALUE
                                               : screen == minutes * 60000;
                String label = minutes == 0 ? "Không bao giờ" : minutes < 60 ? minutes + " phút"
                        : minutes == 60 ? "1 giờ" : minutes / 60 + " giờ";
                add(label, checked ? "✓" : "", "timeout:" + minutes);
                matched |= checked;
            }
            if (!matched) info(duration(screen), "✓");
        } else {
            if (!Settings.System.canWrite(host)) system("Cho phép đổi hẹn giờ", "write");
            system("Cài đặt màn hình", Settings.ACTION_DISPLAY_SETTINGS);
        }
    }

    private boolean changeTimeout(String action) {
        Integer current = timeout(false);
        if (current == null || !Settings.System.canWrite(host)) return false;
        boolean restore = action.equals("timeout:restore");
        if (restore && !prefs.contains(ORIGINAL)) return false;
        int target;
        if (restore) target = prefs.getInt(ORIGINAL, 0);
        else if (action.equals("timeout:0")) target = Integer.MAX_VALUE;
        else target = Integer.parseInt(action.substring(8)) * 60000;
        if (current != target) {
            if (!Settings.System.putInt(host.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, target))
                return false;
            if (!restore && !prefs.contains(ORIGINAL)) prefs.edit().putInt(ORIGINAL, current).apply();
            if (!Integer.valueOf(target).equals(timeout(false))) return false;
        }
        if (restore) prefs.edit().remove(ORIGINAL).apply();
        return true;
    }

    private void populate(String page) {
        switch (page) {
            case "root":
                page("Chung", "general");
                page("Hồ sơ và tài khoản", "accounts");
                page("Hình ảnh và âm thanh", "media");
                page("Giao diện", "look");
                page("Hình nền", "wall");
                page("Màn hình chờ an toàn", "screensaver");
                page("Màn hình chờ và ngủ", "sleep");
                page("Thông báo", "notifications");
                page("Remote và thiết bị", "remotes");
                page("Trợ năng", "access");
                page("Ứng dụng", "apps");
                page("Mạng", "network");
                page("Bộ nhớ", "storage");
                page("Hệ thống", "system");
                break;
            case "general":
                page("Giới thiệu thiết bị", "about");
                page("Giao diện", "look");
                add("Tắt màn hình", duration(timeout(false)), "page:interval");
                system("Ngôn ngữ và khu vực", Locale.getDefault().getDisplayLanguage(), Settings.ACTION_LOCALE_SETTINGS);
                system("Bàn phím", Settings.ACTION_INPUT_METHOD_SETTINGS);
                system("Ngày và giờ", host.clockText(), Settings.ACTION_DATE_SETTINGS);
                info("Múi giờ", TimeZone.getDefault().getID());
                system("Quyền riêng tư", Settings.ACTION_PRIVACY_SETTINGS);
                system("Bảo mật", Settings.ACTION_SECURITY_SETTINGS);
                system("Thông tin pháp lý", Settings.ACTION_SHOW_REGULATORY_INFO);
                break;
            case "about":
                info("Hãng sản xuất", Build.MANUFACTURER);
                info("Model", Build.MODEL);
                info("Android", Build.VERSION.RELEASE);
                info("Phiên bản API", Integer.toString(Build.VERSION.SDK_INT));
                info("Bản vá bảo mật", Build.VERSION.SECURITY_PATCH);
                info("Kiến trúc", Build.SUPPORTED_ABIS[0]);
                ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
                host.getSystemService(ActivityManager.class).getMemoryInfo(memory);
                info("RAM", Formatter.formatFileSize(host, memory.totalMem));
                info("RAM còn trống", Formatter.formatFileSize(host, memory.availMem));
                try {
                    info("altvOS Lite", host.getPackageManager().getPackageInfo(host.getPackageName(), 0).versionName);
                } catch (PackageManager.NameNotFoundException ignored) { }
                system("Thông tin Android", Settings.ACTION_DEVICE_INFO_SETTINGS);
                break;
            case "accounts":
                if (!W2) system("Hồ sơ", "android.settings.USER_SETTINGS");
                system("Tài khoản và đồng bộ", Settings.ACTION_SYNC_SETTINGS);
                system("Thêm tài khoản", Settings.ACTION_ADD_ACCOUNT);
                break;
            case "wall":
                Wallpapers wall = host.walls;
                add("Hình nền ảnh nhà", on(wall.enabled()), "wall:enabled");
                add("Chọn ảnh từ máy", wall.value("count") + " / 12", "wall:pick");
                add("Làm tối nền", wall.value("dim") * 10 + " %", "wall:dim");
                break;
            case "look":
                toggle("Phóng to ô ứng dụng", "zoom");
                toggle("Đồng hồ màn hình chính", "clock");
                system("Quyền của altvOS Lite", "app:" + host.getPackageName());
                break;
            case "media":
                Display.Mode mode = host.getWindowManager().getDefaultDisplay().getMode();
                system("Màn hình", mode.getPhysicalWidth() + " × " + mode.getPhysicalHeight(), Settings.ACTION_DISPLAY_SETTINGS);
                info("Tần số quét", String.format(Locale.getDefault(), "%.2f Hz", mode.getRefreshRate()));
                info("Hỗ trợ HDR", host.getWindowManager().getDefaultDisplay().getHdrCapabilities()
                        .getSupportedHdrTypes().length > 0 ? "Có" : "Không hỗ trợ");
                int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                add("Âm lượng", volume + " / " + max, audio.isVolumeFixed() ? "" : "volume");
                system("Cài đặt âm thanh", Settings.ACTION_SOUND_SETTINGS);
                system("Truyền màn hình", Settings.ACTION_CAST_SETTINGS);
                system("Hình ảnh và âm thanh SlimBOX", "vendor");
                break;
            case "sleep": sleepRows(); break;
            case "interval": intervalRows(); break;
            case "screensaver":
                int selectedTimeout = prefs.getInt("screensaverTimeout", 10);
                for (int minutes : new int[]{5, 10, 15, 30, 0}) {
                    String label = minutes == 0 ? "Tắt" : minutes + " phút";
                    add(label, selectedTimeout == minutes ? "✓" : "", "saver:" + minutes);
                }
                break;
            case "notifications":
                system("Thông báo Android", "android.settings.NOTIFICATION_SETTINGS");
                info("Thông báo altvOS Lite", on(host.getSystemService(NotificationManager.class).areNotificationsEnabled()));
                system("Không làm phiền", "android.settings.ZEN_MODE_SETTINGS");
                system("Truy cập thông báo", Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
                page("Ứng dụng", "apps");
                break;
            case "remotes":
                system("Bluetooth và ghép nối", Settings.ACTION_BLUETOOTH_SETTINGS);
                system("Bàn phím vật lý", Settings.ACTION_HARD_KEYBOARD_SETTINGS);
                system("Thiết bị và HDMI-CEC", "vendor");
                for (int id : InputDevice.getDeviceIds()) {
                    InputDevice device = InputDevice.getDevice(id);
                    if (device != null && !device.isVirtual() && (Build.VERSION.SDK_INT < 29 || device.isExternal()))
                        info("Thiết bị", device.getName());
                }
                break;
            case "access":
                system("Trợ năng", Settings.ACTION_ACCESSIBILITY_SETTINGS);
                system("Phụ đề", Settings.ACTION_CAPTIONING_SETTINGS);
                system("Cỡ chữ", "android.settings.FONT_SIZE");
                break;
            case "apps":
                system("Tất cả ứng dụng Android", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS);
                system("Ứng dụng mặc định", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS);
                system("Màn hình chính", Settings.ACTION_HOME_SETTINGS);
                system("altvOS", "app:" + host.getPackageName());
                LauncherActivity.AppEntry[] apps = host.installedApps();
                java.util.Arrays.sort(apps, (a,b) -> a.title.compareToIgnoreCase(b.title));
                for (LauncherActivity.AppEntry app : apps) {
                    if (app.info != null) add(app.title, "", "app:" + app.packageName);
                }
                break;
            case "network": network(); break;
            case "storage": storage(); break;
            case "system":
                page("Giới thiệu thiết bị", "about");
                system("Cập nhật hệ thống", "android.settings.SYSTEM_UPDATE_SETTINGS");
                system("Bảo mật", Settings.ACTION_SECURITY_SETTINGS);
                system("Cài đặt SlimBOX", "vendor");
                system("Tuỳ chọn nhà phát triển", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
                info("Khởi động lại và đặt lại", "Trong menu Android");
                break;
        }
        if (!page.equals("root") && !page.equals("interval") && !page.equals("screensaver"))
            system("Tất cả cài đặt Android", Settings.ACTION_SETTINGS);
    }

    Row[] list(String page) {
        rows.clear();
        try { populate(page); }
        catch (RuntimeException unavailable) {
            add("Cài đặt Android", "", Settings.ACTION_SETTINGS);
        }
        return rows.toArray(new Row[0]);
    }

    boolean apply(String action, int direction) {
        try {
            if (action.startsWith("wall:")) return host.walls.apply(action.substring(5), direction);
            if (action.startsWith("toggle:")) {
                String key = action.substring(7);
                prefs.edit().putBoolean(key, !prefs.getBoolean(key, true)).apply();
            } else if (action.equals("volume")) {
                if (direction == 0) host.startActivity(intent(Settings.ACTION_SOUND_SETTINGS));
                else audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        direction > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
            } else if (action.startsWith("timeout:")) {
                return changeTimeout(action);
            } else if (action.startsWith("saver:")) {
                int minutes = Integer.parseInt(action.substring(6));
                if (minutes != 0 && minutes != 5 && minutes != 10 && minutes != 15 && minutes != 30)
                    return false;
                prefs.edit().putInt("screensaverTimeout", minutes).apply();
            } else {
                host.startActivity(intent(action));
            }
            return true;
        } catch (RuntimeException unavailable) { return false; }
    }
}
