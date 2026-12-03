import com.mahmoud.mhm.*;
import java.util.*;
public class FmtTest { public static void main(String[] a){
  TimeZone.setDefault(TimeZone.getTimeZone("Asia/Amman"));
  System.out.println(Store.amount(1,"حبة")+" | "+Store.amount(0.5,"حبة")+" | "+Store.amount(2,"كبسولة")+" | "+Store.amount(1.5,"حبة"));
  Med m=new Med(); m.strength="500 ملغ"; m.perDose=1; System.out.println(Store.doseText(m));
  System.out.println(Store.restLabel((1<<Calendar.FRIDAY)|(1<<Calendar.SATURDAY)));
  System.out.println(Store.periodWords(3,Med.UNIT_WEEK)+" | "+Store.periodWords(2,Med.UNIT_MONTH)+" | "+Store.days(4)+" | "+Store.days(12));
  System.out.println(Store.countdown(3*86400000L+5*3600000L)+" | "+Store.countdown(90*60000L));
  System.out.println(Ui.toLatinDigits("٧٨٫٥")+" -> "+Double.parseDouble(Ui.toLatinDigits("٧٨٫٥")));
  for(Vitamins.Preset p:Vitamins.ALL) System.out.println("  "+p.emoji+" "+p.name+" — "+p.strength+" — "+(p.mode==Med.MODE_PERIODIC?Store.periodWords(p.periodN,p.periodUnit):"يومياً")+" "+Store.clockHM(p.hour,0));
  System.out.println("ideal 172cm male="+Math.round(Health.idealWeight(172,0))+" female 160="+Math.round(Health.idealWeight(160,1)));
}}
