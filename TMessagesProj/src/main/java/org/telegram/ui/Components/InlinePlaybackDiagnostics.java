package org.telegram.ui.Components;

import android.content.Context;
import android.os.SystemClock;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.AlertDialog;
import java.util.IdentityHashMap;
import java.util.ArrayList;
import java.util.Locale;

/** Temporary UI-thread-only, opt-in counters. No media paths, IDs, or network I/O. */
public final class InlinePlaybackDiagnostics {
    private static final long LIMIT_MS = 60000, SCROLL_TAIL_MS = 150;
    private static long started, ended, accountedAt, lastScroll;
    private static boolean enabled;
    private static final long[] duration = new long[2];
    private static final IdentityHashMap<Object, Track> tracks = new IdentityHashMap<>();
    private static final ArrayList<Track> orderedTracks = new ArrayList<>();
    private static int omitted;

    private static final class Stats {
        long draws, skips, eligible, noNext, swaps, ticks, longTickGaps, longSwapGaps;
        long tickGapSum, tickGapCount, tickGapMax, swapGapSum, swapGapCount, swapGapMax;
        long drawDelaySum, drawDelayCount, drawDelayMax, callbackLateMax;
        long ptsCount, ptsSum, ptsMin = Long.MAX_VALUE, ptsMax, ptsRepeat, ptsBackwards, ptsLargeSteps;
    }
    private static final class Track {
        final int id;
        final Stats[] stats = {new Stats(), new Stats()};
        int fps, tickBucket = -1, swapBucket = -1, previousPts;
        long lastTick, lastSwap, pendingTick;
        boolean hasPts;
        Track(int id) { this.id = id; }
    }

