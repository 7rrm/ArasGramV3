package org.telegram.ui.Components;

import android.app.Activity;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.FrameMetrics;
import android.view.Window;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.AlertDialog;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Locale;

/** Opt-in local instrumentation only. No playback changes, paths, or message IDs. */
public final class ChatRenderDiagnostics {
    private static boolean enabled;
    private static long started, ended, lastAccount, scrollEnd;
    private static Window window;
    private static Window.OnFrameMetricsAvailableListener listener;
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Runnable timeout = ChatRenderDiagnostics::stop;
    private static final long LIMIT = 60000000000L, TAIL = 150000000L;
    private static final long[] duration = new long[2];
    private static final long[][] frame = new long[2][11];
    private static final long[][][] sections = new long[2][2][3];
    private static final ArrayList<long[]> scrolls = new ArrayList<>();
    private static final IdentityHashMap<Object, Media> media = new IdentityHashMap<>();
    private static final ArrayList<Media> ordered = new ArrayList<>();
    private static long budget; private static int dropped, untracked; private static String error = "", version = "unknown";
    private static final class Media {
        final String type; final int id;
        long last; int bucket = -1;
        final long[][] stats = new long[2][5];
        Media(String type, int id) {this.type=type;this.id=id;}
    }
    public static long begin() { return enabled ? System.nanoTime() : 0; }
    private static void account(long now) {
        now = Math.min(now, started + LIMIT);
        if (now <= lastAccount) return;
        long moving = Math.max(0, Math.min(now, scrollEnd) - lastAccount);
        duration[1] += moving; duration[0] += now-lastAccount-moving; lastAccount=now;
    }
    private static int bucket(long time) {
        for (int i=scrolls.size()-1;i>=0;i--) {
            long[] s=scrolls.get(i);
            if (time>=s[0]) return time<=s[1] ? 1 : 0;
        }
        return 0;
    }
    public static void onScroll(int dx,int dy) {
        if (!enabled || (dx==0 && dy==0)) return;
        long now=System.nanoTime(); account(now); scrollEnd=now+TAIL;
        if (!scrolls.isEmpty() && now<=scrolls.get(scrolls.size()-1)[1]) scrolls.get(scrolls.size()-1)[1]=scrollEnd;
        else if (scrolls.size()<1024) scrolls.add(new long[]{now,scrollEnd});
    }
    // section 0: blur capture CPU recording, 1: playing-video overlay positioning.
    public static void end(int section,long begin) {
        if (!enabled || begin==0) return;
        long now=System.nanoTime(); long[] s=sections[bucket(begin)][section];
        s[0]++;s[1]+=now-begin;s[2]=Math.max(s[2],now-begin);
    }
    // Observations are callbacks/swaps, NOT proof of physical presentation.
    public static void media(Object key,String type,boolean skip,boolean waiting) {
        if (!enabled) return;
        long now=System.nanoTime();int b=bucket(now);Media m=media.get(key);
        if (m==null) {
            if (media.size()>=24) {untracked++;return;}
            m=new Media(type,ordered.size()+1);media.put(key,m);ordered.add(m);
        }
        long[] s=m.stats[b];s[0]++; if(skip)s[3]++;if(waiting)s[4]++;
        if(m.last!=0 && m.bucket==b) {long gap=now-m.last;s[1]+=gap;s[2]=Math.max(s[2],gap);}
        m.last=now;m.bucket=b;
    }
    private static long us(long ns) { return ns/1000; }
    private static String report() {
        StringBuilder s=new StringBuilder("Chat render diagnostic v3\n");
        s.append("Android=").append(Build.VERSION.SDK_INT).append(" device=").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
         .append(" app=").append(version)
         .append("\nelapsedMs=").append(started==0?0:(ended-started)/1000000)
         .append(" stillMs=").append(duration[0]/1000000).append(" scrollMs=").append(duration[1]/1000000)
         .append("\nnominalBudgetUs=").append(us(budget)).append(" metricsReportsDropped=").append(dropped)
         .append("\n").append(error).append('\n');
        for(int b=0;b<2;b++) {
            long[] f=frame[b];
            s.append(String.format(Locale.US,"\n%s windowFrames=%d overNominalBudget=%d totalUs(avg/max)=%d/%d\ninputMaxUs=%d animationMaxUs=%d layoutMaxUs=%d drawMaxUs=%d syncMaxUs=%d commandMaxUs=%d swapMaxUs=%d\n",
                b==0?"STILL":"SCROLL",f[0],f[1],us(f[0]==0?0:f[2]/f[0]),us(f[3]),us(f[4]),us(f[5]),us(f[6]),us(f[7]),us(f[8]),us(f[9]),us(f[10])));
            for(int j=0;j<2;j++) {long[] x=sections[b][j];s.append(j==0?"blurCapture":"videoPosition").append(" calls=").append(x[0]).append(" cpuUs(avg/max)=").append(us(x[0]==0?0:x[1]/x[0])).append('/').append(us(x[2])).append('\n');}
        }
        for(Media m:ordered) {
            s.append("\n#").append(m.id).append(' ').append(m.type);
            for(int b=0;b<2;b++) {long[] x=m.stats[b];s.append(b==0?" STILL":" SCROLL").append(" events=").append(x[0]).append(" maxGapUs=").append(us(x[2])).append(" skip=").append(x[3]).append(" noNext=").append(x[4]);}
        }
        s.append("\nuntrackedEvents=").append(untracked).append("\nFrameMetrics are app-window timings, not physical display FPS. Scroll classification uses intended vsync time with 150ms tail; callback fallback if unavailable. Nominal refresh budget is approximate, not OS jank verdict. Section times measure CPU recording, not GPU cost. Media includes all active instances; gap may include offscreen time. GIF-draw events include blur passes; videoSurface events are TextureView callbacks, not necessarily round video. Maxima need not belong to the same frame. Local report only; no message content collected.");
        return s.toString();
    }
    private static void start(Activity activity) {
        stop(); media.clear();ordered.clear();scrolls.clear();dropped=untracked=0;error="";
        for(long[] f:frame)java.util.Arrays.fill(f,0);
        for(long[][] a:sections)for(long[] x:a)java.util.Arrays.fill(x,0);
        duration[0]=duration[1]=0;scrollEnd=ended=0;started=lastAccount=System.nanoTime();
        float hz=activity.getWindowManager().getDefaultDisplay().getRefreshRate();budget=(long)(1000000000d/Math.max(1,hz));
        try { version=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0).versionName; }
        catch(Exception ignored) { version="unknown"; }
        enabled=true;window=activity.getWindow();
        if(Build.VERSION.SDK_INT>=24) {
            listener=(w,m,drop)-> {
                if(!enabled)return;
                long time=m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP);
                if(time<=0)time=System.nanoTime();
                if(time<started)return;
                dropped+=drop; long[] f=frame[bucket(time)];
                long total=m.getMetric(FrameMetrics.TOTAL_DURATION);if(total<0)return;
                f[0]++;if(total>budget)f[1]++;f[2]+=total;f[3]=Math.max(f[3],total);
                f[4]=Math.max(f[4],m.getMetric(FrameMetrics.INPUT_HANDLING_DURATION));
                f[5]=Math.max(f[5],m.getMetric(FrameMetrics.ANIMATION_DURATION));
                f[6]=Math.max(f[6],m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION));
                f[7]=Math.max(f[7],m.getMetric(FrameMetrics.DRAW_DURATION));
                f[8]=Math.max(f[8],m.getMetric(FrameMetrics.SYNC_DURATION));
                f[9]=Math.max(f[9],m.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION));
                f[10]=Math.max(f[10],m.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION));
            };
            try {window.addOnFrameMetricsAvailableListener(listener,handler);}catch(Exception e){error="FrameMetrics unavailable: "+e.getClass().getSimpleName();listener=null;}
        } else error="FrameMetrics needs Android 7+; section counters only.";
        handler.postDelayed(timeout,60000);
    }
    public static void stop() {
        if(enabled){ended=Math.min(System.nanoTime(),started+LIMIT);account(ended);enabled=false;}
        handler.removeCallbacks(timeout);
        if(Build.VERSION.SDK_INT>=24 && window!=null && listener!=null) {
            try{window.removeOnFrameMetricsAvailableListener(listener);}catch(Exception ignored){}
        }
        listener=null;window=null;media.clear();
    }
    public static AlertDialog dialog(Activity activity) {
        stop();
        return new AlertDialog.Builder(activity).setTitle("تشخيص أداء المحادثة")
            .setMessage("التشغيل رجع لأصله. هذا قياس فقط: ابدأ ثم انتظر 5 ثوانٍ ومرّر 10 ثوانٍ، مع مقطع واحد ظاهر. اختبر المتحركة والدائري بتسجيلين منفصلين. فتح هذه النافذة يوقف التسجيل. انسخ التقرير وأرسله. يتوقف بعد دقيقة.\n\n"+report())
            .setPositiveButton("بدء / إعادة",(d,w)->start(activity))
            .setNegativeButton("نسخ التقرير",(d,w)->AndroidUtilities.addToClipboard(report()))
            .setNeutralButton("إغلاق",null).create();
    }
}
