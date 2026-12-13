package com.abdulrhman.hisn;
import android.content.*;
/** Diagnostics so a failed test tells us exactly where filtering breaks:
 *  tunnel state, queries seen, last domain + decision, blocklist size,
 *  last error. In-memory statics (service and UI share a process) plus
 *  persisted copy for after process death. Local only. */
public final class Diag {
    public static volatile boolean vpnRunning;
    public static volatile long queriesSeen, blockedSeen, allowedSeen;
    public static volatile String lastDomain = "—", lastDecision = "—", lastError = "";
    public static volatile long lastQueryAt, startedAt;
    public static volatile int blocklistCount;
    private final SharedPreferences sp;
    public Diag(Context c) { sp = c.getSharedPreferences("hisn_diag", Context.MODE_PRIVATE); }
    public synchronized void record(String domain, boolean blocked) {
        queriesSeen++;
        if (blocked) blockedSeen++; else allowedSeen++;
        lastDomain = domain; lastDecision = blocked ? "محجوب" : "مسموح";
        lastQueryAt = System.currentTimeMillis();
        sp.edit().putLong("q", queriesSeen).putLong("b", blockedSeen)
          .putLong("a", allowedSeen).putString("last", lastDomain)
          .putString("dec", lastDecision).putLong("at", lastQueryAt).apply();
    }
    public void setRunning(boolean r, int blCount) {
        vpnRunning = r; blocklistCount = blCount;
        if (r) startedAt = System.currentTimeMillis();
        sp.edit().putBoolean("running", r).putInt("bl", blCount)
          .putLong("started", startedAt)
          .putLong("stoppedAt", r ? 0 : System.currentTimeMillis()).apply();
    }
    /** ms the VPN has been down (0 if running or never stopped). */
    public long vpnDownForMs() {
        if (vpnRunning) return 0;
        long stopped = sp.getLong("stoppedAt", 0);
        return stopped == 0 ? 0 : Math.max(0, System.currentTimeMillis() - stopped);
    }
    public void error(String e) {
        lastError = e == null ? "" : e;
        sp.edit().putString("err", lastError).apply();
    }
    // Persisted fallbacks (used when statics are fresh after process death)
    public long pQueries() { return Math.max(queriesSeen, sp.getLong("q", 0)); }
    public long pBlocked() { return Math.max(blockedSeen, sp.getLong("b", 0)); }
    public long pAllowed() { return Math.max(allowedSeen, sp.getLong("a", 0)); }
    public String pLast() { return queriesSeen > 0 ? lastDomain : sp.getString("last", "—"); }
    public String pDecision() { return queriesSeen > 0 ? lastDecision : sp.getString("dec", "—"); }
    public int pBlocklist() { return blocklistCount > 0 ? blocklistCount : sp.getInt("bl", 0); }
    public String pError() { return lastError.isEmpty() ? sp.getString("err", "") : lastError; }
}
