package com.altvos;

public final class WallpaperPolicyTest {
    public static void main(String[] args) {
        assert WallpaperPolicy.width(3840, 2160) == 1920;
        assert WallpaperPolicy.width(1280, 720) == 1280;
        assert WallpaperPolicy.width(1920, 720) == 1280;
        assert WallpaperPolicy.sample(3840, 2160, 1920) == 2;
        assert WallpaperPolicy.sample(1920, 1080, 1920) == 1;
        for (int w : new int[]{1280, 1920}) {
            for (int x : new int[]{1, 1200, 4096, 65535}) {
                for (int y : new int[]{1, 720, 2160, 65536}) {
                    int n = WallpaperPolicy.sample(x, y, w);
                    assert (n & (n - 1)) == 0;
                    assert (long)((x+n-1)/n) * ((y+n-1)/n) <= w*w*9/8;
                }
            }
        }
        try {
            WallpaperPolicy.sample(-1, 0, 1280);
            throw new AssertionError("Invalid image accepted");
        } catch (IllegalArgumentException expected) { }
        System.out.println("Wallpaper policy tests passed");
    }
}
