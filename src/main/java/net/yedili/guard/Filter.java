package net.yedili.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Mesaj filtresi. Velocity'den bağımsızdır. Temizse null, değilse {kategori, detay} döner. */
public final class Filter {
    private Filter() {}

    // Bu kelimeler mesajdan silinir (kendi domainini buraya ekle)
    private static final String[] BEYAZ = {"yedilinetwork", "yedilimasa"};

    private static final String TLD = "com|net|org|xyz|live|me|gg|io|tr|biz|info|host|site|online|club|fun";
    private static final String PRE = "oyna|play|mc|join|craft|oyun|java|bedrock";
    private static final String STOP = "with|me|my|you|us|the|a|an|it|this|that|some|bana|benimle|ben|sen|seninle|bizimle|bir|bu|su|o|ve|ile|de|da|ya|beni|bunu|burada|hemen|gel|ama|cok|çok|artik|sonra|yok|var";
    private static final String LB = "(?<![a-z0-9çöıü])";
    private static final String LA = "(?![a-z0-9çöıü])";

    private record Rule(String name, Pattern p) {}

    private static final List<Rule> ADS = new ArrayList<>();
    private static final List<Pattern> HOSTS = new ArrayList<>();
    private static final List<Pattern> KP = new ArrayList<>();
    private static final List<String> KW = new ArrayList<>();
    private static final List<Pattern> SRV = new ArrayList<>();
    private static final Pattern SRV_GUARD = Pattern.compile("[?]|(?<![a-z0-9])(degil|degildi|mi|mu|mı|not|isnt|never|dont|olmasin)(?![a-z0-9])");
    private static final String[] GUCLU = {"orospu", "siktir", "sikerim", "sikeyim", "yarrak", "pezevenk", "fuck", "aminakoyim", "aminakoyayim", "amınakoy", "motherfuck"};

    private static final String SUP = "ᵃᵇᶜᵈᵉᶠᵍʰⁱʲᵏˡᵐⁿᵒᵖʳˢᵗᵘᵛʷˣʸᶻ";
    private static final String SC = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final String LAT = "abcdefghijklmnopqrstuvwxyz";

    static {
        rule("ip", "(?<![0-9])[0-9]{1,3}( ?[.] ?[0-9]{1,3}){3}(?![0-9])");
        rule("port", "[:](25[0-9]{3}|19132)(?![0-9])");
        rule("domain", "(?<![a-z0-9])[a-z0-9][a-z0-9-]*[.](" + TLD + ")(?![a-z0-9])");
        rule("domain (başlıklı)", "(?<![a-z0-9])(" + PRE + ")[.][a-z0-9-]{2,}[.][a-z]{2,6}(?![a-z0-9])");
        rule("domain (noktasız)", "(?<![a-z0-9])(" + PRE + ")[ ,._*-]+(?!(" + STOP + ")([ ,._*-]|$))[a-z0-9-]{2,}[ ,._*-]+(com|net|org|xyz|tr|biz|info)(?![a-z0-9])");
        rule("domain (noktasız)", "(?<![a-z0-9])(" + PRE + ")[ ,._*-]+(?!(" + STOP + ")([ ,._*-]|$))[a-z0-9-]{4,}[ ,._*-]+(me|gg|io|live)(?![a-z0-9])");
        rule("com tr", "(?<![a-z0-9])[a-z0-9-]{3,}[ ._-]+(com|net|org|gen|web|biz)[ ._-]+tr(?![a-z0-9])");
        rule("link", "(https?:|www[.])");
        rule("davet", "(discord[ ._*-]{0,2}gg|discord[.]com/invite|dsc[ .]?gg|invite[ .]gg|t[.]me/|wa[.]me/|chat[.]whatsapp|whatsapp[.]com)");

        for (String h : "aternos minehut falix falixnodes exaroton sparkedhost shockbyte bisecthosting scalacube apexhosting pebblehost nodecraft mcprohosting ngrok playit skymc mcsh keyubu rabisu saglamplay batihost".split(" ")) {
            HOSTS.add(Pattern.compile(desen(h, 2)));
        }

        String kufur = "amk aq amq ananı anani piç göt gotunu gotune gotveren gotlek sik sikim sikeyim sikerim siktir sikik siker sikis yarak yarrak yarram kahpe ibne gavat yavsak oç gerizekalı gerizekali salak aptal serefsiz ezik dingil beyinsiz dangalak fuck fucking fucker fck shit bitch bastard asshole dumbass motherfucker nigger nigga faggot";
        for (String w : kufur.split(" ")) {
            KW.add(w);
            KP.add(Pattern.compile(desen(w, w.length() < 3 ? 2 : 1)));
        }

        String hedef = "sunucu|sunucuyu|sunucunun|sunucusu|sw|skywars|server|sv|network|yedili[a-z]*";
        String dolgu = "cok|çok|asiri|asırı|tam|bir|resmen|gercekten|gerçekten|iyice|ciddi|artik|artık|hep|is|so|very|the|a|really|total";
        String neg = "bok gibi|boktan|bok|kotu|kötu|berbat|rezil|rezalet|cop|cöp|çop|çöp|igrenc|igrenç|sacma|saçma|sucks|suck|trash|garbage|awful|terrible|horrible|shit|worst|kapatin|kapatın|kapansin";
        String b = "(?<![a-z0-9çöı])";
        String e = "(?![a-z0-9çöı])";
        SRV.add(Pattern.compile(b + "(" + hedef + ")[ ]+((" + dolgu + ")[ ]+){0,2}(" + neg + ")" + e));
        SRV.add(Pattern.compile(b + "(" + neg + ")[ ]+((" + dolgu + ")[ ]+)?(" + hedef + ")" + e));
    }

