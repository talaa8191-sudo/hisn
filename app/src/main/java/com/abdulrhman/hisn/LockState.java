package com.abdulrhman.hisn;
import android.content.*;
import android.os.SystemClock;
import android.provider.Settings;
/** Persisted commitment-lock state.
 *
 *  Clock manipulation (0.1.3): effective time advances by REAL elapsed
 *  time (SystemClock.elapsedRealtime, which includes sleep and cannot
 *  be set by the user), anchored to the persisted lastSeen. Within the
 *  same boot, moving the wall clock forward OR backward therefore
 *  changes nothing: a 30-day lock still needs 30 real days. Before
 *  0.1.3 only rollback was resisted, so setting the date a month ahead
 *  ended the lock and the disable wait instantly.
 *
 *  Across a reboot elapsedRealtime resets, so the anchor is re-based on
 *  the wall clock (never backwards). 0.1.4 closes the hole that left:
 *  set the date a month ahead, reboot, and the first now() trusted the
 *  fake wall clock. The wall clock is now trusted across a reboot only
 *  when Android automatic time is ON (network-provided, and turning it
 *  back on corrects a fake date). With manual time, a reboot credits
 *  at most REBOOT_CREDIT_CAP_MS, so faking a month needs ~30
 *  reboot-and-set-date cycles; the cost is that a phone genuinely off
 *  for days with manual time extends the lock by the excess — the
 *  safe side for a commitment lock, and disclosed in the README.
 *  A determined user with physical access can still defeat any
 *  on-device lock; this is friction, not a prison. */
public final class LockState {
    private static final String P = "hisn_state";
    private final SharedPreferences sp;
    private final Context ctx;
    public LockState(Context c) {
        ctx = c.getApplicationContext();
        sp = c.getSharedPreferences(P, Context.MODE_PRIVATE);
    }
    /** Max lock credit one reboot can grant when the wall clock is
     *  manually set (automatic time off): 24h. */
    public static final long REBOOT_CREDIT_CAP_MS = 24L * 3600 * 1000;
    /** Pure core of now(), unit-testable without Android.
     *  wallTrusted = Android automatic (network) time is on. */
    public static long effectiveNow(long lastSeen, long lastElapsed, int lastBoot,
                                    long wall, long elapsed, int boot,
                                    boolean wallTrusted) {
        if (lastSeen <= 0) return wall;
        if (boot == lastBoot && elapsed >= lastElapsed)
            return lastSeen + (elapsed - lastElapsed); // real time only
        // Reboot / first anchor: never backwards, and a manually-set
        // clock can only claim a capped amount of off-time.
        long cap = wallTrusted ? Long.MAX_VALUE : lastSeen + REBOOT_CREDIT_CAP_MS;
        return Math.min(Math.max(wall, lastSeen), cap);
    }
    public synchronized long now() {
        long wall = System.currentTimeMillis();
        long elapsed = SystemClock.elapsedRealtime();
        int boot = -1;
        try { boot = Settings.Global.getInt(ctx.getContentResolver(),
                Settings.Global.BOOT_COUNT, -1); } catch (Exception ignored) {}
        boolean wallTrusted = false;
        try { wallTrusted = Settings.Global.getInt(ctx.getContentResolver(),
                Settings.Global.AUTO_TIME, 0) == 1; } catch (Exception ignored) {}
        long eff = effectiveNow(sp.getLong("lastSeen", 0),
                sp.getLong("lastElapsed", -1), sp.getInt("lastBoot", -2),
                wall, elapsed, boot, wallTrusted);
        sp.edit().putLong("lastSeen", eff).putLong("lastElapsed", elapsed)
           .putInt("lastBoot", boot).apply();
        return eff;
    }
    public boolean protectionOn() { return sp.getBoolean("on", false); }
    public long lockEnd() { return sp.getLong("lockEnd", 0); }
    public long disableRequestedAt() { return sp.getLong("disableReq", 0); }
    public long waitMillis() { return sp.getLong("waitMs", 24L*3600*1000); }
    public long blockedCount() { return sp.getLong("blocked", 0); }
    public void activate(long lockDurationMs, long waitMs) {
        long n = now();
        sp.edit().putBoolean("on", true).putLong("lockEnd", n + lockDurationMs)
           .putLong("waitMs", waitMs).putLong("disableReq", 0).apply();
    }
    public void requestDisable() {
        if (disableRequestedAt() == 0)
            sp.edit().putLong("disableReq", now()).apply();
    }
    public void cancelDisableRequest() { sp.edit().putLong("disableReq", 0).apply(); }
    public void deactivate() {
        sp.edit().putBoolean("on", false).putLong("lockEnd", 0)
           .putLong("disableReq", 0).apply();
    }
    public synchronized void incrementBlocked() {
        sp.edit().putLong("blocked", blockedCount() + 1).apply();
    }
    /** ms until disable becomes possible; 0 = can disable now; -1 = not on. */
    public long msUntilDisableAllowed() {
        if (!protectionOn()) return -1;
        long n = now();
        if (n < lockEnd()) return lockEnd() - n + waitMillis();
        long req = disableRequestedAt();
        if (req == 0) return waitMillis();
        long ready = req + waitMillis();
        return Math.max(0, ready - n);
    }
    public boolean canDisableNow() { return protectionOn() && msUntilDisableAllowed() == 0; }
}
