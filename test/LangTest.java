import com.mahmoud.mhm.*;
import java.util.*; import java.nio.file.*;
public class LangTest { public static void main(String[] a) throws Exception {
  TimeZone.setDefault(TimeZone.getTimeZone("Asia/Amman"));
  L.load(new String(java.nio.file.Files.readAllBytes(Paths.get("assets/i18n/en.tsv")), "UTF-8"));
  System.out.println("dictionary="+L.size());
  for (int pass=0; pass<2; pass++) {
    L.setEnglish(pass==1);
    System.out.println("=== "+(pass==1?"English":"Arabic"));
    System.out.println(Store.amount(1,"حبة")+" | "+Store.amount(0.5,"حبة")+" | "+Store.amount(2,"كبسولة")+" | "+Store.amount(3,"ملل"));
    Med m=new Med(); m.strength="500 mg"; m.perDose=2; m.unit="حبة"; System.out.println(Store.doseText(m));
    System.out.println(Store.restLabel((1<<Calendar.FRIDAY)|(1<<Calendar.SATURDAY)));
    System.out.println(Store.periodWords(3,Med.UNIT_WEEK)+" | "+Store.periodWords(1,Med.UNIT_MONTH)+" | "+Store.days(1)+" | "+Store.days(12)+" | "+Store.times(3)+" | "+Store.intervalWords(150));
    System.out.println(Store.countdown(3*86400000L+5*3600000L)+" | "+Store.clockHM(21,5)+" | "+Store.dateLong(1790000000000L)+" | "+Appt.daysWords(5));
    System.out.println(L.t("حان وقت الدواء")+" | "+L.t("تحسّن")+" | "+L.t(Health.BP_LABELS[2])+" | "+L.t("الحديد"));
    Labs.Result r=Labs.parse("LDL Cholesterol 138 mg/dL < 100").results.get(0);
    System.out.println(r.displayName()+" / "+r.otherName()+" : "+Labs.fmt(r.value)+" "+r.unit+" ["+Labs.rangeText(r)+"] "+Labs.statusAr(r)+" "+Labs.pctText(r));
    Labs.Result f=Labs.parse("Serum Ferritin 8.4 ng/mL 13 - 150").results.get(0);
    System.out.println(f.displayName()+" / "+f.otherName()+" "+Labs.pctText(f));
    Labs.Result b=Labs.parse("Vitamin B12 187 pg/mL 197 - 771").results.get(0);
    Labs.Result b0=new Labs.Result(); b0.key="b12"; b0.value=150; b0.unit="pg/mL"; b0.low=197; b0.high=771;
    System.out.println(b.displayName()+": "+Labs.verdict(Labs.compare(b,b0))+" change "+Labs.pct(Labs.change(b,b0)));
    System.out.println(L.t("فيتامين د (D3)")+" | reverse: "+L.t("Vitamin D (D3)"));
  }
}}
