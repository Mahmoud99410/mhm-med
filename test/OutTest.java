import com.mahmoud.mhm.*;
import java.util.*;
public class OutTest {
  static int f=0;
  static long at(int y,int mo,int d,int h,int m){ Calendar c=Calendar.getInstance(); c.clear(); c.set(y,mo-1,d,h,m,0); return c.getTimeInMillis(); }
  static void ok(String w,boolean b){ if(!b)f++; System.out.println((b?"OK  ":"FAIL")+" "+w); }
  public static void main(String[] a){
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Amman"));
    Med m=new Med(); m.mode=Med.MODE_DAILY; m.dailyH=8; m.perDose=2; m.perDay=2; m.stockOn=true; m.stockTimes="480"; m.active=true;
    m.refill(6,false,at(2026,12,17,7,0));
    ok("not out on 18th", !m.stockOut(at(2026,12,18,9,0)));
    ok("out on 19th after the third dose (6 pills, 2 a day)", m.stockOut(at(2026,12,19,9,0)));
    ok("still out on 20th", m.stockOut(at(2026,12,20,9,0)));
    ok("out paused", m.outPaused(at(2026,12,21,9,0)));
    m.pauseWhenOut=false;
    ok("not paused when option off", !m.outPaused(at(2026,12,21,9,0)));
    // 1 left with 2-pill doses = out
    Med h=new Med(); h.mode=Med.MODE_DAILY; h.perDose=2; h.perDay=2; h.stockOn=true; h.stockTimes="480"; h.refill(1,false,at(2026,12,17,9,0));
    ok("1 left < dose 2 -> out", h.stockOut(at(2026,12,17,10,0)));
    // alerts count
    m.stockAlertMax=3; m.stockAlertCount=3; ok("3 of 3 sent -> no more", !m.stockAlertAllowed());
    m.refill(30,false,at(2026,12,22,9,0)); ok("refill resets count", m.stockAlertCount==0 && m.stockAlertAllowed());
    m.stockAlertMax=0; ok("off", !m.stockAlertAllowed());
    // taken at 7:40, refilled at 7:45, dose time 8:00 -> that dose must not be taken off the new stock
    Med k=new Med(); k.mode=Med.MODE_DAILY; k.dailyH=8; k.perDose=1; k.perDay=1; k.stockOn=true; k.stockTimes="480"; k.active=true;
    k.refill(1,false,at(2026,12,21,9,0));
    k.start(at(2026,12,21,9,0),at(2026,12,21,9,0));
    k.taken(at(2026,12,22,7,40),at(2026,12,22,7,40));
    ok("taken early -> 0 left", k.remaining(at(2026,12,22,7,41))==0);
    k.refill(30,true,at(2026,12,22,7,45));
    ok("30 after refill", k.remaining(at(2026,12,22,7,46))==30);
    ok("still 30 after 8:00", k.remaining(at(2026,12,22,9,0))==30);
    ok("30 days left", k.daysLeft(at(2026,12,22,9,0))==30);
    ok("29 next day", k.remaining(at(2026,12,23,9,0))==29);
    // same day refill without an early dose still counts today's dose
    Med w=new Med(); w.mode=Med.MODE_DAILY; w.perDose=1; w.perDay=2; w.stockOn=true; w.stockTimes="480,1200"; w.refill(10,false,at(2026,12,22,7,0));
    ok("normal: 9 at noon", w.remaining(at(2026,12,22,12,0))==9);
    ok("normal: 8 at night", w.remaining(at(2026,12,22,21,0))==8);
    System.out.println(f==0?"ALL PASSED":f+" FAILED");
  }
}
