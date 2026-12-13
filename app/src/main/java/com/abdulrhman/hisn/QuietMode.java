package com.abdulrhman.hisn;
import android.app.NotificationManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
/** الوضع الهادئ: hides ONLY the launcher icon (activity-alias) while
 *  protection is on, at the user's explicit opt-in. The app stays
 *  fully visible in Settings > Apps as «حصن» — no disguise, no
 *  hiding from Settings (Android does not allow that for normal apps,
 *  and Hisn does not try). Return paths: the persistent protection
 *  notification, and Settings > Apps > حصن. Icon is restored
 *  automatically when protection ends, if notifications are denied
 *  (return path gone), or if the VPN stays unexpectedly down. */
public final class QuietMode {
    private static final String ALIAS = "com.abdulrhman.hisn.LauncherAlias";
    private final Context ctx;
    private final SharedPreferences sp;
    public QuietMode(Context c) {
        ctx = c.getApplicationContext();
        sp = ctx.getSharedPreferences("hisn_state", Context.MODE_PRIVATE);
    }
    public boolean optIn() { return sp.getBoolean("quietOptIn", false); }
    public void setOptIn(boolean v) { sp.edit().putBoolean("quietOptIn", v).apply(); }
    public boolean iconHidden() { return sp.getBoolean("iconHidden", false); }
    public boolean notificationsAllowed() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager nm =
            (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm == null || nm.areNotificationsEnabled();
    }
    /** Apply hide/restore according to QuietLogic. Returns true if the
     *  icon is hidden after this call. */
    public boolean reconcile(boolean protectionOn, long vpnDownForMs) {
        boolean notif = notificationsAllowed();
        if (QuietLogic.shouldHide(optIn(), protectionOn, notif)) {
            setAliasEnabled(false);
            sp.edit().putBoolean("iconHidden", true).apply();
            return true;
        }
        if (QuietLogic.shouldRestore(iconHidden(), optIn(), protectionOn, notif, vpnDownForMs)) {
            restore();
        }
        return iconHidden();
    }
    public void restore() {
        setAliasEnabled(true);
        sp.edit().putBoolean("iconHidden", false).apply();
    }
    private void setAliasEnabled(boolean enabled) {
        try {
            ctx.getPackageManager().setComponentEnabledSetting(
                new ComponentName(ctx.getPackageName(), ALIAS),
                enabled ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);
        } catch (Exception ignored) {}
    }
}
