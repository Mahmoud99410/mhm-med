import com.mahmoud.mhm.*;
public class ProfileTest { public static void main(String[] a){
  String[] rx = {
    "EYE PRESCRIPTION\nDate: 12/10/2026\n      SPH     CYL    AXIS\nOD   -1.25   -0.50   180\nOS   -1.00   -0.75   175\nADD +2.00   PD 63",
    "R: -2.00 / -0.25 x 90   L: -1.75 / -0.50 x 85",
    "Right eye  +1.50  sph\nLeft eye +1.25 -0.25 x 10\nPD: 61.5",
    "RE  PL  -0.50  x 90\nLE  -0.25 DS",
    "العين اليمنى -3.25 -1.00 170\nالعين اليسرى -3.00 -0.75 15",
  };
  for (String t: rx){ Profile.Rx r=Profile.parseRx(t);
    if(r==null){System.out.println("NULL");continue;}
    System.out.println("OD "+Profile.diopter(r.odSph)+" "+Profile.diopter(r.odCyl)+" "+Profile.axis(r.odAxis)+" | OS "+Profile.diopter(r.osSph)+" "+Profile.diopter(r.osCyl)+" "+Profile.axis(r.osAxis)+" | ADD "+Profile.diopter(r.add)+" PD "+r.pd);
  }
  Profile.Found f=Profile.scan("Medical report\nKnown case of Type 2 Diabetes Mellitus and Hypertension.\nNo history of asthma.\nAllergies: Penicillin, peanuts\nCurrent medications: Metformin 500mg BID, Amlodipine 5mg, Atorvastatin 20 mg\nDiet: milk allowed");
  System.out.println("chronic="+f.chronic.size()+" allergy="+f.allergy.size()+" meds="+f.meds);
  L.setEnglish(true); f=Profile.scan("Known case of Type 2 Diabetes Mellitus and Hypertension.\nNo history of asthma.\nAllergies: Penicillin, peanuts\nDiet: milk allowed");
  System.out.println(f.chronic+" "+f.allergy);
  f=Profile.scan("التشخيص: ارتفاع ضغط الدم، الربو\nحساسية من البنسلين"); System.out.println(f.chronic+" "+f.allergy);
}}
