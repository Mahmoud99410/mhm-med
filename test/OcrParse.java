import com.mahmoud.mhm.*;
import java.nio.file.*; import java.util.*; import java.text.*;
public class OcrParse { public static void main(String[] a) throws Exception {
  TimeZone.setDefault(TimeZone.getTimeZone("Asia/Amman"));
  String[] exp={"hb=11.4","wbc=6.8","plt=231","creatinine=1.38","urea=41","fbs=104","hba1c=6.1","chol=188","ldl=119","hdl=47","tg=140","vitd=21.3","b12=412","tsh=1.9"};
  for (String f : a) {
    Labs.Parsed p = Labs.parse(new String(Files.readAllBytes(Paths.get(f)), "UTF-8"));
    Map<String,String> got=new HashMap<>(); for (Labs.Result r:p.results) got.put(r.key, Labs.fmt(r.value));
    int ok=0; StringBuilder miss=new StringBuilder();
    for (String e:exp){ String[] kv=e.split("="); if (kv[1].equals(got.get(kv[0]))) ok++; else miss.append(" ").append(kv[0]).append("=").append(got.get(kv[0])); }
    System.out.println(Paths.get(f).getFileName()+": "+ok+"/"+exp.length+" correct, date="+new SimpleDateFormat("yyyy-MM-dd").format(new Date(p.date))+", blood="+p.bloodGroup+(miss.length()>0?"  wrong/missing:"+miss:""));
  }
}}
