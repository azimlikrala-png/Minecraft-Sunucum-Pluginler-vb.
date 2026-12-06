package net.yedili.guard;

import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static net.yedili.guard.Msg.sc;

/** plugins/yediliguard/config.properties */
final class Config {
    String prefix, guardPrefix, guardActor, defaultReason;
    ZoneId zone = ZoneId.of("Europe/Istanbul");
    String siteUrl, siteText, discordUrl, discordText;
    String dcCmdUrl, dcCmdText, dcCmdMessage, dcCmdHover;

    boolean guardEnabled, fAds, fBad, fSrv, pmCheck, notifyStaffGuard, broadcastGuardMute, showMatched;
    int maxWarnings, ipmuteFromLevel, ipwarnFromLevel;
    String[] warnDurs, muteDurs;
    long warnExpire, levelExpire, cooldown;
    List<String> whitelist = new ArrayList<>(), extraBad = new ArrayList<>(), extraHosts = new ArrayList<>();

    boolean punishBroadcast, punishNotifyStaff;
    final Map<String, String> tpl = new HashMap<>();

    boolean dbEnabled;
    String dbHost, dbPort, dbName, dbUser, dbPass;

    String t(String key) {
        String v = tpl.get(key);
        return v == null ? "" : v;
    }

    // =====================================================================
    private static String lab(String label) {
        return sc("&7" + label + ": ");
    }

