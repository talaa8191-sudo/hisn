import com.abdulrhman.hisn.LockState;
public class ClockTest {
  static void check(String n, boolean c){ System.out.println((c?"PASS ":"FAIL ")+n); if(!c) System.exit(1); }
  public static void main(String[] a){
    long D=86400000L, t0=1700000000000L;
    // same boot, 1 real hour passed, wall jumped +31 days -> only 1h counts
    check("forward jump ignored", LockState.effectiveNow(t0, 100000, 5, t0+31*D, 100000+3600000, 5, false)==t0+3600000);
    // same boot, wall set back 7 days, 2 real hours -> +2h
    check("rollback ignored", LockState.effectiveNow(t0, 100000, 5, t0-7*D, 100000+7200000, 5, false)==t0+7200000);
    // same boot, real 30 days -> lock genuinely ends
    check("real 30d passes", LockState.effectiveNow(t0, 0, 5, t0+30*D, 30*D, 5, false)==t0+30*D);
    // reboot, phone off 3 days, automatic (network) time on -> wall trusted
    check("reboot trusted wall", LockState.effectiveNow(t0, 999999, 5, t0+3*D, 60000, 6, true)==t0+3*D);
    // reboot, wall set back -> never backwards
    check("reboot rollback floor", LockState.effectiveNow(t0, 999999, 5, t0-3*D, 60000, 6, true)==t0);
    // 0.1.4: set date +31d with manual time, reboot -> only 24h credited
    check("reboot manual forward capped", LockState.effectiveNow(t0, 999999, 5, t0+31*D, 60000, 6, false)==t0+D);
    // reboot, manual time, honest small gap -> gap credited in full
    check("reboot manual honest gap", LockState.effectiveNow(t0, 999999, 5, t0+2*3600000, 60000, 6, false)==t0+2*3600000);
    // migration from 0.1.2 (no anchor stored): lastBoot=-2,lastElapsed=-1
    check("migration anchor", LockState.effectiveNow(t0, -1, -2, t0+3600000, 500000, 5, false)==t0+3600000);
    check("first run", LockState.effectiveNow(0,-1,-2,t0,0,5,false)==t0);
    System.out.println("ALL CLOCK TESTS PASSED");
  }
}
