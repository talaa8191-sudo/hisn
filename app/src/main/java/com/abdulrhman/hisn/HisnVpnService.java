package com.abdulrhman.hisn;
import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
/** Local VPN that captures ONLY DNS traffic (routes to virtual DNS
 *  servers 10.0.0.1/32 and fd00::1/128). Blocked domains get NXDOMAIN;
 *  allowed queries are forwarded to 1.1.1.1 over a protected socket.
 *  No other traffic enters the tunnel.
 *
 *  0.1.1 fix: 0.1.0 created a new FileOutputStream on the TUN file
 *  descriptor for every response and closed it via try-with-resources.
 *  Closing that stream closes the underlying TUN descriptor, tearing
 *  the tunnel down after the first DNS answer; Android then falls back
 *  to the network DNS and blocked sites open normally. Streams are now
 *  opened once for the tunnel's lifetime and closed only on stop. */
public class HisnVpnService extends VpnService {
    public static final String ACTION_STOP = "com.abdulrhman.hisn.STOP";
    private static final String DNS4 = "10.0.0.1";
    private static final String DNS6 = "fd00::1";
    private static final String UPSTREAM = "1.1.1.1";
    private ParcelFileDescriptor tun;
    private FileInputStream tunIn;
    private FileOutputStream tunOut;
    private Thread worker;
    private volatile boolean running;
    private Blocklist blocklist;
    private LockState state;
    private Diag diag;
    private final ExecutorService pool = Executors.newFixedThreadPool(8);
    private final Handler notifHandler = new Handler(Looper.getMainLooper());
    private Runnable notifTicker;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopNotifTicker();
            new QuietMode(this).restore(); // protection off: icon returns
            stopTunnel(); stopForeground(true); stopSelf(); return START_NOT_STICKY;
        }
        state = new LockState(this);
        diag = new Diag(this);
        try { startForeground(1, notification()); }
        catch (Exception e) { diag.error("foreground: " + e); }
        if (!running) startTunnel();
        // Quiet mode: hide launcher icon only now that protection (and
        // its persistent notification, the return path) is up.
        new QuietMode(this).reconcile(state.protectionOn(), 0);
        startNotifTicker();
        return START_STICKY;
    }
    private Notification notification() {
        String ch = "hisn";
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(ch, "حصن", NotificationManager.IMPORTANCE_LOW));
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String text = "الحماية تعمل محلياً على جهازك — اضغط للفتح";
        try {
            LockState st = state != null ? state : new LockState(this);
            long now = st.now();
            if (st.protectionOn() && now < st.lockEnd())
                text = "القفل ينتهي بعد " + MainActivity.fmt(st.lockEnd() - now)
                     + " — اضغط لفتح حصن";
            else if (st.protectionOn())
                text = "انتهى القفل والحماية لسا تعمل — اضغط لفتح حصن";
        } catch (Exception ignored) {}
        Notification n = new Notification.Builder(this, ch)
            .setContentTitle("حصن مفعّل")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pi)
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build();
        n.flags |= Notification.FLAG_NO_CLEAR | Notification.FLAG_ONGOING_EVENT;
        return n;
    }
    private void startNotifTicker() {
        stopNotifTicker();
        notifTicker = () -> {
            try {
                NotificationManager nm =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (running && nm != null) nm.notify(1, notification());
            } catch (Exception ignored) {}
            notifHandler.postDelayed(notifTicker, 60_000);
        };
        notifHandler.postDelayed(notifTicker, 60_000);
    }
    private void stopNotifTicker() {
        if (notifTicker != null) notifHandler.removeCallbacks(notifTicker);
    }
    private synchronized void startTunnel() {
        try {
            blocklist = new Blocklist();
            blocklist.load(getAssets().open("blocklist.txt.gz"));
            Builder b = new Builder();
            b.setSession("حصن");
            b.setMtu(1500);
            b.addAddress("10.0.0.2", 32);
            b.addDnsServer(DNS4);
            b.addRoute(DNS4, 32);
            try { // IPv6 DNS too, so v6 resolvers cannot bypass the filter
                b.addAddress("fd00::2", 128);
                b.addDnsServer(DNS6);
                b.addRoute(DNS6, 128);
            } catch (Exception ignored) {}
            if (Build.VERSION.SDK_INT >= 29) b.setMetered(false);
            tun = b.establish();
            if (tun == null) {
                diag.error("establish() returned null — VPN consent missing/revoked");
                diag.setRunning(false, blocklist.size());
                stopSelf(); return;
            }
            tunIn = new FileInputStream(tun.getFileDescriptor());
            tunOut = new FileOutputStream(tun.getFileDescriptor());
            running = true;
            diag.error("");
            diag.setRunning(true, blocklist.size());
            worker = new Thread(this::loop, "hisn-dns");
            worker.start();
        } catch (Exception e) {
            if (diag != null) { diag.error("start: " + e); diag.setRunning(false, 0); }
            stopSelf();
        }
    }
    private synchronized void stopTunnel() {
        running = false;
        try { if (tunIn != null) tunIn.close(); } catch (Exception ignored) {}
        try { if (tunOut != null) tunOut.close(); } catch (Exception ignored) {}
        try { if (tun != null) tun.close(); } catch (Exception ignored) {}
        tunIn = null; tunOut = null; tun = null;
        if (diag != null) diag.setRunning(false, diag.pBlocklist());
    }
    @Override public void onDestroy() { stopNotifTicker(); stopTunnel(); super.onDestroy(); }
    @Override public void onRevoke() {
        if (diag != null) diag.error("onRevoke: another VPN took over or consent revoked");
        stopNotifTicker();
        stopTunnel(); stopForeground(true);
        // Unexpected stop: if the return-path notification is gone too,
        // QuietLogic restores the icon immediately; otherwise it
        // returns after the VPN-down threshold on next reconcile.
        try { new QuietMode(this).reconcile(new LockState(this).protectionOn(),
              diag != null ? diag.vpnDownForMs() : 0); } catch (Exception ignored) {}
        stopSelf();
    }
    private void loop() {
        byte[] buf = new byte[32767];
        try {
            while (running) {
                int n = tunIn.read(buf);
                if (n <= 0) continue;
                byte[] packet = new byte[n];
                System.arraycopy(buf, 0, packet, 0, n);
                pool.execute(() -> handle(packet));
            }
        } catch (Exception e) {
            if (running && diag != null) diag.error("tun read: " + e);
        } finally {
            if (running) { // tunnel died under us: surface it, do not pretend
                running = false;
                if (diag != null) diag.setRunning(false, diag.pBlocklist());
            }
        }
    }
    private void handle(byte[] p) {
        try {
            if (p.length < 28) return;
            int version = (p[0] >> 4) & 0xf;
            int ipHeader, srcPort, dstPort;
            if (version == 4) {
                ipHeader = (p[0] & 0xf) * 4;
                if (ipHeader < 20 || p.length < ipHeader + 8) return;
                if ((p[9] & 0xff) != 17) return;
            } else if (version == 6) {
                ipHeader = 40;
                if (p.length < ipHeader + 8) return;
                if ((p[6] & 0xff) != 17) return; // next header UDP (no ext headers expected)
            } else return;
            srcPort = u16(p, ipHeader); dstPort = u16(p, ipHeader + 2);
            if (dstPort != 53) return;
            int dnsLen = p.length - ipHeader - 8;
            byte[] dns = new byte[dnsLen];
            System.arraycopy(p, ipHeader + 8, dns, 0, dnsLen);
            DnsPacket.Query q = DnsPacket.parse(dns, dnsLen);
            if (q == null) return;
            boolean blocked = blocklist.isBlocked(q.qname);
            diag.record(q.qname, blocked);
            byte[] response;
            if (blocked) {
                response = DnsPacket.nxdomain(dns, dnsLen, q);
                state.incrementBlocked();
            } else {
                response = forward(dns);
                if (response == null) return;
            }
            if (version == 4) writeResponse4(p, srcPort, response);
            else writeResponse6(p, srcPort, response);
        } catch (Exception ignored) {}
    }
    private byte[] forward(byte[] dns) {
        try (DatagramSocket s = new DatagramSocket()) {
            protect(s);
            s.setSoTimeout(4000);
            InetAddress up = InetAddress.getByName(UPSTREAM);
            s.send(new DatagramPacket(dns, dns.length, up, 53));
            byte[] buf = new byte[4096];
            DatagramPacket resp = new DatagramPacket(buf, buf.length);
            s.receive(resp);
            byte[] out = new byte[resp.getLength()];
            System.arraycopy(buf, 0, out, 0, resp.getLength());
            return out;
        } catch (Exception e) { return null; }
    }
    private synchronized void writeTun(byte[] out) {
        try { if (tunOut != null) tunOut.write(out); } // never close per-write (0.1.0 bug)
        catch (Exception e) { if (diag != null) diag.error("tun write: " + e); }
    }
    private void writeResponse4(byte[] req, int dstPort, byte[] dns) {
        int total = 20 + 8 + dns.length;
        byte[] out = new byte[total];
        out[0] = 0x45;
        out[2] = (byte) (total >> 8); out[3] = (byte) total;
        out[8] = 64; out[9] = 17;
        System.arraycopy(req, 16, out, 12, 4);
        System.arraycopy(req, 12, out, 16, 4);
        ipChecksum(out);
        int u = 20;
        out[u] = 0; out[u+1] = 53;
        out[u+2] = (byte) (dstPort >> 8); out[u+3] = (byte) dstPort;
        int ulen = 8 + dns.length;
        out[u+4] = (byte) (ulen >> 8); out[u+5] = (byte) ulen;
        System.arraycopy(dns, 0, out, 28, dns.length);
        udpChecksum4(out, ulen);
        writeTun(out);
    }
    private void writeResponse6(byte[] req, int dstPort, byte[] dns) {
        int ulen = 8 + dns.length;
        byte[] out = new byte[40 + ulen];
        out[0] = 0x60;
        out[4] = (byte) (ulen >> 8); out[5] = (byte) ulen;
        out[6] = 17; out[7] = 64;
        System.arraycopy(req, 24, out, 8, 16);  // src = original dst
        System.arraycopy(req, 8, out, 24, 16);  // dst = original src
        int u = 40;
        out[u] = 0; out[u+1] = 53;
        out[u+2] = (byte) (dstPort >> 8); out[u+3] = (byte) dstPort;
        out[u+4] = (byte) (ulen >> 8); out[u+5] = (byte) ulen;
        System.arraycopy(dns, 0, out, 48, dns.length);
        // UDP checksum over pseudo-header (src+dst+len+next) + segment; mandatory in v6
        long sum = 0;
        for (int i = 8; i < 40; i += 2) sum += u16(out, i);
        sum += ulen + 17;
        for (int i = 40; i < 40 + ulen; i += 2) {
            int v = (out[i] & 0xff) << 8;
            if (i + 1 < 40 + ulen) v |= out[i+1] & 0xff;
            sum += v;
        }
        while ((sum >> 16) != 0) sum = (sum & 0xffff) + (sum >> 16);
        int c = (int) (~sum & 0xffff);
        if (c == 0) c = 0xffff;
        out[46] = (byte) (c >> 8); out[47] = (byte) c;
        writeTun(out);
    }
    private static int u16(byte[] d, int o) { return ((d[o]&0xff)<<8)|(d[o+1]&0xff); }
    private static void ipChecksum(byte[] p) {
        long sum = 0;
        for (int i = 0; i < 20; i += 2) sum += u16(p, i);
        while ((sum >> 16) != 0) sum = (sum & 0xffff) + (sum >> 16);
        int c = (int) (~sum & 0xffff);
        p[10] = (byte) (c >> 8); p[11] = (byte) c;
    }
    private static void udpChecksum4(byte[] p, int ulen) {
        long sum = 0;
        for (int i = 12; i < 20; i += 2) sum += u16(p, i);
        sum += 17 + ulen;
        for (int i = 20; i < 20 + ulen; i += 2) {
            int v = (p[i] & 0xff) << 8;
            if (i + 1 < 20 + ulen) v |= p[i+1] & 0xff;
            sum += v;
        }
        while ((sum >> 16) != 0) sum = (sum & 0xffff) + (sum >> 16);
        int c = (int) (~sum & 0xffff);
        if (c == 0) c = 0xffff;
        p[26] = (byte) (c >> 8); p[27] = (byte) c;
    }
}
