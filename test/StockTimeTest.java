import com.mahmoud.mhm.*;
import java.util.*;
public class StockTimeTest {
  static int fails=0,n=0;
  static long at(int y,int mo,int d,int h,int m){ Calendar c=Calendar.getInstance(); c.clear(); c.set(y,mo-1,d,h,m,0); return c.getTimeInMillis(); }
  static void eq(String w,double g,double e){ n++; boolean ok=Math.abs(g-e)<1e-6; if(!ok)fails++; System.out.println((ok?"OK  ":"FAIL")+" "+w+": "+g+(ok?"":"  expected "+e)); }
  public static void main(String[] a){
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Amman"));
    // morning 8:00 + evening 20:00, 1 pill each, reminders OFF
    Med m=new Med(); m.mode=Med.MODE_DAILY; m.perDose=1; m.perDay=2; m.stockOn=true; m.active=false; m.stockTimes="480,1200";
    m.refill(30,false,at(2026,12,3,7,0));
    eq("07:30 nothing yet", m.remaining(at(2026,12,3,7,30)), 30);
    eq("08:00 morning dose off", m.remaining(at(2026,12,3,8,0)), 29);
    eq("19:59 still 29", m.remaining(at(2026,12,3,19,59)), 29);
    eq("20:00 evening dose off", m.remaining(at(2026,12,3,20,0)), 28);
    eq("next day 09:00", m.remaining(at(2026,12,4,9,0)), 27);
    eq("runs out: 28 left at night -> 14 days", m.daysLeft(at(2026,12,3,21,0)), 15);
    // taken early (07:40) -> deducted immediately, not twice at 08:00
    Med e=new Med(); e.mode=Med.MODE_DAILY; e.dailyH=8; e.perDose=1; e.perDay=1; e.stockOn=true;
    e.refill(10,false,at(2026,12,3,6,0)); e.active=true; e.taken(at(2026,12,3,7,40),at(2026,12,3,7,40));
    eq("taken early -> 9 right away", e.remaining(at(2026,12,3,7,41)), 9);
    eq("at 08:00 still 9", e.remaining(at(2026,12,3,8,1)), 9);
    // entered after the morning dose: morning not deducted that day
    Med f=new Med(); f.mode=Med.MODE_DAILY; f.perDay=2; f.stockOn=true; f.stockTimes="480,1200"; f.refill(10,false,at(2026,12,3,12,0));
    eq("entered at noon", f.remaining(at(2026,12,3,13,0)), 10);
    eq("evening", f.remaining(at(2026,12,3,20,30)), 9);
    // extra dose in automatic mode
    m.addIntake(at(2026,12,4,10,0),2);
    eq("extra dose 2", m.remaining(at(2026,12,4,11,0)), 25);
    m.undoIntake();
    eq("undo extra", m.remaining(at(2026,12,4,11,0)), 27);
    // typed different amount on alert (3 instead of 1): +2
    RingService.applyTaken(m,3,at(2026,12,4,20,0));
    eq("alert: typed 3 at 20:00", m.remaining(at(2026,12,4,20,1)), 24);
    // interval mode default slots from cycle start
    Med iv=new Med(); iv.mode=Med.MODE_INTERVAL; iv.interval=480; iv.count=2; iv.perDose=1; iv.perDay=3; iv.stockOn=true;
    iv.cycleStart=at(2026,12,1,7,0); iv.refill(9,false,at(2026,12,3,6,0));
    eq("interval slots 7,15,23 -> at 16:00 two used", iv.remaining(at(2026,12,3,16,0)), 7);
    // migration from v11 (whole-day counting)
    Med o=new Med(); o.mode=Med.MODE_DAILY; o.perDay=2; o.stockOn=true; o.stockQty=30; o.stockAt=at(2026,11,30,10,0); o.intakes.add(new long[]{at(2026,12,1,9,0),1000});
    o.migrateStock(at(2026,12,3,9,0));
    eq("migrated: 30 - 3 days*2 = 24 at start of today", o.stockQty, 24);
    eq("migrated: old extras cleared", o.intakes.size(), 0);
    System.out.println(fails==0?"ALL "+n+" PASSED":fails+" FAILED");
  }
}
