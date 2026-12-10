/*
 * Android adaptation of Telegram-iOS's open-source panel material parameters.
 * Reference: TelegramMessenger/Telegram-iOS, 4334a025cfdfcbf10ed5d98d5f07914797e7c19f
 * GlassBackgroundComponent.swift and LegacyGlassView.swift.
 * This is NOT Apple's private UIGlassEffect implementation. See IOS_GLASS_PORT.md.
 */
package org.telegram.utils.glass;

/** Pure material values, shared by every liquid-glass drawable; no UIKit dependency. */
public final class IosPanelMaterial {
    private IosPanelMaterial() {}

    public static final float BLUR_RADIUS_DP = 2f;
    public static final float STROKE_WIDTH_DP = 0.8f;

    public static int fillColor(boolean dark) {
        // iOS's public fallback panel: 11% gray at 85% alpha, or white at 70% alpha.
        int gray = dark ? Math.round(255f * 0.11f) : 255;
        int alpha = Math.round(255f * (dark ? 0.85f : 0.70f));
        return (alpha << 24) | (gray << 16) | (gray << 8) | gray;
    }

    public static int strokeColor(boolean dark) {
        // generateLegacyGlassImage: dark low-brightness fill uses 0.5 * 0.3;
        // light, unsaturated 70% fill uses 0.6. The open fallback uses an even rim.
        return (Math.round(255f * (dark ? 0.15f : 0.60f)) << 24) | 0x00ffffff;
    }

    public static int shadowColor() {
        return (Math.round(255f * 0.04f) << 24);
    }

    public static float[] androidColorMatrix() {
        // CAColorMatrix offsets use normalized channels; Android offsets use 0..255.
        // Keep the RGB coefficients from LegacyGlassView, not Android's saturation(3).
        return new float[] {
            2.6705f, -1.1087999f, -0.1117f, 0f, 0.049999997f * 255f,
            -0.3295f, 1.8914f, -0.111899994f, 0f, 0.049999997f * 255f,
            -0.3297f, -1.1084f, 2.8881f, 0f, 0.049999997f * 255f,
            0f, 0f, 0f, 1f, 0f
        };
    }
}
