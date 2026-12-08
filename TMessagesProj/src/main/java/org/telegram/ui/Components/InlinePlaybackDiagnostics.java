package org.telegram.ui.Components;

import android.content.Context;
import android.os.SystemClock;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.AlertDialog;
import java.util.IdentityHashMap;
import java.util.Locale;

/** Temporary, opt-in, local-only playback counters. No message IDs or media paths. */
public final class InlinePlaybackDiagnostics {
    private static long started, lastScroll;
    private static boolean enabled;
    private static final long[][] counters = new long[2][7];
    private static final IdentityHashMap<Object, long[]> clocks = new IdentityHashMap<>();

    public static void onScroll(int dx, int dy) {
        if (enabled && (dx != 0 || dy != 0)) lastScroll = SystemClock.uptimeMillis();
    }

    private static boolean active() {
        if (enabled && SystemClock.uptimeMillis() - started >= 60000) enabled = false;
        return enabled;
    }

    public static void onDraw(Object drawable, boolean ready, boolean permitted, boolean skipped, boolean seeking) {
        if (!active()) return;
        long now = SystemClock.uptimeMillis();
        int bucket = now - lastScroll <= 150 ? 1 : 0;
        long[] c = counters[bucket];
        c[0]++;
        if (skipped) c[1]++;
        if (permitted && !skipped && !seeking) {
            c[2]++;
            if (!ready) c[3]++;
        }
    }

    public static void onSwap(Object drawable, int fps) {
        if (!active()) return;
        long now = SystemClock.uptimeMillis();
        int bucket = now - lastScroll <= 150 ? 1 : 0;
        long[] c = counters[bucket];
        c[4]++;
        long[] previous = clocks.get(drawable);
        if (previous != null && previous[1] == bucket) {
            long gap = now - previous[0];
            c[5] = Math.max(c[5], gap);
            if (fps > 0 && gap > Math.max(50, 2000 / fps)) c[6]++;
        }
        if (previous == null) clocks.put(drawable, new long[]{now, bucket});
        else { previous[0] = now; previous[1] = bucket; }
    }

    private static String report() {
        StringBuilder b = new StringBuilder("Inline playback diagnostic v1\n");
        b.append("Elapsed ms: ").append(started == 0 ? 0 : Math.min(60000, SystemClock.uptimeMillis() - started));
        b.append("\nState: ").append(active() ? "recording" : "stopped");
        b.append("\nScroll = movement within last 150ms. Counts are draw attempts, not video FPS.\n");
        for (int i = 0; i < 2; i++) {
            long[] c = counters[i];
            b.append(String.format(Locale.US,
                    "\n%s: draws=%d skip=%d eligible=%d noNextFrame=%d swaps=%d maxSwapGapMs=%d longGaps=%d\n",
                    i == 0 ? "STILL" : "SCROLL", c[0], c[1], c[2], c[3], c[4], c[5], c[6]));
        }
        b.append("\nAggregates include all active AnimatedFileDrawables. Keep one GIF visible, do not open viewer. Max gaps may include leaving the viewport; counters alone do not prove decoder delay.");
        return b.toString();
    }

    public static AlertDialog dialog(Context context) {
        active();
        return new AlertDialog.Builder(context)
                .setTitle("تشخيص المتحركة — مؤقت")
                .setMessage("اضغط بدء، ثم انتظر 5 ثوانٍ بدون تمرير، ومرّر 10 ثوانٍ مع إبقاء متحركة واحدة ظاهرة. افتح هذه النافذة واضغط إيقاف ونسخ. التسجيل محلي ويتوقف تلقائيًا بعد دقيقة.\n\n" + report())
                .setPositiveButton("بدء / إعادة", (d, which) -> {
                    for (long[] row : counters) java.util.Arrays.fill(row, 0);
                    clocks.clear();
                    lastScroll = 0;
                    started = SystemClock.uptimeMillis();
                    enabled = true;
                })
                .setNegativeButton("إيقاف ونسخ", (d, which) -> {
                    active();
                    enabled = false;
                    AndroidUtilities.addToClipboard(report());
                    clocks.clear();
                })
                .setNeutralButton("إغلاق", null)
                .create();
    }
}
