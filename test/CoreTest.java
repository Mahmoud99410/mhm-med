import com.mahmoud.mhm.*;
import java.text.SimpleDateFormat; import java.util.*;
public class CoreTest {
  static int fails=0, n=0;
  static String f(long t){ return t==0?"-":new SimpleDateFormat("EEE yyyy-MM-dd HH:mm",Locale.US).format(new Date(t)); }
  static void eq(String w,long g,long e){ n++; boolean ok=g==e; if(!ok)fails++; System.out.println((ok?"OK  ":"FAIL")+" "+w+": "+f(g)+(ok?"":"  expected "+f(e))); }
  static void eqd(String w,double g,double e){ n++; boolean ok=Math.abs(g-e)<1e-6; if(!ok)fails++; System.out.println((ok?"OK  ":"FAIL")+" "+w+": "+g+(ok?"":"  expected "+e)); }
  static long at(int y,int mo,int d,int h,int m){ Calendar c=Calendar.getInstance(); c.clear(); c.set(y,mo-1,d,h,m,0); return c.getTimeInMillis(); }
  static Med per(int nn,int unit,int y,int mo,int d,int h){ Med m=new Med(); m.mode=Med.MODE_PERIODIC; m.periodN=nn; m.periodUnit=unit; m.anchorY=y; m.anchorMo=mo-1; m.anchorD=d; m.dailyH=h; return m; }
  public static void main(String[] a){
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Amman"));
    // ---- interval + resync (v2) ----
    Med m=new Med(); m.interval=120; m.count=3; m.start(at(2026,11,17,8,0),at(2026,11,17,8,0));
    eq("first reminder", m.nextAt, at(2026,11,17,10,0));
    m.onFire(at(2026,11,17,10,0),at(2026,11,17,10,0)); m.taken(at(2026,11,17,10,5),at(2026,11,17,10,5)); eq("resync +5min", m.nextAt, at(2026,11,17,12,5));
    Med x=new Med(); x.interval=120; x.count=4; x.start(at(2026,11,17,8,0),at(2026,11,17,8,0)); x.onFire(at(2026,11,17,10,0),at(2026,11,17,10,0)); x.missed(); x.taken(at(2026,11,17,10,40),at(2026,11,17,10,40)); eq("late after missed", x.nextAt, at(2026,11,17,12,40));
    Med e=new Med(); e.interval=120; e.count=4; e.start(at(2026,11,17,8,0),at(2026,11,17,8,0)); e.taken(at(2026,11,17,9,30),at(2026,11,17,9,30)); eq("early take", e.nextAt, at(2026,11,17,11,30));
    // ---- daily + rest days ----
    Med d=new Med(); d.mode=Med.MODE_DAILY; d.dailyH=21; d.restMask=1<<Calendar.FRIDAY; // Tue Nov 17 2026
    d.start(0,at(2026,11,19,22,0)); eq("daily skips Friday rest day", d.nextAt, at(2026,11,21,21,0));
    // ---- periodic (v3) ----
    long now=at(2026,10,23,7,0);
    Med w=per(1,Med.UNIT_WEEK,2026,10,20,9); w.start(0,now); eq("weekly", w.nextAt, at(2026,10,27,9,0));
    Med vd=per(3,Med.UNIT_WEEK,2026,11,1,9); vd.start(0,at(2026,11,17,7,0)); eq("vitamin D every 3 weeks", vd.nextAt, at(2026,11,22,9,0));
    Med m1=per(1,Med.UNIT_MONTH,2026,1,31,10); m1.start(0,now); m1.onFire(m1.nextAt,m1.nextAt); eq("monthly Jan31 -> Nov30", m1.nextAt, at(2026,11,30,10,0));
    // ---- stock ----
    Med s=new Med(); s.mode=Med.MODE_DAILY; s.stockOn=true; s.perDay=2; s.refill(60,false,at(2026,11,1,12,0)); s.alertDays=4;
    eqd("stock on refill day", s.remaining(at(2026,11,1,20,0)), 60);
    eqd("stock after 10 days (2/day)", s.remaining(at(2026,11,11,9,0)), 40);
    eq("run-out day (today's 9:00 dose already off)", s.runOutDay(at(2026,11,11,9,0)), at(2026,12,2,0,0));
    System.out.println("    daysLeft="+s.daysLeft(at(2026,11,11,9,0))+" (expect 20) low="+s.stockLow(at(2026,11,11,9,0)));
    System.out.println("    low on Nov 27? "+s.stockLow(at(2026,11,27,9,0))+" daysLeft="+s.daysLeft(at(2026,11,27,9,0))+" (expect true, 4)");
    Med r=new Med(); r.mode=Med.MODE_DAILY; r.stockOn=true; r.perDay=1; r.restMask=(1<<Calendar.FRIDAY)|(1<<Calendar.SATURDAY); r.refill(10,false,at(2026,11,16,9,0)); // Monday
    eqd("rest days not deducted (Mon16->Mon23: 5 use days)", r.remaining(at(2026,11,23,9,0)), 5);
    eq("run-out with rest days", r.runOutDay(at(2026,11,23,9,0)), at(2026,12,1,0,0));
    r.refill(30,true,at(2026,11,23,10,0)); eqd("refill adds to remaining", r.remaining(at(2026,11,23,11,0)), 35);
    Med pv=per(3,Med.UNIT_WEEK,2026,11,1,9); pv.stockOn=true; pv.perDose=1; pv.refill(4,false,at(2026,11,1,8,0));
    eqd("periodic stock after 2 occurrences", pv.remaining(at(2026,11,23,9,0)), 2);
    eq("periodic run-out = 5th occurrence (Jan 24)", pv.runOutDay(at(2026,11,23,9,0)), at(2027,1,24,0,0));
    // ---- appointments ----
    Appt p=new Appt(); p.y=2026; p.mo=10; p.d=26; p.h=10; p.mi=30; p.plan(at(2026,11,17,9,0));
    eq("appt 3 days before", p.nextAt, at(2026,11,23,10,0)); p.onFire(p.nextAt); p.onFire(p.nextAt); p.onFire(p.nextAt); eq("appt morning of", p.nextAt, at(2026,11,26,7,0));
    // ---- health ----
    eqd("BMI 80kg 175cm", Math.round(Health.bmi(80,175)*10)/10.0, 26.1);
    double[] rg=Health.healthyRange(175); System.out.println("    healthy 175cm: "+Math.round(rg[0])+"-"+Math.round(rg[1])+"  ideal male="+Math.round(Health.idealWeight(175,0))+" female="+Math.round(Health.idealWeight(165,1)));
    n++; if(Health.bpLevel(118,76)!=0||Health.bpLevel(125,78)!=1||Health.bpLevel(135,85)!=2||Health.bpLevel(150,95)!=3||Health.bpLevel(190,100)!=4){fails++;System.out.println("FAIL bp levels");} else System.out.println("OK   bp levels");
    ArrayList<Health.Bp> bp=new ArrayList<>(); for(int i=0;i<20;i++) bp.add(new Health.Bp(at(2026,11,17,8,0)-i*86400000L,120,80,70,98));
    Health.sortBp(bp); int rm=Health.removeNewest(bp,7); n++; if(rm!=7||bp.size()!=13){fails++;System.out.println("FAIL removeNewest");} else System.out.println("OK   remove newest 7 -> 13 left");
    int old=Health.removeBpOlderThan(bp,8,at(2026,11,17,9,0)); System.out.println("    removed older than 8 days: "+old+" left "+bp.size());
    System.out.println(fails==0?"ALL "+n+" PASSED":fails+" FAILED of "+n);
  }
}
