package app.currencyexchange.widget;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Process;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Whether the home screen, where the widgets live, is what's on the screen (2.45). Android doesn't tell a widget when
 * it's seen, so with the user's Usage access this reads which app came to the front last: the live animations (the
 * skies, the Sound widget's lights, the SBB second hand) run only while that's a home screen app, and use nothing while
 * any other app (this one included) covers it. Without Usage access it can't tell, and says yes, as before.
 */
final class ScreenUse {
    private ScreenUse() {}

    private static String front;
    private static long since, homesAt;
    private static Set<String> homes = new HashSet<>();

    /** Whether the user has given this app Usage access. */
    static boolean granted(Context ctx) {
        try {
            AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            int mode = Build.VERSION.SDK_INT >= 29
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    /** Whether a home screen app is in front (true when that can't be told: no Usage access, nothing seen yet). */
    static synchronized boolean homeShowing(Context ctx) {
        if (!granted(ctx)) return true;
        try {
            UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            // only what happened since the last look (a little overlap), the first time the last six hours
            UsageEvents ev = usm.queryEvents(since == 0 ? now - 6 * 3_600_000L : since - 2000L, now);
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) front = e.getPackageName();
            }
            since = now;
            if (front == null) return true;
            return homes(ctx).contains(front);
        } catch (Exception e) {
            return true;
        }
    }

    /** The apps that can be the home screen (looked up again every minute: a new launcher may come). */
    private static Set<String> homes(Context ctx) {
        long now = System.currentTimeMillis();
        if (now - homesAt < 60_000L && !homes.isEmpty()) return homes;
        Set<String> out = new HashSet<>();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> all = ctx.getPackageManager().queryIntentActivities(home, 0);
        for (ResolveInfo r : all) if (r.activityInfo != null) out.add(r.activityInfo.packageName);
        out.remove(ctx.getPackageName());
        homes = out;
        homesAt = now;
        return homes;
    }
}
