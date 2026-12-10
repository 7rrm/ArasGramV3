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
        // Android visual tuning after v264 device feedback, NOT native UIKit constants.
        // Dark: lower the gray floor but let more background through. Light: a near-white
        // material needs a contrasting rim/shadow to remain visible on white chat lists.
        int gray = Math.round(255f * (dark ? 0.03f : 0.97f));
        int alpha = Math.round(255f * (dark ? 0.78f : 0.72f));
        return (alpha << 24) | (gray << 16) | (gray << 8) | gray;
    }

    public static int strokeColor(boolean dark) {
        // White-on-white borders disappeared in light mode; use a subtle dark outline there.
        int alpha = Math.round(255f * (dark ? 0.12f : 0.14f));
        return (alpha << 24) | (dark ? 0x00ffffff : 0);
    }

    public static int shadowColor(boolean dark) {
        return (Math.round(255f * (dark ? 0.08f : 0.12f)) << 24);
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
