import com.mahmoud.mhm.*;
public class HealthTest { public static void main(String[] a){
  L.setEnglish(true);
  Health.Assess[] t = { Health.pulse(78,34), Health.pulse(110,34), Health.pulse(52,30), Health.pulse(120,8), Health.pulse(40,50),
    Health.spo2(98), Health.spo2(93), Health.spo2(86), Health.bp(118,76,40), Health.bp(135,85,40), Health.bp(150,95,70), Health.bp(85,55,30),
    Health.hb(11.2,"g/dL",Health.FEMALE,30), Health.hb(13.0,"g/dL",Health.MALE,30), Health.hb(130,"g/L",Health.MALE,30), Health.temp(36.8), Health.temp(38.6), Health.bmiAssess(27.3)};
  for (Health.Assess x: t) System.out.println(x.level+" "+x.label+" | "+x.detail);
  System.out.println("score="+Health.score(Health.pulse(78,34),Health.spo2(98),Health.bp(135,85,40),null,null,Health.bmiAssess(27.3))+" "+Health.scoreLabel(80));
  System.out.println("maxHr(34)="+Health.maxHr(34));
}}
