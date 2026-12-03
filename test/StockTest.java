import com.mahmoud.mhm.*;
import java.util.*;
public class StockTest {
  static int fails=0,n=0;
  static long at(int y,int mo,int d,int h,int m){ Calendar c=Calendar.getInstance(); c.clear(); c.set(y,mo-1,d,h,m,0); return c.getTimeInMillis(); }
  static void eq(String w,double g,double e){ n++; boolean ok=Math.abs(g-e)<1e-6; if(!ok)fails++; System.out.println((ok?"OK  ":"FAIL")+" "+w+": "+g+(ok?"":"  expected "+e)); }
  public static void main(String[] a){
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Amman"));
    Med m=new Med(); m.mode=Med.MODE_DAILY; m.perDose=1; m.perDay=2; m.stockOn=true; m.stockManual=true;
    m.refill(30,false,at(2026,11,1,8,0));
    eq("start 30", m.remaining(at(2026,11,1,9,0)), 30);
    // nothing logged -> estimate from perDay (2/day): 30 left -> lasts 15 days from today
    eq("days left by plan", m.daysLeft(at(2026,11,1,9,0)), 15);
    // no schedule deduction in manual mode
    eq("no auto deduction after 5 days", m.remaining(at(2026,11,6,9,0)), 30);
    // log 1 per day for 4 days (Nov 2..5)
    for(int d=2; d<=5; d++) m.addIntake(at(2026,11,d,10,0),1);
    eq("remaining after 4 logged", m.remaining(at(2026,11,5,20,0)), 26);
    eq("rate from record (Nov 2-5 = 4 days)", m.dailyRate(at(2026,11,5,20,0)), 1);
    eq("days left at real rate", m.daysLeft(at(2026,11,5,20,0)), 27);
    // taken() from the alert logs perDose
    m.active=false; m.taken(at(2026,11,6,9,0),at(2026,11,6,9,0));
    eq("taken logs a dose", m.remaining(at(2026,11,6,9,1)), 25);
    eq("today logged", m.intakeToday(at(2026,11,6,12,0)), 1);
    m.addIntake(at(2026,11,6,13,0),2.5);
    eq("custom amount", m.remaining(at(2026,11,6,14,0)), 22.5);
    m.undoIntake();
    eq("undo", m.remaining(at(2026,11,6,14,0)), 25);
    // intakes before a refill do not count
    m.refill(10,true,at(2026,11,7,8,0));
    eq("refill adds to remaining", m.remaining(at(2026,11,7,9,0)), 35);
    m.addIntake(at(2026,11,7,10,0),1);
    eq("after refill", m.remaining(at(2026,11,7,11,0)), 34);
    // runs out today
    Med z=new Med(); z.stockOn=true; z.stockManual=true; z.perDay=2; z.refill(1,false,at(2026,11,1,8,0));
    eq("runs out today", z.daysLeft(at(2026,11,1,9,0)), 0);
    // auto mode unaffected
    Med s=new Med(); s.mode=Med.MODE_DAILY; s.stockOn=true; s.perDay=2; s.refill(60,false,at(2026,11,1,12,0));
    eq("auto still by schedule", s.remaining(at(2026,11,11,9,0)), 40);
    // typed amount from the notification
    Med q=new Med(); q.mode=Med.MODE_DAILY; q.perDose=1; q.perDay=2; q.stockOn=true; q.stockManual=true; q.refill(20,false,at(2026,11,1,8,0));
    RingService.applyTaken(q,3,at(2026,11,1,9,0));
    eq("manual: typed 3", q.remaining(at(2026,11,1,10,0)), 17);
    Med w=new Med(); w.mode=Med.MODE_DAILY; w.perDose=1; w.perDay=2; w.stockOn=true; w.refill(20,false,at(2026,11,1,8,0));
    RingService.applyTaken(w,3,at(2026,11,1,9,0));
    eq("auto: typed 3 vs usual 1 -> extra 2", w.remaining(at(2026,11,1,10,0)), 16);
    eq("auto: next day schedule still applies", w.remaining(at(2026,11,2,10,0)), 14);
    RingService.applyTaken(w,-1,at(2026,11,2,9,0));
    eq("auto: plain taken no change", w.remaining(at(2026,11,2,10,0)), 14);
    System.out.println(fails==0?"ALL "+n+" PASSED":fails+" FAILED");
  }
}
