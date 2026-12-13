package com.abdulrhman.hisn;
import android.app.admin.*;
import android.content.*;
/** Transparent, user-consented Device Admin: makes uninstall require an
 *  extra deactivation step. Android does not let a normal app truly
 *  prevent deactivation/uninstall; during lock we warn, we cannot block. */
public class AdminReceiver extends DeviceAdminReceiver {
    @Override public CharSequence onDisableRequested(Context c, Intent i) {
        LockState s = new LockState(c);
        if (s.protectionOn() && s.now() < s.lockEnd())
            return "حصن مقفل حالياً بقرارك السابق. إلغاء مسؤول الجهاز يفتح باب حذف الحماية قبل انتهاء مدة التزامك.";
        return "إلغاء مسؤول الجهاز يجعل حذف حصن أسهل.";
    }
}
