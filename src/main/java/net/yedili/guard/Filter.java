package net.yedili.guard;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mesaj filtresi. Velocity'den bağımsızdır.
 * analyze(): temizse null, değilse {kategori, kural, eşleşen ifade}.
 */
public final class Filter {
    private Filter() {}

    private static final String TLD = "com|net|org|xyz|live|me|gg|io|tr|biz|info|host|site|online|club|fun";
    private static final String PRE = "oyna|play|mc|join|craft|oyun|java|bedrock";
    private static final String STOP = "with|me|my|you|us|the|a|an|it|this|that|some|bana|benimle|ben|sen|seninle|bizimle|bir|bu|su|o|ve|ile|de|da|ya|beni|bunu|burada|hemen|gel|ama|cok|çok|artik|sonra|yok|var";
    private static final String LB = "(?<![a-z0-9çöıü])";
    private static final String LA = "(?![a-z0-9çöıü])";

    private static final String[] BASE_WHITELIST = {"yedilinetwork", "yedilimasa", "yedili-network"};

    private static final String BASE_HOSTS = "aternos minehut falix falixnodes exaroton sparkedhost shockbyte bisecthosting scalacube apexhosting pebblehost nodecraft mcprohosting ngrok playit skymc mcsh keyubu rabisu saglamplay batihost";

    private static final String BASE_BAD = "amk aq amq ananı anani piç göt gotunu gotune gotveren gotlek sik sikim sikeyim sikerim siktir sikik siker sikis yarak yarrak yarram kahpe ibne gavat yavsak oç gerizekalı gerizekali salak aptal serefsiz ezik dingil beyinsiz dangalak fuck fucking fucker fck shit bitch bastard asshole dumbass motherfucker nigger nigga faggot amcik amcık surtuk kaltak fahise tasak tassak dalyarak kancik kancık cunt whore slut pussy kys retard";

    // bitişik/ayraçlı yazılsa da yakalanan uzun ve net küfürler
    private static final String[] GUCLU = {"orospu", "siktir", "sikerim", "sikeyim", "siktim", "siktig", "yarrak", "yarrag",
            "pezevenk", "fuck", "motherfuck", "aminakoyim", "aminakoyayim", "aminakoyarim", "aminakoydum", "amınakoy",
            "amcik", "amcık", "dalyarak", "yavsak", "kahpe", "gotveren", "bitch", "asshole", "nigger"};

    // sunucu aşağılama sözlükleri
    private static final String[] TARGETS = {"sunucu", "sunucuyu", "sunucunun", "sunucusu", "sunucum", "sw", "skywars", "server", "serveri", "sv", "network"};
    private static final String[] FILLERS = {"ck", "cok", "çok", "asiri", "asırı", "tam", "tamamen", "resmen", "gercekten", "gerçekten",
            "iyice", "ciddi", "cidden", "artik", "artık", "hep", "sanki", "bence", "valla", "vallahi", "lan", "ya", "yaa", "bi", "bir",
            "bu", "aralar", "suan", "simdi", "şimdi", "de", "da", "yine", "ayni", "is", "so", "very", "the", "a", "really", "total", "just", "too"};
    private static final String[] NEGS = {"bok gibi", "boktan", "bok", "kotu", "kötu", "berbat", "rezil", "rezalet", "cop", "cöp", "çop", "çöp",
            "igrenc", "igrenç", "sacma", "saçma", "fos", "cirkin", "çirkin", "kalitesiz", "mal gibi", "sucks", "suck", "trash", "garbage",
            "awful", "terrible", "horrible", "shit", "worst", "kapatin", "kapatın", "kapansin"};
    private static final String[] STAFF = {"adminler", "adminlar", "yetkililer", "moderatorler", "sahipler", "owner", "adminleri", "yetkilileri"};
    private static final String[] STAFF_NEG = {"mal", "aptal", "salak", "gerizekalı", "gerizekali", "beyinsiz", "cahil", "haysiyetsiz",
            "rezil", "çöp", "cop", "kotu", "kötu", "berbat", "sacma", "saçma", "ezik", "bok"};

    private static final Pattern SRV_GUARD = Pattern.compile("[?]|(?<![a-z0-9])(degil|degildi|mi|mu|mı|not|isnt|never|dont|olmasin|olmaz)(?![a-z0-9])");

