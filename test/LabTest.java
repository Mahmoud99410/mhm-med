import com.mahmoud.mhm.*;
import java.util.*; import java.text.*;
public class LabTest { public static void main(String[] a){
  TimeZone.setDefault(TimeZone.getTimeZone("Asia/Amman"));
  String txt = String.join("\n",
   "AL-NOOR MEDICAL LABORATORIES  Amman - Jordan  Tel: 06 5512345",
   "Patient Name: Mahmoud Ahmad      Age/Sex: 34 Y / M",
   "Registered: 02/11/2026 08:15     Collected: 03/11/2026 09:20",
   "Reported : 03-Nov-2026",
   "Test                     Result    Unit        Reference Range",
   "Haemoglobin (Hb)         13.1      g/dL        13.0 - 17.0",
   "RBC Count                4.6       x10^6/uL    4.5 - 5.5",
   "WBC                      7.2       x10^3/uL    4.0 - 11.0",
   "Platelets                250       x10^3/uL    150 - 410",
   "Glycated Haemoglobin (HbA1c)   6.4   %    4.0 - 5.6",
   "Fasting Blood Sugar      112   mg/dL   70 - 100   H",
   "Serum Creatinine         1.42      mg/dL       0.70 - 1.30   H",
   "Blood Urea               38        mg/dL       15 - 45",
   "eGFR                     58        mL/min/1.73m2   > 90",
   "Uric Acid                6.1       mg/dL       3.5 - 7.2",
   "Total Cholesterol        212       mg/dL       < 200",
   "HDL Cholesterol          41        mg/dL       > 40",
   "LDL Cholesterol          138       mg/dL       < 100",
   "Triglycerides            165       mg/dL       < 150",
   "SGPT (ALT)               32        U/L         7 - 56",
   "SGOT (AST)               28        U/L         10 - 40",
   "Bilirubin Direct         0.2       mg/dL       0.0 - 0.3",
   "Total Bilirubin          0.8       mg/dL       0.1 - 1.2",
   "TSH                      2.1       uIU/mL      0.4 - 4.0",
   "25-OH Vitamin D          18.5      ng/mL       30 - 100",
   "Vitamin B12              310       pg/mL       200 - 900",
   "Ferritin                 22        ng/mL       30 - 400",
   "Potassium (K)            4.3       mmol/L      3.5 - 5.1",
   "Sodium                   139       mmol/L      135 - 145",
   "CRP                      3         mg/L        < 5",
   "ABO Blood Group : O      Rh (D) Factor : Positive");
  Labs.Parsed p = Labs.parse(txt);
  SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd");
  System.out.println("date="+f.format(new Date(p.date))+"  blood="+p.bloodGroup+"  results="+p.results.size());
  for (Labs.Result r : p.results) System.out.printf("  %-10s %-8s %-14s [%s] %s%n", r.key, Labs.fmt(r.value), r.unit, Labs.rangeText(r), r.status()==1?"HIGH":r.status()==-1?"LOW":"ok");
  // SI units / other formats
  Labs.Parsed q = Labs.parse("Sample Date: 2026-10-01\nCreatinine 125 umol/L 53-115\nGlucose 6.1 mmol/L\nHemoglobin 128 g/L\nBlood Group: A Negative\n");
  System.out.println("date2="+f.format(new Date(q.date))+" blood2="+q.bloodGroup);
  for (Labs.Result r : q.results) System.out.println("  "+r.key+" "+Labs.fmt(r.value)+" "+r.unit+" ["+Labs.rangeText(r)+"] status="+r.status());
  // compare
  Labs.Result now=new Labs.Result(); now.key="creatinine"; now.value=1.42; now.unit="mg/dL"; now.low=0.7; now.high=1.3;
  Labs.Result prev=new Labs.Result(); prev.key="creatinine"; prev.value=1.1; prev.unit="mg/dL"; prev.low=0.7; prev.high=1.3;
  System.out.println("creatinine 1.1 -> 1.42: "+Labs.compare(now,prev)+" (expect -1 worse)");
  Labs.Result h1=new Labs.Result(); h1.key="hb"; h1.value=11.2; h1.unit="g/dL"; h1.low=12; h1.high=17.5;
  Labs.Result h2=new Labs.Result(); h2.key="hb"; h2.value=13.1; h2.unit="g/dL"; h2.low=12; h2.high=17.5;
  System.out.println("hb 11.2 -> 13.1: "+Labs.compare(h2,h1)+" (expect 1 better)");
  System.out.println("dates: "+Labs.findDate("Date: Oct 5, 2026 report")+" "+f.format(new Date(Labs.findDate("Date: Oct 5, 2026 report"))));
  System.out.println("names: "+Labs.nameCandidates("PANADOL Extra\nParacetamol 500mg Caffeine 65mg\n24 Film Coated Tablets\nGSK"));
}}
