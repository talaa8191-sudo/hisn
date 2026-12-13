package com.abdulrhman.hisn;
import android.app.*;
import android.app.admin.DevicePolicyManager;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.provider.Settings;
import java.net.InetAddress;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;
/** حصن — self-commitment blocker. Arabic RTL, Breeze dark, one primary
 *  button per screen. Transparent by design: no disguise, never hidden
 *  from Settings. Optional quiet mode hides only the launcher icon
 *  while protection is on, at the user's explicit opt-in. */
public class MainActivity extends Activity {
    static final int BG=0xFF232629, SURFACE=0xFF313236, TEAL=0xFF00B8A9,
        TEXT=0xFFEFF0F1, MUTED=0xFFA8B0B8, CORAL=0xFFFF6B5A;
    private LockState state;
    private QuietMode quiet;
    private long pendingLockMs, pendingWaitMs;
    private Handler handler = new Handler(Looper.getMainLooper());
    private Runnable ticker;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        state = new LockState(this);
        quiet = new QuietMode(this);
        getWindow().setStatusBarColor(BG);
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
        showMain();
    }
    @Override protected void onResume() {
        super.onResume();
        // Quiet-mode safety net: protection off, notifications denied,
        // or VPN unexpectedly down >10min -> launcher icon returns.
        try { quiet.reconcile(state.protectionOn(), new Diag(this).vpnDownForMs()); }
        catch (Exception ignored) {}
        showMain(); startTicker();
    }
    @Override protected void onPause() { super.onPause(); stopTicker(); }
    private void startTicker() {
        stopTicker();
        ticker = () -> { handler.postDelayed(ticker, 5000); }; // diagnostics refresh on resume; no auto-rebuild (would wipe self-test output)
        handler.postDelayed(ticker, 5000);
    }
    private void stopTicker() { if (ticker != null) handler.removeCallbacks(ticker); }

    private LinearLayout screen(String title) {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));
        TextView t = text(title, 28, TEXT, true);
        root.addView(t);
        sv.addView(root);
        setContentView(sv);
        return root;
    }
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }
    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(SURFACE); g.setCornerRadius(dp(16));
        c.setBackground(g);
        c.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(8), 0, dp(8));
        parent.addView(c, lp);
        return c;
    }
    private Button primary(String label, int color) {
        Button b = new Button(this);
        b.setText(label); b.setTextSize(20); b.setTextColor(0xFF10201D);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(16));
        b.setBackground(g);
        b.setPadding(dp(16), dp(18), dp(16), dp(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(16), 0, dp(8));
        b.setLayoutParams(lp);
        return b;
    }
    private Button secondary(String label) {
        Button b = new Button(this);
        b.setText(label); b.setTextSize(16); b.setTextColor(TEXT);
        GradientDrawable g = new GradientDrawable();
        g.setColor(SURFACE); g.setCornerRadius(dp(12));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }
    static String fmt(long ms) {
        long s = ms / 1000;
        long d = s / 86400, h = (s % 86400) / 3600, m = (s % 3600) / 60;
        if (d > 0) return d + " يوم و" + h + " ساعة";
        if (h > 0) return h + " ساعة و" + m + " دقيقة";
        if (m > 0) return m + " دقيقة";
        return Math.max(1, s) + " ثانية";
    }

    private void showMain() {
        LinearLayout root = screen("حصن");
        root.addView(text("حماية بقرارك، تقفل على نفسك وقت قوتك لتحميك وقت ضعفك.", 15, MUTED, false));
        LinearLayout c = card(root);
        if (!state.protectionOn()) {
            c.addView(text("الحماية متوقفة", 20, CORAL, true));
            c.addView(text("محاولات محجوبة حتى الآن: " + state.blockedCount(), 15, MUTED, false));
            Button b = primary("فعّل الحماية", TEAL);
            b.setOnClickListener(v -> showActivation());
            root.addView(b);
        } else {
            long now = state.now();
            boolean vpnConsent = VpnService.prepare(this) == null;
            c.addView(text(vpnConsent ? "الحماية مفعّلة" : "الحماية مفعّلة لكن إذن VPN مفقود — أعد التفعيل من الزر تحت", 20, TEAL, true));
            if (now < state.lockEnd())
                c.addView(text("القفل ينتهي بعد: " + fmt(state.lockEnd() - now), 16, TEXT, false));
            else if (state.disableRequestedAt() == 0)
                c.addView(text("انتهى القفل. إيقاف الحماية يحتاج طلباً ثم انتظار " + fmt(state.waitMillis()) + ".", 16, TEXT, false));
            else if (!state.canDisableNow())
                c.addView(text("طلب الإيقاف مسجل. تقدر توقف بعد: " + fmt(state.msUntilDisableAllowed()), 16, TEXT, false));
            else
                c.addView(text("انتهت مدة الانتظار. القرار لك الآن.", 16, TEXT, false));
            c.addView(text("محاولات محجوبة: " + state.blockedCount(), 15, MUTED, false));

            if (!vpnConsent) {
                Button b = primary("أعد تفعيل إذن الحماية", TEAL);
                b.setOnClickListener(v -> startVpnConsent());
                root.addView(b);
            } else if (state.canDisableNow()) {
                Button b = primary("أوقف الحماية", CORAL);
                b.setOnClickListener(v -> confirmDisable());
                root.addView(b);
            } else if (now >= state.lockEnd() && state.disableRequestedAt() == 0) {
                Button b = primary("اطلب إيقاف الحماية", TEAL);
                b.setOnClickListener(v -> {
                    state.requestDisable();
                    Toast.makeText(this, "سُجل الطلب. الانتظار بدأ.", Toast.LENGTH_LONG).show();
                    showMain();
                });
                root.addView(b);
            } else {
                Button b = primary("الحماية مقفلة بقرارك", MUTED);
                b.setEnabled(false);
                root.addView(b);
                if (state.disableRequestedAt() != 0) {
                    Button cancel = secondary("إلغاء طلب الإيقاف والاستمرار");
                    cancel.setOnClickListener(v -> { state.cancelDisableRequest(); showMain(); });
                    root.addView(cancel);
                }
            }
        }
        addQuietCard(root);
        if (state.protectionOn()) {
            LinearLayout ac = card(root);
            ac.addView(text("حصّن الحماية أكثر: VPN دائماً", 18, TEAL, true));
            ac.addView(text("إيقاف حصن قسراً من الإعدادات أو تشغيل VPN ثانٍ يطفي الحماية. أندرويد عنده حل رسمي: من إعدادات VPN اختر حصن وفعّل «VPN دائماً» و«حظر الاتصالات بدون VPN»، فيرجع حصن وحده بعد كل إعادة تشغيل وما يمر ترافيك وهو مطفي. ذا أقوى إعداد عندنا، وأنصحك تفعّله وقت قوتك.", 14, MUTED, false));
            Button vpnBtn = secondary("فتح إعدادات VPN");
            vpnBtn.setOnClickListener(v -> {
                try { startActivity(new Intent(Settings.ACTION_VPN_SETTINGS)); }
                catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {} }
            });
            ac.addView(vpnBtn);
        }
        LinearLayout dc = card(root);
        Diag dg = new Diag(this);
        dc.addView(text("التشخيص", 18, TEAL, true));
        dc.addView(text("النفق يعمل الآن: " + (Diag.vpnRunning ? "نعم ✓" : "لا ✗"), 15, Diag.vpnRunning ? TEXT : CORAL, false));
        dc.addView(text("قائمة الحجب المحملة: " + dg.pBlocklist() + " نطاقاً", 15, MUTED, false));
        dc.addView(text("طلبات DNS وصلت حصن: " + dg.pQueries() + " (محجوب " + dg.pBlocked() + " / مسموح " + dg.pAllowed() + ")", 15, MUTED, false));
        dc.addView(text("آخر نطاق: " + dg.pLast() + " — " + dg.pDecision(), 15, MUTED, false));
        String pdMode = Settings.Global.getString(getContentResolver(), "private_dns_mode");
        String pdHost = Settings.Global.getString(getContentResolver(), "private_dns_specifier");
        dc.addView(text("Private DNS في النظام: " + (pdMode == null ? "تلقائي" : pdMode) + (pdHost != null && !pdHost.isEmpty() ? " (" + pdHost + ")" : ""), 15, "hostname".equals(pdMode) ? CORAL : MUTED, false));
        if ("hostname".equals(pdMode))
            dc.addView(text("⚠ Private DNS مضبوط على خادم محدد: ذا يتجاوز فلترة حصن. عطّله أو خلّه تلقائياً من الإعدادات.", 15, CORAL, true));
        if (!dg.pError().isEmpty())
            dc.addView(text("آخر خطأ: " + dg.pError(), 14, CORAL, false));
        dc.addView(text("إذا فتح موقع محجوب: شغّل الاختبار الذاتي تحت. إذا قال «محجوب ✓» وفتح الموقع بالمتصفح، فالتجاوز من المتصفح: Chrome Secure DNS مفعّل افتراضياً ويتجاوز حصن، عطّله من Chrome > الخصوصية والأمان > DNS آمن أو Private DNS أو كاش قديم.", 14, MUTED, false));
        Button self = secondary("اختبار ذاتي: هل الفلترة تشتغل؟");
        self.setOnClickListener(v -> runSelfTest(dc));
        root.addView(self);
        Button pdBtn = secondary("فتح إعدادات الشبكة (Private DNS)");
        pdBtn.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS)); }
            catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {} }
        });
        root.addView(pdBtn);
        Button admin = secondary(isAdminActive() ? "مسؤول الجهاز مفعّل ✓" : "فعّل مسؤول الجهاز (يجعل الحذف أصعب)");
        admin.setOnClickListener(v -> showAdminExplain());
        root.addView(admin);
        Button about = secondary("كيف يعمل؟ وحدوده بصراحة");
        about.setOnClickListener(v -> showAbout());
        root.addView(about);
    }


    private static final String QUIET_EXPLAIN =
        "الوضع الهادئ: أثناء الحماية تختفي أيقونة حصن من الشاشة الرئيسية وقائمة التطبيقات، فما تلفت نظرك ولا نظر غيرك. "
        + "التطبيق ما يختفي من الإعدادات أبداً: يبقى ظاهراً باسمه «حصن» في الإعدادات > التطبيقات، بدون تنكر وبدون اسم مزيف. "
        + "طريق رجوعك لواجهة حصن: (1) الضغط على إشعار الحماية الدائم، (2) الإعدادات > التطبيقات > حصن. "
        + "وإذا أوقفت الحماية بعد انتهاء القفل والانتظار، ترجع الأيقونة تلقائياً. "
        + "بعض اللانشرات (خصوصاً HyperOS) قد تحتاج إعادة تشغيل اللانشر أو الجهاز عشان يظهر اختفاء الأيقونة أو رجوعها.";

    private void addQuietCard(LinearLayout root) {
        LinearLayout qc = card(root);
        qc.addView(text("الوضع الهادئ", 18, TEAL, true));
        qc.addView(text(QUIET_EXPLAIN, 14, MUTED, false));
        Switch sw = new Switch(this);
        sw.setText("إخفاء الأيقونة من الشاشة الرئيسية أثناء الحماية");
        sw.setTextSize(16); sw.setTextColor(TEXT);
        sw.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        sw.setChecked(quiet.optIn());
        sw.setOnCheckedChangeListener((v, on) -> onQuietToggled(on, sw));
        qc.addView(sw);
        if (quiet.iconHidden())
            qc.addView(text("الأيقونة مخفية الآن. رجوعك من إشعار الحماية الدائم أو الإعدادات > التطبيقات > حصن.", 14, TEAL, true));
        if (quiet.optIn() && !quiet.notificationsAllowed())
            qc.addView(text("⚠ الإشعارات غير مفعّلة لحصن، فالأيقونة لن تُخفى: إشعار الحماية هو طريق رجوعك، وبدونه ما نخفي الأيقونة عشان ما تنقفل برا الواجهة. فعّل إشعارات حصن من الإعدادات.", 14, CORAL, true));
    }

    private void onQuietToggled(boolean on, Switch sw) {
        if (on && !quiet.notificationsAllowed()) {
            sw.setChecked(false);
            new AlertDialog.Builder(this)
                .setTitle("الإشعارات أولاً")
                .setMessage("الوضع الهادئ يحتاج إشعارات حصن مفعّلة، لأن إشعار الحماية الدائم هو طريق رجوعك للواجهة بعد اختفاء الأيقونة. بدون إشعارات ما نخفي الأيقونة أبداً، عشان ما تنقفل برا. فعّل إشعارات حصن ثم جرّب من جديد.")
                .setPositiveButton("فتح إعدادات إشعارات حصن", (d, w) -> {
                    try {
                        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                        i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                        startActivity(i);
                    } catch (Exception e) {
                        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                        catch (Exception ignored) {}
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
            return;
        }
        quiet.setOptIn(on);
        if (on && state.protectionOn()) {
            quiet.reconcile(true, 0);
            Toast.makeText(this, "اختفت الأيقونة. رجوعك من إشعار الحماية أو الإعدادات > التطبيقات > حصن.", Toast.LENGTH_LONG).show();
        } else if (!on) {
            quiet.restore();
            Toast.makeText(this, "رجعت أيقونة حصن للشاشة الرئيسية.", Toast.LENGTH_SHORT).show();
        }
        showMain();
    }

    private void runSelfTest(LinearLayout dc) {
        TextView out = text("الاختبار شغال…", 15, TEXT, false);
        dc.addView(out);
        new Thread(() -> {
            StringBuilder r = new StringBuilder();
            try {
                Blocklist bl = new Blocklist();
                bl.load(getAssets().open("blocklist.txt.gz"));
                r.append("القائمة: ").append(bl.size()).append(" نطاقاً\n");
                r.append("منطق الفلترة: pornhub ").append(bl.isBlocked("www.pornhub.com") ? "محجوب ✓" : "غير محجوب ✗")
                 .append(" / google ").append(!bl.isBlocked("www.google.com") ? "مسموح ✓" : "محجوب ✗").append("\n");
            } catch (Exception e) { r.append("فشل تحميل القائمة: ").append(e).append("\n"); }
            // Live resolution through system DNS (goes via Hisn tunnel when on)
            try { InetAddress.getAllByName("www.pornhub.com"); r.append("تحليل حي pornhub: نجح (لم يُحجب!)\n"); }
            catch (Exception e) { r.append("تحليل حي pornhub: فشل كما يجب ✓\n"); }
            try { InetAddress.getAllByName("www.google.com"); r.append("تحليل حي google: نجح ✓\n"); }
            catch (Exception e) { r.append("تحليل حي google: فشل ✗ (").append(e.getMessage()).append(")\n"); }
            String txt = r.toString();
            runOnUiThread(() -> out.setText(txt));
        }).start();
    }
    private void showActivation() {
        LinearLayout root = screen("تفعيل الحماية");
        root.addView(text("اختر مدة التزامك. خلالها ما تقدر توقف الحماية، وبعدها الإيقاف يحتاج طلباً وانتظاراً. ذا هو جوهر الفكرة: قرارك اليوم يحميك بكرة.", 16, TEXT, false));
        addQuietCard(root);
        long H=3600_000L, D=24*H;
        Button test = secondary("ساعة واحدة — للتجربة فقط (انتظار الإيقاف 5 دقائق)");
        test.setOnClickListener(v -> confirmActivation(H, 5*60_000L, "ساعة تجريبية"));
        root.addView(test);
        Button week = secondary("7 أيام (انتظار الإيقاف 24 ساعة)");
        week.setOnClickListener(v -> confirmActivation(7*D, D, "7 أيام"));
        root.addView(week);
        Button month = primary("30 يوماً (انتظار الإيقاف 24 ساعة)", TEAL);
        month.setOnClickListener(v -> confirmActivation(30*D, D, "30 يوماً"));
        root.addView(month);
        Button back = secondary("رجوع");
        back.setOnClickListener(v -> showMain());
        root.addView(back);
    }
    private void confirmActivation(long lockMs, long waitMs, String label) {
        if (quiet.optIn() && !quiet.notificationsAllowed()) {
            new AlertDialog.Builder(this)
                .setTitle("الوضع الهادئ يحتاج إشعارات")
                .setMessage("فعّلت الوضع الهادئ بس إشعارات حصن غير مفعّلة. بدون إشعار الحماية الدائم ما فيه طريق رجوع مضمون للواجهة، فالأيقونة ما راح تُخفى. تقدر تكمل التفعيل والأيقونة ظاهرة، أو ترجع وتفعّل الإشعارات أولاً.")
                .setPositiveButton("كمّل بدون إخفاء الأيقونة", (d, w) -> confirmActivationLocked(lockMs, waitMs, label))
                .setNegativeButton("رجوع", null)
                .show();
            return;
        }
        confirmActivationLocked(lockMs, waitMs, label);
    }
    private void confirmActivationLocked(long lockMs, long waitMs, String label) {
        String quietNote = quiet.optIn()
            ? "\n\nالوضع الهادئ مفعّل: بتختفي الأيقونة من الشاشة الرئيسية أثناء الحماية، وترجع تلقائياً إذا أوقفتها. رجوعك للواجهة من إشعار الحماية الدائم أو الإعدادات > التطبيقات > حصن، والتطبيق يبقى ظاهراً هناك باسمه دائماً."
            : "";
        new AlertDialog.Builder(this)
            .setTitle("تأكيد الالتزام")
            .setMessage("بتفعّل الحماية وتقفلها لمدة " + label + ". خلال القفل ما فيه زر إيقاف. متأكد؟" + quietNote)
            .setPositiveButton("نعم، فعّل واقفل", (d, w) -> {
                pendingLockMs = lockMs; pendingWaitMs = waitMs;
                startVpnConsent();
            })
            .setNegativeButton("تراجع", null)
            .show();
    }
    private void startVpnConsent() {
        Intent prep = VpnService.prepare(this);
        if (prep != null) startActivityForResult(prep, 42);
        else onVpnGranted();
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 42) {
            if (res == RESULT_OK) onVpnGranted();
            else Toast.makeText(this, "بدون إذن VPN ما تقدر الحماية تشتغل.", Toast.LENGTH_LONG).show();
        }
        showMain();
    }
    private void onVpnGranted() {
        if (pendingLockMs > 0) {
            state.activate(pendingLockMs, pendingWaitMs);
            pendingLockMs = 0;
        }
        Intent svc = new Intent(this, HisnVpnService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
        else startService(svc);
        boolean willHide = QuietLogic.shouldHide(quiet.optIn(), true, quiet.notificationsAllowed());
        Toast.makeText(this, willHide
            ? "حصن مفعّل واختفت الأيقونة. رجوعك من إشعار الحماية الدائم."
            : "حصن مفعّل. أحسنت القرار.", Toast.LENGTH_LONG).show();
    }
    private void confirmDisable() {
        new AlertDialog.Builder(this)
            .setTitle("إيقاف الحماية")
            .setMessage("انتهى قفلك وانتظارك. توقف الحماية الآن؟ تقدر تعيد تفعيلها متى ما بغيت.")
            .setPositiveButton("أوقف", (d, w) -> {
                Intent svc = new Intent(this, HisnVpnService.class);
                svc.setAction(HisnVpnService.ACTION_STOP);
                startService(svc);
                state.deactivate();
                quiet.restore(); // protection off: launcher icon returns
                showMain();
            })
            .setNegativeButton("أكمل الحماية", null)
            .show();
    }
    private boolean isAdminActive() {
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        return dpm.isAdminActive(new ComponentName(this, AdminReceiver.class));
    }
    private void showAdminExplain() {
        if (isAdminActive()) {
            Toast.makeText(this, "مسؤول الجهاز مفعّل أصلاً.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("مسؤول الجهاز — بشفافية")
            .setMessage("تفعيله يجعل حذف حصن يحتاج خطوة إضافية (إلغاء مسؤول الجهاز أولاً من الإعدادات)، فيصعب التراجع بلحظة ضعف. حصن ما يستخدمه لأي شيء ثاني: لا مراقبة، لا تحكم بجهازك، لا جمع بيانات. وتقدر تلغيه بنفسك من الإعدادات متى ما بغيت — أندرويد ما يسمح لتطبيق عادي يمنع ذا، وذا حد صريح.")
            .setPositiveButton("فعّل", (d, w) -> {
                Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                    new ComponentName(this, AdminReceiver.class));
                i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "يجعل حذف حصن أصعب أثناء قفل التزامك.");
                startActivity(i);
            })
            .setNegativeButton("لا، شكراً", null)
            .show();
    }
    private void showAbout() {
        LinearLayout root = screen("كيف يعمل حصن؟");
        LinearLayout c = card(root);
        c.addView(text("الآلية", 18, TEAL, true));
        c.addView(text("حصن يشغّل VPN محلياً داخل جهازك يلتقط طلبات DNS فقط. إذا كان النطاق ضمن قائمة المواقع الإباحية (أكثر من 76 ألف نطاق) يرد عليه بالحجب فوراً، وإذا كان مسموحاً يمرره طبيعياً. ما فيه حسابات ولا إعلانات ولا تحليلات، وعداد المحاولات المحجوبة محلي على جهازك فقط. صلاحية الإنترنت موجودة فقط عشان تمرير طلبات DNS المسموحة، وحصن ما عنده أي خادم.", 15, TEXT, false));
        c.addView(text("حدوده بصراحة", 18, TEAL, true));
c.addView(text("• متصفح يستخدم DNS مشفراً خاصاً (DoH) أو Private DNS في الإعدادات قد يتجاوز الفلترة، عشان كذا حصن يحجب نطاقات مزودي DoH المعروفة قدر الإمكان.\n• تشغيل VPN آخر يوقف حصن (أندرويد يسمح بـ VPN واحد).\n• الوضع الآمن أو إعادة ضبط المصنع أو حذف التطبيق بعد إلغاء مسؤول الجهاز تنهي الحماية — حصن احتكاك ضد لحظة الضعف، مو سجن. ومسح بيانات التطبيق أو إيقافه قسراً من الإعدادات يطفي الحماية أيضاً؛ «VPN دائماً» مع «حظر الاتصالات بدون VPN» من إعدادات VPN يسد ذا الباب قدر ما يسمح أندرويد.\n• تغيير ساعة الجهاز تقديماً أو تأخيراً ما يقصر القفل: القفل يمشي بالوقت الحقيقي المنقضي، وحتى تقديم التاريخ ثم إعادة التشغيل ما ينفع إذا الوقت التلقائي مطفي (كل إقلاع يمنح 24 ساعة كحد أقصى).\n• قائمة الحجب قد تفوت مواقع جديدة أو تحجب نطاقاً بالخطأ أحياناً.", 15, TEXT, false));
        c.addView(text("إعدادات لازم تنتبه لها", 18, TEAL, true));
        c.addView(text("• الإعدادات > الشبكة > Private DNS: خلّها «إيقاف» أو «تلقائي»، مو خادماً محدداً.\n• Chrome: «DNS الآمن» (Secure DNS) مفعّل افتراضياً ويتجاوز حصن. عطّله: Chrome > الإعدادات > الخصوصية والأمان > استخدام DNS آمن > إيقاف (أو الافتراضي للنظام). وفي Firefox عطّل DNS over HTTPS من إعدادات الشبكة.\n• بعد تفعيل حصن أول مرة، أغلق المتصفح وافتحه عشان يروح كاش DNS القديم.", 15, TEXT, false));
        c.addView(text("الوضع الهادئ", 18, TEAL, true));
        c.addView(text(QUIET_EXPLAIN + " إذا توقف الـ VPN فجأة وبقي متوقفاً أكثر من 10 دقائق، أو عطّلت إشعارات حصن، ترجع الأيقونة تلقائياً عشان يبقى عندك طريق رجوع دائماً.", 15, TEXT, false));
        c.addView(text("مفتوح المصدر", 18, TEAL, true));
        c.addView(text("حصن مشروع مفتوح المصدر برخصة MIT، وقائمة الحجب من مشروع StevenBlack/hosts برخصة MIT. الكود قابل للمراجعة من أي أحد — الشفافية جزء من الثقة.", 15, TEXT, false));
        Button back = primary("رجوع", TEAL);
        back.setOnClickListener(v -> showMain());
        root.addView(back);
    }
}