    private static final String SUP = "ᵃᵇᶜᵈᵉᶠᵍʰⁱʲᵏˡᵐⁿᵒᵖʳˢᵗᵘᵛʷˣʸᶻ";
    private static final String SC = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final String LAT = "abcdefghijklmnopqrstuvwxyz";
    private static final String CYR = "аеорсхуіѕјкмт";
    private static final String CYR_TO = "aeopcxyisjkmt";

    private record Rule(String name, Pattern p) {}

    private static final class Compiled {
        final List<Rule> ads = new ArrayList<>();
        final List<Pattern> hosts = new ArrayList<>();
        final List<Pattern> kp = new ArrayList<>();
        final List<String> kw = new ArrayList<>();
        final List<Pattern> srv = new ArrayList<>();
        final List<String> guclu = new ArrayList<>();
        final List<String> whitelist = new ArrayList<>();
        boolean adsOn = true, badOn = true, srvOn = true;
    }

    private static volatile Compiled C = build(List.of(), List.of(), List.of(), true, true, true);

    /** Config'ten gelen ayarlarla filtreyi yeniden kurar (reload). */
    public static void configure(Collection<String> whitelist, Collection<String> extraBad, Collection<String> extraHosts,
                                 boolean ads, boolean bad, boolean srv) {
        C = build(whitelist, extraBad, extraHosts, ads, bad, srv);
    }

    private static Compiled build(Collection<String> whitelist, Collection<String> extraBad, Collection<String> extraHosts,
                                  boolean ads, boolean bad, boolean srv) {
        Compiled c = new Compiled();
        c.adsOn = ads;
        c.badOn = bad;
        c.srvOn = srv;
        for (String w : BASE_WHITELIST) c.whitelist.add(w);
        for (String w : whitelist) if (!w.isBlank()) c.whitelist.add(norm(w.trim()));

        rule(c, "ip", "(?<![0-9])[0-9]{1,3}( ?[.] ?[0-9]{1,3}){3}(?![0-9])");
        rule(c, "port", "[:](25[0-9]{3}|19132)(?![0-9])");
        rule(c, "domain", "(?<![a-z0-9])([a-z0-9][a-z0-9-]*[.])+(" + TLD + ")(?![a-z0-9])");
        rule(c, "domain (başlıklı)", "(?<![a-z0-9])(" + PRE + ")[.][a-z0-9-]{2,}[.][a-z]{2,6}(?![a-z0-9])");
        rule(c, "domain (noktasız)", "(?<![a-z0-9])(" + PRE + ")[ ,._*-]+(?!(" + STOP + ")([ ,._*-]|$))[a-z0-9-]{2,}[ ,._*-]+(com|net|org|xyz|tr|biz|info)(?![a-z0-9])");
        rule(c, "domain (noktasız)", "(?<![a-z0-9])(" + PRE + ")[ ,._*-]+(?!(" + STOP + ")([ ,._*-]|$))[a-z0-9-]{4,}[ ,._*-]+(me|gg|io|live)(?![a-z0-9])");
        rule(c, "com tr", "(?<![a-z0-9])[a-z0-9-]{3,}[ ._-]+(com|net|org|gen|web|biz)[ ._-]+tr(?![a-z0-9])");
        rule(c, "link", "(https?:|www[.])");
        rule(c, "davet", "(discord[ ._*-]{0,2}gg|discord[.]com/invite|dsc[ .]?gg|invite[ .]gg|t[.]me/|wa[.]me/|chat[.]whatsapp|whatsapp[.]com)");

        for (String h : BASE_HOSTS.split(" ")) c.hosts.add(Pattern.compile(desen(h, 2)));
        for (String h : extraHosts) if (!h.isBlank()) c.hosts.add(Pattern.compile(desen(norm(h.trim()), 2)));

        List<String> bads = new ArrayList<>(List.of(BASE_BAD.split(" ")));
        for (String w : extraBad) if (!w.isBlank()) bads.add(norm(w.trim()));
        for (String w : bads) {
            c.kw.add(w);
            c.kp.add(Pattern.compile(desen(w, w.length() < 3 ? 2 : 1)));
        }
        for (String g : GUCLU) c.guclu.add(g);

        String b = "(?<![a-z0-9çöı])";
        String e = "(?![a-z0-9çöı])";
        String hedef = alt(TARGETS) + "|yedili[a-z]*";
        String dolgu = alt(FILLERS);
        String neg = alt(NEGS);
        c.srv.add(Pattern.compile(b + "(" + hedef + ")[ ]+((" + dolgu + ")[ ]+){0,3}(" + neg + ")" + e));
        c.srv.add(Pattern.compile(b + "(" + neg + ")[ ]+((" + dolgu + ")[ ]+){0,2}(" + hedef + ")" + e));
        c.srv.add(Pattern.compile(b + "(" + alt(STAFF) + ")[ ]+((" + dolgu + ")[ ]+){0,3}(" + alt(STAFF_NEG) + ")" + e));
        return c;
    }