    private static void rule(String name, String regex) {
        ADS.add(new Rule(name, Pattern.compile(regex)));
    }

    /** Kelimeden regex üretir (harf tekrarı + ayraç). mod 0: ayraç yok, 1: boşluk . _ * , -, 2: . _ * - */
    static String desen(String w, int mod) {
        String sep = mod == 1 ? "[ ._*,-]?" : mod == 2 ? "[._*-]?" : "";
        StringBuilder sb = new StringBuilder(LB);
        for (int i = 0; i < w.length(); i++) {
            sb.append(w.charAt(i)).append('+');
            if (i < w.length() - 1) sb.append(sep);
        }
        return sb.append(LA).toString();
    }

    static String norm(String t) {
        t = t.replace("İ", "i").toLowerCase(java.util.Locale.ROOT);
        t = t.replace("ş", "s").replace("ğ", "g").replace("ü", "u");
        StringBuilder sb = new StringBuilder(t.length());
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            int x = SUP.indexOf(c);
            if (x < 0) x = SC.indexOf(c);
            sb.append(x >= 0 ? LAT.charAt(x) : c);
        }
        return sb.toString();
    }

    private static String leet(String a) {
        return a.replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('@', 'a').replace('$', 's');
    }

    public static String[] analyze(String m) {
        String s = norm(m);
        String a = s;
        for (String b : BEYAZ) a = a.replace(b, "");

        // 1) REKLAM
        String d = a.replace("(.)", ".").replace("[.]", ".").replace("(dot)", ".").replace(" nokta ", ".").replace(" dot ", ".");
        for (Rule r : ADS) {
            if (r.p().matcher(d).find()) return new String[]{"Reklam", r.name()};
        }
        for (Pattern h : HOSTS) {
            if (h.matcher(a).find()) return new String[]{"Reklam", "host"};
        }

        // 2) KÜFÜR
        String k = leet(a);
        for (int i = 0; i < KP.size(); i++) {
            if (KP.get(i).matcher(k).find()) return new String[]{"Küfür", KW.get(i)};
        }
        String j = k.replaceAll("[ ._*,-]", "");
        for (String g : GUCLU) {
            if (j.contains(g)) return new String[]{"Küfür", g};
        }

        // 3) SUNUCU AŞAĞILAMA
        if (!SRV_GUARD.matcher(s).find()) {
            for (int i = 0; i < SRV.size(); i++) {
                if (SRV.get(i).matcher(s).find()) return new String[]{"Sunucu Aşağılama", "kalıp " + (i + 1)};
            }
        }
        return null;
    }
}
