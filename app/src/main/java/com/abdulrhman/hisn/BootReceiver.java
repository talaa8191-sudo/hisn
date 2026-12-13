package com.abdulrhman.hisn;
import android.content.*;
import android.net.VpnService;
import android.os.Build;
/** Best-effort restart after reboot if protection was on and VPN consent
 *  is still granted. Android may require the user to reopen the app on
 *  some devices; the UI shows honestly whether protection is running. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        LockState s = new LockState(c);
        // Quiet mode safety: protection off (or VPN long down) -> icon back.
        try { new QuietMode(c).reconcile(s.protectionOn(), new Diag(c).vpnDownForMs()); }
        catch (Exception ignored) {}
        if (!s.protectionOn()) return;
        if (VpnService.prepare(c) != null) return; // consent gone: user must reopen
        Intent svc = new Intent(c, HisnVpnService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(svc);
            else c.startService(svc);
        } catch (Exception ignored) {}
    }
}