    private static List<String> defaults() {
        String line = "&8&m                                    ";
        List<String> d = new ArrayList<>();
        d.add("# ===========================================================");
        d.add("#  YediliNETWORK Guard ayarlari");
        d.add("#  Degistirdikten sonra oyunda /yediliguard reload yaz.");
        d.add("#  Renk kodlari: &a &c &e &f ... | Alt satir: \\n");
        d.add("# ===========================================================");
        d.add("");
        d.add("# --- Genel ---");
        d.add("prefix=&8[&dYediliNETWORK&8] &f");
        d.add("guard-prefix=&8[&dʏᴇᴅɪʟɪɢᴜᴀʀᴅ&8] ");
        d.add("# Guard'in otomatik verdigi cezalarda (site ve ekranlarda) gorunen ad");
        d.add("guard-actor=YediliNetworkGuard");
        d.add("# Sebep yazilmazsa kullanilacak sebep");
        d.add("default-reason=Belirtilmedi");
        d.add("# Ban/mute bitis tarihlerinin saat dilimi");
        d.add("timezone=Europe/Istanbul");
        d.add("");
        d.add("# --- Itiraz bilgileri (mute/uyari mesajinda tiklanabilir, ban/kick ekraninda yazi) ---");
        d.add("site.url=https://yedili-network.vercel.app/#/");
        d.add("site.text=yedili-network.vercel.app");
        d.add("discord.url=https://discord.gg/yrwER5uSF");
        d.add("discord.text=discord.gg/yrwER5uSF");
        d.add("");
        d.add("# --- /discord ve /dc komutu (tiklanabilir davet mesaji) ---");
        d.add("discord-command.url=https://discord.gg/62pk8tcHK");
        d.add("discord-command.text=discord.gg/62pk8tcHK");
        d.add("discord-command.message=&7discord sunucumuza katılmak için tıkla: ");
        d.add("discord-command.hover=&aTıkla ve discord'a katıl!");
        d.add("");
        d.add("# --- Guard (otomatik sohbet korumasi) ---");
        d.add("guard.enabled=true");
        d.add("guard.ads=true");
        d.add("guard.profanity=true");
        d.add("guard.server-insult=true");
        d.add("# Ozel mesaj komutlarini (/msg /tell /w /r) da denetle");
        d.add("guard.pm-check=true");
        d.add("# En fazla kac uyari (bu sayiya gelince mute)");
        d.add("max-warnings=3");
        d.add("# Uyari sureleri (1., 2., 3. ... uyari). Sure kisaltmalari: s m h d w mo y");
        d.add("warn-durations=30s,1m,3m30s");
        d.add("# Mute sureleri (1. mute, 2. mute ...). Sonuncusu sonraki mutelerde tekrar kullanilir");
        d.add("mute-durations=15m,30m,1h,4h");
        d.add("# Kacinci mute'tan itibaren ipmute de verilsin (0'dan baslar: 3 = 4. mute)");
        d.add("ipmute-from-level=3");
        d.add("# Kac mute yedikten sonraki uyarilar ipwarn da olsun");
        d.add("ipwarn-from-level=4");
        d.add("# Uyarilar bu kadar sure ceza almazsa sayac sifirlanir");
        d.add("warn-expire=30m");
        d.add("# Mute seviyesi bu kadar sure temiz kalinca sifirlanir");
        d.add("level-expire=7d");
        d.add("# Sohbet bekleme suresi (0s = kapali)");
        d.add("cooldown=3s");
        d.add("guard.notify-staff=true");
        d.add("guard.broadcast-mute=true");
        d.add("# Oyuncuya engellenen kelime/ifade gosterilsin mi");
        d.add("guard.show-matched=true");
        d.add("");
        d.add("# --- Filtre ek listeleri (virgulle ayir) ---");
        d.add("# Engellenmeyecek kelimeler (kendi domainin gibi)");
        d.add("filter.whitelist=yedilinetwork,yedilimasa");
        d.add("# Ek kufur kelimeleri");
        d.add("filter.extra-badwords=");
        d.add("# Ek reklam/host adlari");
        d.add("filter.extra-hosts=");
        d.add("");
        d.add("# --- Yetkili cezalari (/ban /mute /kick ...) ---");
        d.add("punish.broadcast=true");
        d.add("punish.notify-staff=true");
        d.add("");
        d.add("# --- Ekran ve mesaj sablonlari ---");
        d.add("# Yer tutucular: {actor} {reason} {duration} {expires} {remaining} {id} {player} {title} {site} {discord} {appeal} {gp} {prefix}");
        d.add("screen.ban=" + String.join("\\n",
                line, "&d&l" + sc("yedilinetwork"), "&c&l{title}", "",
                lab("banlayan") + "&f{actor}",
                lab("sebep") + "&f{reason}",
                lab("süre") + "&f{duration}",
                lab("bitiş") + "&f{expires}",
                lab("ban id") + "&f#{id}",
                "",
                sc("&7itiraz için:"),
                sc("&bweb: ") + "&f{site}",
                sc("&bdiscord: ") + "&f{discord}",
                line));
        d.add("screen.kick=" + String.join("\\n",
                line, "&d&l" + sc("yedilinetwork"), "&e&l{title}", "",
                lab("atan") + "&f{actor}",
                lab("sebep") + "&f{reason}",
                "",
                sc("&7itiraz için:"),
                sc("&bweb: ") + "&f{site}",
                sc("&bdiscord: ") + "&f{discord}",
                line));
        d.add("chat.mute=" + String.join("\\n",
                line, "&c&l{title}",
                lab("susturan") + "&f{actor}",
                lab("sebep") + "&f{reason}",
                lab("süre") + "&f{duration}",
                lab("kalan süre") + "&f{remaining}",
                lab("bitiş") + "&f{expires}",
                "{appeal}", line));
        d.add("chat.warn=" + String.join("\\n",
                line, "&e&l{title}",
                lab("uyaran") + "&f{actor}",
                lab("sebep") + "&f{reason}",
                lab("süre") + "&f{duration}",
                "{appeal}", line));
        d.add("chat.guard-warn=" + String.join("\\n",
                line, "{prefix}&c" + sc("mesajın engellendi!"),
                lab("sebep") + "&e{category}",
                lab("engellenen ifade") + "&c\"{matched}\"",
                lab("uyarı") + "&e{warn}&7/&e{max} &8| " + lab("kalan hak") + "{leftcolor}{left}",
                lab("ceza") + "&e{punishment}",
                "&6" + sc("bu ifadeyi bir daha yazma!"),
                "{appeal}", line));
        String sep = " &8(" + lab("sebep") + "&e{reason}&8 | " + lab("süre") + "&e{duration}&8)";
        d.add("broadcast.ban={gp}&e{player} " + sc("&7oyuncusu ") + "&c{actor} " + sc("&7tarafından ") + "&cbanlandı&7." + sep);
        d.add("broadcast.ipban={gp}&e{player} " + sc("&7oyuncusu ") + "&c{actor} " + sc("&7tarafından ") + "&cip banlandı&7." + sep);
        d.add("broadcast.mute={gp}&e{player} " + sc("&7oyuncusu ") + "&c{actor} " + sc("&7tarafından ") + "&csusturuldu&7." + sep);
        d.add("broadcast.ipmute={gp}&e{player} " + sc("&7oyuncusu ") + "&c{actor} " + sc("&7tarafından ") + "&cip susturuldu&7." + sep);
        d.add("broadcast.kick={gp}&e{player} " + sc("&7oyuncusu ") + "&c{actor} " + sc("&7tarafından ") + "&csunucudan atıldı&7. &8(" + lab("sebep") + "&e{reason}&8)");
        d.add("# Uyarilar icin duyuru bos birakildi (istersen doldur)");
        d.add("broadcast.warn=");
        d.add("broadcast.ipwarn=");
        d.add("");
        d.add("# --- Neon PostgreSQL (siteye ceza kayitlari) ---");
        d.add("# Neon panelinde Connection Details'ten al. enabled=true yapip /yediliguard reload yaz.");
        d.add("# Tablo ve site icin gorunum (yg_public_records) otomatik olusur.");
        d.add("db.enabled=false");
        d.add("db.host=ep-xxxxxx.eu-central-1.aws.neon.tech");
        d.add("db.port=5432");
        d.add("db.name=neondb");
        d.add("db.user=");
        d.add("db.password=");
        return d;
    }

    private static String keyOf(String line) {
        if (line.isBlank() || line.startsWith("#")) return null;
        int i = line.indexOf('=');
        return i < 0 ? null : line.substring(0, i).trim();
    }

