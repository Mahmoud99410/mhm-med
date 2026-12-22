import com.mahmoud.mhm.*;
import java.util.*;
public class DaysTest {
  static int f=0;
  static long at(int y,int mo,int d,int h,int m){ Calendar c=Calendar.getInstance(); c.clear(); c.set(y,mo-1,d,h,m,0); return c.getTimeInMillis(); }
  static void eq(String w,long g,long e){ boolean ok=g==e; if(!ok)f++; System.out.println((ok?"OK  ":"FAIL")+" "+w+": "+g+(ok?"":" expected "+e)); }
  public static void main(String[] a){
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Amman"));
    // screenshot: 2 pills at 8:00, 6 left at 12:04 Thu 17/12 (today's dose done)
    Med m=new Med(); m.mode=Med.MODE_DAILY; m.dailyH=8; m.perDose=2; m.perDay=2; m.stockOn=true; m.stockTimes="480";
    m.refill(8,false,at(2026,12,17,7,0));
    long now=at(2026,12,17,12,4);
    eq("left", (long)m.remaining(now), 6);
    eq("days left", m.daysLeft(now), 3);
    eq("last day Sun 20/12", m.lastDay(now), at(2026,12,20,0,0));
    // same at 7:30 (today's dose still to come): 6 left -> today, Fri, Sat
    Med e=new Med(); e.mode=Med.MODE_DAILY; e.dailyH=8; e.perDose=2; e.perDay=2; e.stockOn=true; e.stockTimes="480";
    e.refill(6,false,at(2026,12,17,6,0));
    long n2=at(2026,12,17,7,30);
    eq("before dose: days", e.daysLeft(n2), 3);
    eq("before dose: last day Sat 19/12", e.lastDay(n2), at(2026,12,19,0,0));
    // entered just now in the edit screen (stockAt = now, after 8:00): 6 -> Fri,Sat,Sun
    Med p=new Med(); p.mode=Med.MODE_DAILY; p.perDose=2; p.perDay=2; p.stockOn=true; p.stockTimes="480"; p.stockQty=6; p.stockAt=now;
    eq("edit preview days", p.daysLeft(now), 3);
    // runs out today: 1 left before the 2-pill dose
    Med z=new Med(); z.mode=Med.MODE_DAILY; z.perDose=2; z.perDay=2; z.stockOn=true; z.stockTimes="480"; z.refill(1,false,at(2026,12,17,6,0));
    eq("runs out today", z.daysLeft(at(2026,12,17,7,0)), 0);
    System.out.println(f==0?"ALL PASSED":f+" FAILED");
  }
}
