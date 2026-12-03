import com.mahmoud.mhm.*;
public class ApptTest { public static void main(String[] a){
  String[] t = {
   "Jordan University Hospital\nOutpatient Clinics\nPatient Name: Mahmoud Ahmad Ali   MRN: 1234567\nClinic: Cardiology Clinic\nDoctor: Dr. Khaled Hassan\nVisit Date: 10/11/2026\nNext Appointment: 15/12/2026  10:30 AM\n",
   "وزارة الصحة\nمستشفى الأمير حمزة\nاسم المريض : محمود أحمد علي\nالعيادة : عيادة الغدد الصماء\nالطبيب : د. سامي يوسف\nتاريخ الزيارة : 2026/11/02\nموعد المراجعة القادمة : 2026/12/20 الساعة 9:15 صباحا\n",
   "Follow up on 5 Jan 2027 at 2:00 pm\nDept: Dermatology   Physician: Dr Lina Saleh\nseen on 17 Nov 2026\nDOB: 03/04/1985",
   "مدينة الحسين الطبية\nالمراجع: محمود علي\nعيادة الجلدية\nموعدك يوم الأحد 7 كانون الثاني 2027 الساعة 11:00\n",
  };
  for (String s: t){ ApptScan.Result r=ApptScan.parse(s);
    System.out.println("next="+r.d+"/"+(r.mo+1)+"/"+r.y+" "+r.h+":"+r.mi+" prev="+r.pd+"/"+(r.pmo+1)+"/"+r.py+" clinic=["+r.clinic+"] dr=["+r.doctor+"] place=["+r.place+"] patient=["+r.patient+"]");
  }
}}