    private static void rule(Compiled c, String name, String regex) {
        c.ads.add(new Rule(name, Pattern.compile(regex)));
    }

    /** kelime listesini regex alternatifine çevirir (harf tekrarı serbest) */
    private static String alt(String[] words) {
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (sb.length() > 0) sb.append('|');
            sb.append(rep(w));
        }
        return sb.toString();
    }

    private static String rep(String w) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < w.length(); i++) {
            char ch = w.charAt(i);
            if (ch == ' ') sb.append("[ ]+");
            else sb.append(ch).append('+');
        }
        return sb.toString();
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
        t = Normalizer.normalize(t, Normalizer.Form.NFKC);
        t = t.replaceAll("[\\u200b-\\u200f\\u2060\\ufeff\\u00ad]", "");
        t = t.replace("İ", "i").toLowerCase(Locale.ROOT);
        t = t.replace("ş", "s").replace("ğ", "g").replace("ü", "u");
        StringBuilder sb = new StringBuilder(t.length());
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            int x = SUP.indexOf(ch);
            if (x < 0) x = SC.indexOf(ch);
            if (x >= 0) {
                sb.append(LAT.charAt(x));
                continue;
            }
            int y = CYR.indexOf(ch);
            sb.append(y >= 0 ? CYR_TO.charAt(y) : ch);
        }
        return sb.toString();
    }

    private static String leet(String a) {
        return a.replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('@', 'a').replace('$', 's');
    }

    private static String[] hit(String kat, String kural, Matcher m) {
        String g = m.group().trim();
        if (g.length() > 40) g = g.substring(0, 40);
        return new String[]{kat, kural, g};
    }

    /** Temizse null; değilse {kategori, kural, eşleşen ifade}. */
    public static String[] analyze(String m) {
        Compiled c = C;
        String s = norm(m);
        String a = s;
        for (String b : c.whitelist) a = a.replace(b, "");

        // 1) REKLAM
        if (c.adsOn) {
            String d = a.replace("(.)", ".").replace("[.]", ".").replace("(dot)", ".").replace(" nokta ", ".").replace(" dot ", ".");
            for (Rule r : c.ads) {
                Matcher x = r.p().matcher(d);
                if (x.find()) return hit("Reklam", r.name(), x);
            }
            for (Pattern h : c.hosts) {
                Matcher x = h.matcher(a);
                if (x.find()) return hit("Reklam", "host", x);
            }
        }

        // 2) KÜFÜR
        if (c.badOn) {
            String k = leet(a);
            for (int i = 0; i < c.kp.size(); i++) {
                Matcher x = c.kp.get(i).matcher(k);
                if (x.find()) return hit("Küfür", c.kw.get(i), x);
            }
            String j = k.replaceAll("[ ._*,-]", "");
            for (String g : c.guclu) {
                if (j.contains(g)) return new String[]{"Küfür", g, g};
            }
        }

        // 3) SUNUCU / YETKİLİ AŞAĞILAMA
        if (c.srvOn && !SRV_GUARD.matcher(s).find()) {
            String s2 = s.replaceAll("[^a-z0-9çöı ]+", " ").replaceAll(" +", " ").trim();
            for (int i = 0; i < c.srv.size(); i++) {
                Matcher x = c.srv.get(i).matcher(s2);
                if (x.find()) return hit("Sunucu Aşağılama", "kalıp " + (i + 1), x);
            }
        }
        return null;
    }
}
