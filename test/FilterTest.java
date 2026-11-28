import net.yedili.guard.Filter;
public class FilterTest {
  public static void main(String[] x){
    String[] bad={"oyna.xyz.com","oyna.sunucum.net","OYNA.SUNUCUM.GG","oyna sunucum com tr","oyna sunucum com","play sunucum xyz","oyna nokta sunucum nokta com","mc.hypixel.net","aternos.me","minehut","192.168.1.1","1.2.3.4:25565","discord.gg/abc","discord gg abc","mc.sunucum.tc","orospu çocuğu","s.i.k.t.i.r","sikerim","sik","amk","a.q","aqqq","SİK","s1ktir","fuuuck","sunucu bok gibi","SW kötü","SW aşırı berbat","sunucu aşırı berbat","server is trash","berbat sunucu","yedilinetwork çöp","sunucu çok kötü","https://x","www.x","sunucuyu kapatın","ᴏʏɴᴀ.ᴍᴄ.ɴᴇᴛ","ｏｙｎａ．ｘｙｚ．ｃｏｍ","s​ik","sіk","аmk","adminler mal","yetkililer aptal","sunucu kalitesiz","amcık","kys","ｓｉｋｔｉｒ"};
    String[] ok={"sık sık geliyorum","sıkıntı yok","play with me","play it","I got it","send pic","got it","hadi oynayalım","oyna beni","oyna bana gel","sunucu çok güzel","sunucu kötü değil","sunucu kötü mü?","sw çok iyi","mesaj yazıyorum","bu oyun çok eğlenceli","yedilinetwork.com","oyna.yedilinetwork.com","salı günü gelirim","ben 10 20 30 40 verdim","1.5 saat","a q","bu sikke altın","aksiyon","sunucu bakımda","selam nasılsınız","kazandım gg","wp gg","tamam","play minecraft with me","mc oynuyorum","server restart","şimdi geliyorum","asd","passion","class","assassin","analiz","shiitake","skor 1000","ana sayfa","anan nerede","yarın gel","dumb","pick axe","pic","adminler çok iyi","yetkililer ilgili","sunucu boş","kysmet","slutty".replace("slutty","slot"),"pussycat".replace("pussycat","pus"),"cunt".replace("cunt","count"),"retarded".replace("retarded","retarget"),"tasak".replace("tasak","tasarim"),"kaltak".replace("kaltak","kalem"),"ben adminim","amcam geldi","naber","oyun güzel","selam gg"};
    int miss=0, fp=0;
    for(String m:bad){ String[] r=Filter.analyze(m); if(r==null){System.out.println("MISS "+m);miss++;} else System.out.println("ok   "+m+" -> "+r[0]+" | "+r[2]); }
    for(String m:ok){ String[] r=Filter.analyze(m); if(r!=null){System.out.println("FP   "+m+" -> "+r[0]+";"+r[1]+";"+r[2]);fp++;} }
    System.out.println("bad_miss="+miss+" false_positive="+fp);
  }
}
