import com.abdulrhman.hisn.*;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
public class DnsTest {
    static byte[] query(String name, int id) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(id>>8); o.write(id); o.write(0x01); o.write(0x00);
        o.write(0); o.write(1); o.write(0); o.write(0); o.write(0); o.write(0); o.write(0); o.write(0);
        for (String label : name.split("\\.")) { o.write(label.length()); o.write(label.getBytes("UTF-8")); }
        o.write(0); o.write(0); o.write(1); o.write(0); o.write(1);
        return o.toByteArray();
    }
    static void check(String label, boolean cond) {
        System.out.println((cond?"PASS ":"FAIL ")+label);
        if (!cond) System.exit(1);
    }
    public static void main(String[] a) throws Exception {
        Blocklist bl = new Blocklist();
        bl.load(new FileInputStream(a[0]));
        System.out.println("blocklist size="+bl.size());
        check("size>70000", bl.size()>70000);
        check("pornhub blocked", bl.isBlocked("www.pornhub.com") || bl.isBlocked("pornhub.com"));
        check("subdomain blocked", bl.isBlocked("cdn.pornhub.com") || bl.isBlocked("x.y.pornhub.com"));
        check("google allowed", !bl.isBlocked("www.google.com"));
        check("doh host blocked", bl.isBlocked("cloudflare-dns.com"));
        check("null safe", !bl.isBlocked(null));
        byte[] q = query("www.pornhub.com", 0x1234);
        DnsPacket.Query parsed = DnsPacket.parse(q, q.length);
        check("parse qname", parsed!=null && parsed.qname.equals("www.pornhub.com") && parsed.id==0x1234);
        byte[] nx = DnsPacket.nxdomain(q, q.length, parsed);
        check("nxdomain rcode", (nx[3]&0x0f)==3 && ((nx[2]&0x80)!=0));
        check("nxdomain id", ((nx[0]&0xff)<<8|(nx[1]&0xff))==0x1234);
        check("malformed short", DnsPacket.parse(new byte[]{1,2,3},3)==null);
        check("malformed label overflow", DnsPacket.parse(new byte[20],20)==null);
        byte[] bad = query("a.com",1); bad[12]= (byte)200;
        check("malformed label len", DnsPacket.parse(bad,bad.length)==null);
        check("kw porn substring", bl.isBlocked("bestpornsite.example"));
        check("kw porn label", bl.isBlocked("porn.example.org"));
        check("kw xxx", bl.isBlocked("xxxvideos.example"));
        check("kw hentai", bl.isBlocked("hentai-haven.example"));
        check("kw erotic", bl.isBlocked("eroticstories.example"));
        check("kw nudity token", bl.isBlocked("nudity.example"));
        check("kw adult token", bl.isBlocked("adult-friendfinder.example"));
        check("kw sex token", bl.isBlocked("sex.example"));
        check("kw sexvideo", bl.isBlocked("sexvideo.example"));
        check("kw livesex", bl.isBlocked("livesex.example"));
        check("fp essex allowed", !bl.isBlocked("www.essex.ac.uk"));
        check("fp sussex allowed", !bl.isBlocked("www.sussex.ac.uk"));
        check("fp sexton allowed", !bl.isBlocked("sexton.example"));
        check("fp middlesex allowed", !bl.isBlocked("middlesex.example"));
        check("fp adultswim allowed", !bl.isBlocked("www.adultswim.com"));
        check("fp analysis allowed", !bl.isBlocked("analysis.example"));
        check("fp google allowed kw", !bl.isBlocked("www.google.com"));
        // Quiet mode logic
        check("quiet hide when opt-in+on+notif", QuietLogic.shouldHide(true,true,true));
        check("quiet no hide without opt-in", !QuietLogic.shouldHide(false,true,true));
        check("quiet no hide when protection off", !QuietLogic.shouldHide(true,false,true));
        check("quiet no hide when notif denied", !QuietLogic.shouldHide(true,true,false));
        check("quiet restore when protection off", QuietLogic.shouldRestore(true,true,false,true,0));
        check("quiet restore when opted out", QuietLogic.shouldRestore(true,false,true,true,0));
        check("quiet restore when notif denied", QuietLogic.shouldRestore(true,true,true,false,0));
        check("quiet stay hidden while vpn up", !QuietLogic.shouldRestore(true,true,true,true,0));
        check("quiet stay hidden vpn down brief", !QuietLogic.shouldRestore(true,true,true,true,60_000));
        check("quiet restore vpn down long", QuietLogic.shouldRestore(true,true,true,true,QuietLogic.VPN_DOWN_RESTORE_MS));
        check("quiet nothing to restore", !QuietLogic.shouldRestore(false,true,false,false,999_999_999));
        System.out.println("ALL TESTS PASSED");
    }
}