    // =====================================================================
    static Config load(Path dir, Logger log) {
        List<String> defLines = defaults();
        Properties def = new Properties();
        try (Reader r = new StringReader(String.join("\n", defLines))) {
            def.load(r);
        } catch (IOException ignored) {
            // StringReader hata vermez
        }
        Properties user = new Properties();
        try {
            Files.createDirectories(dir);
            Path f = dir.resolve("config.properties");
            if (!Files.exists(f)) {
                Files.writeString(f, String.join("\n", defLines) + "\n", StandardCharsets.UTF_8);
            } else {
                try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                    user.load(r);
                }
                // yeni surumle gelen ayarlari eski config'in sonuna ekle
                StringBuilder add = new StringBuilder();
                for (String l : defLines) {
                    String k = keyOf(l);
                    if (k != null && !user.containsKey(k)) add.append(l).append('\n');
                }
                if (add.length() > 0) {
                    Files.writeString(f, "\n# --- yeni surumle gelen ayarlar ---\n" + add, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
                    log.info("config.properties'e yeni ayarlar eklendi.");
                }
            }
        } catch (IOException ex) {
            log.error("Config okunamadi, varsayilanlar kullaniliyor: {}", ex.getMessage());
        }

        Config c = new Config();
        c.prefix = spaced(get(user, def, "prefix"));
        c.guardPrefix = spaced(get(user, def, "guard-prefix"));
        c.guardActor = get(user, def, "guard-actor");
        c.defaultReason = get(user, def, "default-reason");
        try {
            c.zone = ZoneId.of(get(user, def, "timezone"));
        } catch (Exception ex) {
            log.warn("Gecersiz timezone, Europe/Istanbul kullaniliyor");
        }
        c.siteUrl = get(user, def, "site.url");
        c.siteText = get(user, def, "site.text");
        c.discordUrl = get(user, def, "discord.url");
        c.discordText = get(user, def, "discord.text");
        c.dcCmdUrl = get(user, def, "discord-command.url");
        c.dcCmdText = get(user, def, "discord-command.text");
        c.dcCmdMessage = get(user, def, "discord-command.message");
        c.dcCmdHover = get(user, def, "discord-command.hover");

        c.guardEnabled = bool(user, def, "guard.enabled");
        c.fAds = bool(user, def, "guard.ads");
        c.fBad = bool(user, def, "guard.profanity");
        c.fSrv = bool(user, def, "guard.server-insult");
        c.pmCheck = bool(user, def, "guard.pm-check");
        c.maxWarnings = Math.max(1, num(user, def, "max-warnings"));
        c.warnDurs = list(get(user, def, "warn-durations")).toArray(new String[0]);
        c.muteDurs = list(get(user, def, "mute-durations")).toArray(new String[0]);
        if (c.warnDurs.length == 0) c.warnDurs = new String[]{"30s", "1m", "3m30s"};
        if (c.muteDurs.length == 0) c.muteDurs = new String[]{"15m", "30m", "1h", "4h"};
        c.ipmuteFromLevel = num(user, def, "ipmute-from-level");
        c.ipwarnFromLevel = num(user, def, "ipwarn-from-level");
        c.warnExpire = Msg.parseDur(get(user, def, "warn-expire"));
        c.levelExpire = Msg.parseDur(get(user, def, "level-expire"));
        c.cooldown = Msg.parseDur(get(user, def, "cooldown"));
        c.notifyStaffGuard = bool(user, def, "guard.notify-staff");
        c.broadcastGuardMute = bool(user, def, "guard.broadcast-mute");
        c.showMatched = bool(user, def, "guard.show-matched");

        c.whitelist = list(get(user, def, "filter.whitelist"));
        c.extraBad = list(get(user, def, "filter.extra-badwords"));
        c.extraHosts = list(get(user, def, "filter.extra-hosts"));

        c.punishBroadcast = bool(user, def, "punish.broadcast");
        c.punishNotifyStaff = bool(user, def, "punish.notify-staff");
        for (String k : def.stringPropertyNames()) {
            if (k.startsWith("screen.") || k.startsWith("chat.") || k.startsWith("broadcast.")) {
                c.tpl.put(k, get(user, def, k));
            }
        }

        c.dbEnabled = bool(user, def, "db.enabled");
        c.dbHost = get(user, def, "db.host");
        c.dbPort = get(user, def, "db.port");
        c.dbName = get(user, def, "db.name");
        c.dbUser = get(user, def, "db.user");
        c.dbPass = get(user, def, "db.password");
        return c;
    }

    private static String get(Properties user, Properties def, String key) {
        String v = user.getProperty(key);
        if (v == null) v = def.getProperty(key, "");
        return v;
    }

    private static String spaced(String s) {
        return s.endsWith(" ") ? s : s + " ";
    }

    private static boolean bool(Properties u, Properties d, String k) {
        return Boolean.parseBoolean(get(u, d, k).trim());
    }

    private static int num(Properties u, Properties d, String k) {
        try {
            return Integer.parseInt(get(u, d, k).trim());
        } catch (NumberFormatException ex) {
            return Integer.parseInt(d.getProperty(k, "0").trim());
        }
    }

    private static List<String> list(String s) {
        List<String> out = new ArrayList<>();
        for (String p : s.split(",")) {
            if (!p.isBlank()) out.add(p.trim());
        }
        return out;
    }
}
