package com.abdulrhman.hisn;
/** Pure decision logic for الوضع الهادئ (quiet mode), unit-testable.
 *  Hide the launcher icon only while protection is on, the user opted
 *  in, AND a return path exists (notifications allowed, so the
 *  persistent notification can reopen the app). Restore whenever
 *  protection is off, the user opted out, notifications are denied
 *  (return path gone), or the VPN has been unexpectedly down long
 *  enough that the icon is the only way back in. */
public final class QuietLogic {
    public static final long VPN_DOWN_RESTORE_MS = 10L * 60 * 1000;
    private QuietLogic() {}
    public static boolean shouldHide(boolean quietOptIn, boolean protectionOn,
                                     boolean notificationsAllowed) {
        return quietOptIn && protectionOn && notificationsAllowed;
    }
    public static boolean shouldRestore(boolean iconHidden, boolean quietOptIn,
                                        boolean protectionOn, boolean notificationsAllowed,
                                        long vpnDownForMs) {
        if (!iconHidden) return false;
        if (!protectionOn) return true;
        if (!quietOptIn) return true;
        if (!notificationsAllowed) return true;
        return vpnDownForMs >= VPN_DOWN_RESTORE_MS;
    }
}