    private static void account(long now) {
        long until = Math.min(now, started + LIMIT_MS);
        if (until <= accountedAt) return;
        long scrollEnd = lastScroll == 0 ? 0 : lastScroll + SCROLL_TAIL_MS;
        long scrollMs = Math.max(0, Math.min(until, scrollEnd) - accountedAt);
        duration[1] += scrollMs;
        duration[0] += until - accountedAt - scrollMs;
        accountedAt = until;
    }
    private static boolean active(long now) {
        if (!enabled) return false;
        account(now);
        if (now - started >= LIMIT_MS) {
            enabled = false;
            ended = started + LIMIT_MS;
        }
        return enabled;
    }
    private static int bucket(long now) {
        return lastScroll != 0 && now - lastScroll <= SCROLL_TAIL_MS ? 1 : 0;
    }
    private static Track track(Object drawable) {
        Track t = tracks.get(drawable);
        if (t == null) {
            // Bound diagnostic memory and report size, including unexpected avatars.
            if (tracks.size() >= 24) { omitted++; return null; }
            t = new Track(orderedTracks.size() + 1);
            tracks.put(drawable, t);
            orderedTracks.add(t);
        }
        return t;
    }
    public static void onScroll(int dx, int dy) {
        if (!enabled || (dx == 0 && dy == 0)) return;
        long now = SystemClock.uptimeMillis();
        if (active(now)) lastScroll = now;
    }
    public static void onTick(Object drawable, int fps, long frameTimeNanos) {
        if (!enabled) return;
        long now = SystemClock.uptimeMillis();
        if (!active(now)) return;
        Track t = track(drawable);
        if (t == null) return;
        t.fps = fps;
        int b = bucket(now);
        Stats s = t.stats[b];
        s.ticks++;
        s.callbackLateMax = Math.max(s.callbackLateMax,
                Math.max(0, (System.nanoTime() - frameTimeNanos) / 1000000));
        if (t.lastTick != 0 && t.tickBucket == b) {
            long gap = now - t.lastTick;
            s.tickGapSum += gap; s.tickGapCount++;
            s.tickGapMax = Math.max(s.tickGapMax, gap);
            if (gap > Math.max(50, 2000 / Math.max(1, fps))) s.longTickGaps++;
        }
        t.lastTick = now; t.tickBucket = b;
        if (t.pendingTick == 0) t.pendingTick = now;
    }
    public static void onDraw(Object drawable, boolean ready, boolean permitted, boolean skipped, boolean seeking) {
        if (!enabled) return;
        long now = SystemClock.uptimeMillis();
        if (!active(now)) return;
        Track t = track(drawable);
        if (t == null) return;
        Stats s = t.stats[bucket(now)];
        s.draws++;
        if (skipped) s.skips++;
        if (t.pendingTick != 0) {
            long delay = now - t.pendingTick;
            s.drawDelaySum += delay; s.drawDelayCount++;
            s.drawDelayMax = Math.max(s.drawDelayMax, delay);
            t.pendingTick = 0;
        }
        if (permitted && !skipped && !seeking) {
            s.eligible++;
            if (!ready) s.noNext++;
        }
    }
    public static void onSwap(Object drawable, int fps, int pts) {
        if (!enabled) return;
        long now = SystemClock.uptimeMillis();
        if (!active(now)) return;
        Track t = track(drawable);
        if (t == null) return;
        t.fps = fps;
        int b = bucket(now);
        Stats s = t.stats[b];
        s.swaps++;
        if (t.lastSwap != 0 && t.swapBucket == b) {
            long gap = now - t.lastSwap;
            s.swapGapSum += gap; s.swapGapCount++;
            s.swapGapMax = Math.max(s.swapGapMax, gap);
            if (gap > Math.max(50, 2000 / Math.max(1, fps))) s.longSwapGaps++;
        }
        if (t.hasPts && t.swapBucket == b) {
            long delta = (long) pts - t.previousPts;
            if (delta < 0) s.ptsBackwards++; // Includes normal loop boundaries and seeks.
            else if (delta == 0) s.ptsRepeat++;
            else {
                s.ptsCount++; s.ptsSum += delta;
                s.ptsMin = Math.min(s.ptsMin, delta); s.ptsMax = Math.max(s.ptsMax, delta);
                if (fps > 0 && delta > Math.max(50, 2000 / fps)) s.ptsLargeSteps++;
            }
        }
        t.lastSwap = now; t.swapBucket = b; t.previousPts = pts; t.hasPts = true;
    }
    private static void stop() {
        if (enabled) {
            long now = SystemClock.uptimeMillis();
            account(now);
            ended = Math.min(now, started + LIMIT_MS);
            enabled = false;
        }
        tracks.clear(); // Stats contain no drawable references; keep report until reset.
    }
    private static long average(long sum, long count) { return count == 0 ? 0 : sum / count; }
    private static String report() {
        StringBuilder b = new StringBuilder("Inline playback diagnostic v2\n");
        b.append("ElapsedMs=").append(started == 0 ? 0 : ended - started)
                .append(" STILLms=").append(duration[0]).append(" SCROLLms=").append(duration[1])
                .append("\nStopped when diagnostic dialog opened. Scroll tail=150ms.\n");
        for (Track t : orderedTracks) {
            b.append("\nDrawable #").append(t.id).append(" sourceFps=").append(t.fps).append('\n');
            for (int i = 0; i < 2; i++) {
                Stats s = t.stats[i];
                b.append(String.format(Locale.US,
                        "%s draws=%d skip=%d eligible=%d noNext=%d ticks=%d swaps=%d\n"
                        + "tickGapMs(avg/max)=%d/%d longTicks=%d callbackLateMaxMs=%d\n"
                        + "tickToDrawMs(avg/max)=%d/%d samples=%d\n"
                        + "swapGapMs(avg/max)=%d/%d longSwaps=%d\n"
                        + "ptsStepMs(min/avg/max)=%d/%d/%d samples=%d repeats=%d backwardsOrLoops=%d largeSteps=%d\n",
                        i == 0 ? "STILL" : "SCROLL", s.draws, s.skips, s.eligible, s.noNext, s.ticks, s.swaps,
                        average(s.tickGapSum, s.tickGapCount), s.tickGapMax, s.longTickGaps, s.callbackLateMax,
                        average(s.drawDelaySum, s.drawDelayCount), s.drawDelayMax, s.drawDelayCount,
                        average(s.swapGapSum, s.swapGapCount), s.swapGapMax, s.longSwapGaps,
                        s.ptsCount == 0 ? 0 : s.ptsMin, average(s.ptsSum, s.ptsCount), s.ptsMax,
                        s.ptsCount, s.ptsRepeat, s.ptsBackwards, s.ptsLargeSteps));
            }
        }
        if (omitted > 0) b.append("\nTrack cap reached; untracked events=").append(omitted);
        b.append("\nAnonymous drawable IDs, not messages. Draw attempts include offscreen/blur passes, not physical screen presentation. Durations are session-wide, not each drawable's visible time. Gap samples exclude bucket transitions but may include viewport exits. Backward PTS may be normal looping. No file paths or message content collected.");
        return b.toString();
    }
    public static AlertDialog dialog(Context context) {
        stop();
        return new AlertDialog.Builder(context)
                .setTitle("تشخيص المتحركة v2 — مؤقت")
                .setMessage("اضغط بدء، انتظر 5 ثوانٍ بدون تمرير، ثم مرّر 10 ثوانٍ مع إبقاء متحركة واحدة ظاهرة بالكامل قدر الإمكان. لا تفتح العارض. فتح هذه النافذة يوقف القياس، بعدها اضغط نسخ التقرير. التسجيل محلي ويتوقف بعد دقيقة.\n\n" + report())
                .setPositiveButton("بدء / إعادة", (d, which) -> {
                    tracks.clear(); orderedTracks.clear(); omitted = 0;
                    duration[0] = duration[1] = 0;
                    lastScroll = ended = 0;
                    started = accountedAt = SystemClock.uptimeMillis();
                    enabled = true;
                })
                .setNegativeButton("نسخ التقرير", (d, which) -> AndroidUtilities.addToClipboard(report()))
                .setNeutralButton("إغلاق", null)
                .create();
    }
}
