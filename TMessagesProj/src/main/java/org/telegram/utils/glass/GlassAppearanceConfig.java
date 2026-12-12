package org.telegram.utils.glass;

import android.content.SharedPreferences;
import org.telegram.messenger.MessagesController;

/** Global appearance only: never changes power-saver or effect enablement flags. */
public final class GlassAppearanceConfig {
    public static final int DEFAULT = 50;
    private static int blur = -1, tint = -1, generation;
    private static void load() {
        if (blur >= 0) return;
        SharedPreferences p = MessagesController.getGlobalMainSettings();
        blur = clamp(p.getInt("meeroGlassBlurStrength", DEFAULT));
        tint = clamp(p.getInt("meeroGlassTintStrength", DEFAULT));
    }
    private static int clamp(int value) { return Math.max(0, Math.min(100, value)); }
    public static int getBlur() { load(); return blur; }
    public static int getTint() { load(); return tint; }
    public static int getGeneration() { load(); return generation; }
    public static void set(int b, int t, boolean persist) {
        load(); b = clamp(b); t = clamp(t);
        if (blur != b || tint != t) { blur = b; tint = t; generation++; GlassEngine.getCurrentGlassSettings(); }
        if (persist) save();
    }
    public static void save() {
        load(); MessagesController.getGlobalMainSettings().edit()
            .putInt("meeroGlassBlurStrength", blur).putInt("meeroGlassTintStrength", tint).apply();
    }
    public static float blurRadius(float radius) { return radius * getBlur() / 50f; }
    public static int tintColor(int color) {
        int alpha = Math.min(255, Math.round((color >>> 24) * getTint() / 50f));
        return (color & 0x00ffffff) | (alpha << 24);
    }
}
