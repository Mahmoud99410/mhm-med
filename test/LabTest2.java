import com.mahmoud.mhm.*;
import java.util.*;
public class LabTest2 { public static void main(String[] a){
  String[][] cases = {
   {"Vitamin D, 25-Hydroxy        18.5   ng/mL   30 - 100","vitd","18.5"},
   {"25(OH) Vitamin D3   22 ng/ml","vitd","22"},
   {"Vit. D Total (25 OH)  41.2 ng/mL","vitd","41.2"},
   {"Vitamin B12 (Cyanocobalamin)   187  pg/mL  197 - 771","b12","187"},
   {"Vit B12   450 pg/ml","b12","450"},
   {"Serum Ferritin   8.4  ng/mL   13 - 150","ferritin","8.4"},
   {"Iron (Fe)   45  ug/dL  50-170","iron","45"},
   {"Serum Iron   12 umol/L","iron","12"},
   {"TIBC   420  ug/dL  250 - 450","tibc","420"},
   {"Transferrin Saturation   11  %  20 - 50","tsat","11"},
   {"Transferrin  310 mg/dL","transferrin","310"},
   {"Folate (serum)  6.2 ng/mL","folate","6.2"},
   {"MCHC  33.1 g/dL 32-36","mchc","33.1"},
   {"MCH 28.2 pg 27 - 33","mch","28.2"},
   {"Mean Corpuscular Hemoglobin Concentration 31 g/dl","mchc","31"},
   {"RDW-CV 15.2 % 11.5-14.5","rdw","15.2"},
   {"Neutrophils 62 % 40 - 75","neut","62"},
   {"Lymphocytes 30 %","lymph","30"},
   {"Eosinophils 0.3 x10^3/uL","eos","0.3"},
   {"MPV 9.8 fL","mpv","9.8"},
   {"Platelet Count 250 x10^3/uL","plt","250"},
   {"Gamma GT 75 U/L 8-61","ggt","75"},
   {"GGT 30 U/L","ggt","30"},
   {"Bilirubin, Direct 0.4 mg/dL 0 - 0.3","dbili","0.4"},
   {"Indirect Bilirubin 0.6 mg/dl","ibili","0.6"},
   {"Total Protein 7.1 g/dL","tp","7.1"},
   {"Albumin 4.2 g/dL","albumin","4.2"},
   {"Globulin 2.9 g/dL","glob","2.9"},
   {"Alkaline Phosphatase 90 U/L","alp","90"},
   {"Phosphorus 3.9 mg/dL","phos","3.9"},
   {"Chloride 101 mmol/L","cl","101"},
   {"VLDL Cholesterol 33 mg/dL","vldl","33"},
   {"Non-HDL Cholesterol 160 mg/dl","nonhdl","160"},
   {"LDL-C 165 mg/dL < 100","ldl","165"},
   {"HDL Cholesterol 38 mg/dL > 40","hdl","38"},
   {"Lp(a) 45 mg/dL","lpa","45"},
   {"Microalbumin/Creatinine Ratio 45 mg/g < 30","acr","45"},
   {"2 Hr Post Prandial Glucose 180 mg/dL","pp2","180"},
   {"Glucose (Fasting) 95 mg/dL","fbs","95"},
   {"Estimated Average Glucose 140 mg/dL","",""},
   {"Insulin (Fasting) 18 uIU/mL","insulin","18"},
   {"C-Peptide 2.1 ng/mL","cpep","2.1"},
   {"Free T4 1.2 ng/dL","ft4","1.2"},
   {"T3 Total 110 ng/dL","t3","110"},
   {"Anti-TPO 120 IU/mL < 34","antitpo","120"},
   {"Testosterone, Total 4.5 ng/mL","testo","4.5"},
   {"Prolactin 30 ng/mL","prl","30"},
   {"Parathyroid Hormone (PTH) 80 pg/mL 15-65","pth","80"},
   {"Beta HCG < 2 mIU/mL","hcg","2"},
   {"CA-125 20 U/mL","ca125","20"},
   {"CA 19-9 12 U/mL","ca199","12"},
   {"Calcium 9.4 mg/dL","ca","9.4"},
   {"Ca++ 9.1 mg/dL","ca","9.1"},
   {"Troponin I (hs) 5 ng/L","trop","5"},
   {"CK-MB 18 U/L","ckmb","18"},
   {"CPK 150 U/L","ck","150"},
   {"NT-proBNP 300 pg/mL","ntbnp","300"},
   {"Homocysteine 17 umol/L","hcy","17"},
   {"Rheumatoid Factor (Quantitative) 8 IU/mL","rf","8"},
   {"ASO Titer 150 IU/mL","aso","150"},
   {"Prothrombin Time 12.5 sec","pt","12.5"},
   {"APTT 30 sec","aptt","30"},
   {"D-Dimer 0.3 ug/mL FEU","ddimer","0.3"},
   {"Lipase 40 U/L","lipase","40"},
   {"Magnesium 2.0 mg/dL","mg","2.0"},
   {"ESR 25 mm/1st hr","esr","25"},
   {"فيتامين د   15 ng/ml","vitd","15"},
   {"مخزون الحديد ١٢ ng/ml","ferritin","12"},
   {"السكر التراكمي 6.8 %","hba1c","6.8"},
   {"HbA1c (IFCC) 52 mmol/mol","hba1c","52"},
   {"Zinc 70 ug/dL","zinc","70"},
   {"Hemoglobin 11.2 g/dL 12-15.5","hb","11.2"},
  };
  int ok=0;
  for (String[] c: cases){
    Labs.Parsed p=Labs.parse(c[0]);
    String got = p.results.isEmpty()? "" : p.results.get(0).key+"="+Labs.fmt(p.results.get(0).value);
    String exp = c[1].isEmpty()? "" : c[1]+"="+Labs.fmt(Double.parseDouble(c[2]));
    boolean pass=got.equals(exp); if(pass) ok++;
    else System.out.println("FAIL: "+c[0]+"  -> "+got+"   expected "+exp);
  }
  System.out.println(ok+"/"+cases.length);
  // percent
  Labs.Result r=Labs.parse("LDL Cholesterol 138 mg/dL < 100").results.get(0);
  System.out.println("LDL pct="+Labs.pctText(r)+" status="+r.status());
  r=Labs.parse("Vitamin D 18 ng/mL 30-100").results.get(0);
  System.out.println("VitD pct="+Labs.pctText(r));
  r=Labs.parse("HDL 70 mg/dL 40 - 60").results.get(0);
  System.out.println("HDL 70 status="+r.status()+" (expect 0)");
  System.out.println("tests="+Labs.TESTS.length);
}}
