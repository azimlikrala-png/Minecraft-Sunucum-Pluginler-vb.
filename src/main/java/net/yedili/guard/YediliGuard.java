package net.yedili.guard;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.player.PlayerChatEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Plugin(id = "yediliguard", name = "YediliNETWORK Guard", version = "2.0.0", authors = {"YediliNETWORK"})
public final class YediliGuard {

    private static final int MAX_WARNINGS = 3;
    private static final String PREFIX = "&8[&dYediliNETWORK&8] &f";
    private static final String GUARD = "&8[&dʏᴇᴅɪʟɪɢᴜᴀʀᴅ&8] ";
    private static final String LINE = "&8&m                                      ";

    private static final Set<String> TARGETED = Set.of("msg", "tell", "w", "whisper", "m", "t", "pm", "dm",
            "emsg", "etell", "ew", "ewhisper", "epm", "mesaj", "fisilda");
    private static final Set<String> REPLY = Set.of("r", "reply", "er", "ereply");

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final String SC_MAP = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private static final String DEFAULT_CONFIG = String.join("\n",
            "# YediliNETWORK Guard ayarlari",
            "",
            "# --- Itiraz bilgileri (cezali oyuncuya tiklanabilir gosterilir) ---",
            "site.url=https://yedili-network.vercel.app/#/",
            "site.text=yedili-network.vercel.app",
            "discord.url=https://discord.gg/yrwER5uSF",
            "discord.text=discord.gg/yrwER5uSF",
            "",
            "# --- Ceza sureleri (d=gun h=saat m=dakika s=saniye) ---",
            "warn.1=30s",
            "warn.2=1m",
            "warn.3=3m30s",
            "mute.1=15m",
            "mute.2=30m",
            "mute.3=1h",
            "mute.4=4h",
            "# uyarilar bu kadar sure ceza almazsa sifirlanir",
            "warn-expire=30m",
            "# mute seviyesi (15dk>30dk>1sa>ipmute) bu kadar sure temiz kalinca sifirlanir",
            "level-expire=7d",
            "# sohbet bekleme suresi",
            "cooldown=3s",
            "",
            "# --- Neon PostgreSQL (site icin punishment kayitlari) ---",
            "# Neon panelinde Connection Details bolumunden al. enabled=true yapinca tablo otomatik olusur.",
            "db.enabled=false",
            "db.host=ep-xxxxxx.eu-central-1.aws.neon.tech",
            "db.port=5432",
            "db.name=neondb",
            "db.user=",
            "db.password=",
            "");

    private static final class State {
        int warn;
        long warnTime;
        int level;
        long muteUntil;
        String muteReason = "";
        long lastChat;
        long lastMuteMsg;
    }

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDir;
    private final Map<String, State> states = new ConcurrentHashMap<>();
    private volatile boolean locked = false;

    // config
    private String siteUrl, siteText, discordUrl, discordText;
    private final String[] warnDur = new String[3];
    private final String[] muteDur = new String[4];
    private long warnExpire, levelExpire, cooldown;
    private boolean dbEnabled;
    private String dbUrl, dbUser, dbPass;
    private ExecutorService dbExec;

    @Inject
    public YediliGuard(ProxyServer server, Logger logger, @DataDirectory Path dataDir) {
        this.server = server;
        this.logger = logger;
        this.dataDir = dataDir;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent e) {
        loadConfig();
        CommandManager cm = server.getCommandManager();
        cm.register(cm.metaBuilder("ymg").aliases("yedilimasaguard", "sohbet").plugin(this).build(), new AdminCommand());
        cm.register(cm.metaBuilder("ymgtest").plugin(this).build(), new TestCommand());
        logger.info("YediliNETWORK Guard v2 yuklendi.");
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent e) {
        if (dbExec != null) dbExec.shutdown();
    }

    // =====================================================================
    //  CONFIG
    // =====================================================================
    private void loadConfig() {
        Properties p = new Properties();
        try {
            Files.createDirectories(dataDir);
            Path f = dataDir.resolve("config.properties");
            if (!Files.exists(f)) Files.writeString(f, DEFAULT_CONFIG, StandardCharsets.UTF_8);
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                p.load(r);
            }
        } catch (IOException ex) {
            logger.error("Config okunamadi, varsayilanlar kullaniliyor", ex);
        }
        siteUrl = p.getProperty("site.url", "https://yedili-network.vercel.app/#/").trim();
        siteText = p.getProperty("site.text", "yedili-network.vercel.app").trim();
        discordUrl = p.getProperty("discord.url", "https://discord.gg/yrwER5uSF").trim();
        discordText = p.getProperty("discord.text", "discord.gg/yrwER5uSF").trim();
        String[] wd = {"30s", "1m", "3m30s"};
        String[] md = {"15m", "30m", "1h", "4h"};
        for (int i = 0; i < 3; i++) warnDur[i] = p.getProperty("warn." + (i + 1), wd[i]).trim();
        for (int i = 0; i < 4; i++) muteDur[i] = p.getProperty("mute." + (i + 1), md[i]).trim();
        warnExpire = parseDur(p.getProperty("warn-expire", "30m"));
        levelExpire = parseDur(p.getProperty("level-expire", "7d"));
        cooldown = parseDur(p.getProperty("cooldown", "3s"));

        if (dbExec != null) dbExec.shutdown();
        dbEnabled = Boolean.parseBoolean(p.getProperty("db.enabled", "false").trim());
        if (dbEnabled) {
            String host = p.getProperty("db.host", "").trim();
            String port = p.getProperty("db.port", "5432").trim();
            String name = p.getProperty("db.name", "neondb").trim();
            dbUser = p.getProperty("db.user", "").trim();
            dbPass = p.getProperty("db.password", "").trim();
            dbUrl = "jdbc:postgresql://" + host + ":" + port + "/" + name + "?sslmode=require";
            dbExec = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "YediliGuard-DB");
                t.setDaemon(true);
                return t;
            });
            dbInit();
        }
    }

    /** "3m30s" / "1d" / "15m" -> milisaniye */
    private static long parseDur(String s) {
        long ms = 0;
        Matcher m = Pattern.compile("(\\d+)\\s*([dhms])").matcher(s.toLowerCase(Locale.ROOT));
        while (m.find()) {
            long n = Long.parseLong(m.group(1));
            switch (m.group(2)) {
                case "d" -> ms += n * 86_400_000L;
                case "h" -> ms += n * 3_600_000L;
                case "m" -> ms += n * 60_000L;
                default -> ms += n * 1_000L;
            }
        }
        return ms;
    }

    /** 14dk 30sn gibi okunabilir sure */
    private static String fmt(long ms) {
        long sec = Math.max(1, (ms + 999) / 1000);
        long d = sec / 86400, h = (sec % 86400) / 3600, m = (sec % 3600) / 60, s = sec % 60;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append("g ");
        if (h > 0) sb.append(h).append("sa ");
        if (m > 0) sb.append(m).append("dk ");
        if (s > 0 && d == 0) sb.append(s).append("sn");
        return sb.toString().trim();
    }

    // =====================================================================
    //  YAZI TIPI (small caps) ve MESAJ YARDIMCILARI
    // =====================================================================
    /** Statik yazilari small caps yapar. &x renk kodlarina dokunmaz. */
    static String sc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length()) {
                b.append(c).append(s.charAt(++i));
                continue;
            }
            char l = Character.toLowerCase(c);
            switch (l) {
                case 'ç' -> l = 'c';
                case 'ğ' -> l = 'g';
                case 'ı' -> l = 'i';
                case 'ö' -> l = 'o';
                case 'ş' -> l = 's';
                case 'ü' -> l = 'u';
                default -> { }
            }
            if (l >= 'a' && l <= 'z') b.append(SC_MAP.charAt(l - 'a'));
            else b.append(c);
        }
        return b.toString();
    }

    private static void msg(CommandSource to, String legacy) {
        to.sendMessage(LEGACY.deserialize(legacy));
    }

    private Component link(String text, String url) {
        return Component.text(text, NamedTextColor.AQUA, TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(url))
                .hoverEvent(HoverEvent.showText(LEGACY.deserialize(sc("&7tikla ve ac"))));
    }

    /** "Itiraz icin: web | discord" (tiklanabilir) */
    private void sendAppeal(Player p) {
        Component line = LEGACY.deserialize(sc("&7itiraz icin: &fweb ") + "&8» ")
                .append(link(siteText, siteUrl))
                .append(LEGACY.deserialize(" &8| " + sc("&fdiscord ") + "&8» "))
                .append(link(discordText, discordUrl));
        p.sendMessage(line);
    }

    private State state(String name) {
        return states.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> new State());
    }

    private void console(String cmd) {
        server.getCommandManager().executeAsync(server.getConsoleCommandSource(), cmd);
    }

    // =====================================================================
    //  SOHBET
    // =====================================================================
    @Subscribe(order = PostOrder.EARLY)
    public void onChat(PlayerChatEvent e) {
        if (!e.getResult().isAllowed()) return;
        Player p = e.getPlayer();
        if (p.hasPermission("yedilimasaguard.bypass")) return;
        State s = state(p.getUsername());
        long now = System.currentTimeMillis();

        // susturulmus oyuncu yazmaya calisirsa: sebep + kalan sure + itiraz linkleri
        if (now < s.muteUntil) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            sendMuted(p, s, now);
            return;
        }
        if (locked) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            msg(p, PREFIX + sc("&csohbet su an yetkililer tarafindan kilitlenmistir!"));
            return;
        }
        if (!p.hasPermission("yedilimasaguard.cooldown.bypass") && now - s.lastChat < cooldown) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            msg(p, PREFIX + sc("&ccok hizli konusuyorsun! biraz bekle."));
            return;
        }
        String[] r = Filter.analyze(e.getMessage());
        if (r != null) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            punish(p, r, e.getMessage(), "chat");
            return;
        }
        s.lastChat = now;
    }

    private void sendMuted(Player p, State s, long now) {
        if (now - s.lastMuteMsg < 1500) return; // spam olmasin
        s.lastMuteMsg = now;
        msg(p, LINE);
        msg(p, PREFIX + sc("&csusturuldun!"));
        msg(p, sc("&7sebep: ") + "&e" + s.muteReason);
        msg(p, sc("&7kalan sure: ") + "&e" + fmt(s.muteUntil - now));
        sendAppeal(p);
        msg(p, LINE);
    }

    // =====================================================================
    //  OZEL MESAJ (/msg /tell /w /r /mail send) + /unmute takibi
    // =====================================================================
    @Subscribe(order = PostOrder.EARLY)
    public void onCommand(CommandExecuteEvent e) {
        String[] parts = e.getCommand().trim().split("\\s+");
        String label = parts[0].toLowerCase(Locale.ROOT);
        int c = label.indexOf(':');
        if (c >= 0) label = label.substring(c + 1);

        // biri /unmute yaptiysa bizim susturma kaydimizi da sil
        if (label.equals("unmute") && parts.length > 1) {
            State t = states.get(parts[1].toLowerCase(Locale.ROOT));
            if (t != null) t.muteUntil = 0;
            return;
        }

        if (!(e.getCommandSource() instanceof Player p)) return;
        if (!e.getResult().isAllowed()) return;
        if (p.hasPermission("yedilimasaguard.bypass")) return;

        int from;
        if (TARGETED.contains(label)) from = 2;
        else if (REPLY.contains(label)) from = 1;
        else if (label.equals("mail") && parts.length > 1 && parts[1].equalsIgnoreCase("send")) from = 3;
        else return;

        State s = state(p.getUsername());
        long now = System.currentTimeMillis();
        if (now < s.muteUntil) {
            e.setResult(CommandExecuteEvent.CommandResult.denied());
            sendMuted(p, s, now);
            return;
        }
        if (parts.length <= from) return;

        String text = String.join(" ", Arrays.copyOfRange(parts, from, parts.length));
        String[] r = Filter.analyze(text);
        if (r != null) {
            e.setResult(CommandExecuteEvent.CommandResult.denied());
            punish(p, r, text, "pm");
        }
    }

    // =====================================================================
    //  CEZA SISTEMI
    // =====================================================================
    // 1-2. ihlal: warn (30s, 1m) | 3. ihlal: warn (3m30s) + mute
    // Mute sirasi: 15m > 30m > 1h > 4h ipmute (+mute). Mute baslayinca uyarilar sifirlanir.
    // ipmute sonrasi tekrar: her uyarida ipwarn + warn, her mutede ipmute + mute
    private void punish(Player p, String[] hit, String mesaj, String kanal) {
        String kat = hit[0];
        String eslesen = hit[2];
        String name = p.getUsername();
        String sunucu = p.getCurrentServer().map(cs -> cs.getServerInfo().getName()).orElse("-");
        State s = state(name);
        String sebep = "Sohbet Koruması - " + kat + (kanal.equals("pm") ? " (Özel Mesaj)" : "");

        int w;
        String warnTxt;
        String muteTxt = null;
        boolean ipMute = false;
        synchronized (s) {
            long now = System.currentTimeMillis();
            if (s.warnTime > 0 && now - s.warnTime > warnExpire) s.warn = 0;
            if (s.muteUntil > 0 && now > s.muteUntil && now - s.muteUntil > levelExpire) s.level = 0;
            s.warn++;
            s.warnTime = now;
            w = s.warn;
            int lvl = s.level;

            warnTxt = warnDur[Math.min(w, 3) - 1];
            if (lvl >= 4) console("ipwarn " + name + " " + warnTxt + " " + sebep);
            console("warn " + name + " " + warnTxt + " " + sebep);
            dbLog(p, "warn", kat, kanal, warnTxt, w, sunucu, eslesen, now + parseDur(warnTxt));
            if (lvl >= 4) dbLog(p, "ipwarn", kat, kanal, warnTxt, w, sunucu, eslesen, now + parseDur(warnTxt));

            if (w >= MAX_WARNINGS) {
                s.warn = 0;
                s.warnTime = 0;
                muteTxt = muteDur[Math.min(lvl, 3)];
                long mt = parseDur(muteTxt);
                if (lvl >= 3) {
                    ipMute = true;
                    console("ipmute " + name + " " + muteTxt + " " + sebep);
                }
                console("mute " + name + " " + muteTxt + " " + sebep);
                dbLog(p, "mute", kat, kanal, muteTxt, w, sunucu, eslesen, now + mt);
                if (ipMute) dbLog(p, "ipmute", kat, kanal, muteTxt, w, sunucu, eslesen, now + mt);
                s.level++;
                s.muteUntil = now + mt;
                s.muteReason = kat;
            }
        }
        int kalan = Math.max(0, MAX_WARNINGS - w);

        // ---- oyuncuya ----
        msg(p, LINE);
        msg(p, PREFIX + sc("&cmesajin engellendi!"));
        msg(p, sc("&7sebep: ") + "&e" + kat + (kanal.equals("pm") ? " " + sc("&8(ozel mesaj)") : ""));
        msg(p, sc("&7engellenen ifade: ") + "&c\"" + eslesen + "\"");
        msg(p, sc("&7uyari: ") + "&e" + w + "&7/&e" + MAX_WARNINGS + " &8| " + sc("&7kalan hak: ") + (kalan > 0 ? "&a" : "&c") + kalan);
        msg(p, sc("&7ceza: ") + "&e" + warnTxt + " warn" + (muteTxt != null ? " &8+ &c" + muteTxt + (ipMute ? " ipmute" : " mute") : ""));
        if (muteTxt != null) {
            msg(p, sc("&c3/3 uyari doldu, susturuldun!"));
        } else {
            msg(p, sc("&6bu ifadeyi bir daha yazma, yoksa susturulursun!"));
        }
        sendAppeal(p);
        msg(p, LINE);

        // ---- yetkililere ----
        String ceza = muteTxt != null ? " &8| &c+" + muteTxt + (ipMute ? " ipmute" : " mute") : "";
        String l1 = GUARD + "&e" + name + " &8» &c" + kat + " &8(" + sc("&7uyari ") + "&e" + w + "/" + MAX_WARNINGS
                + " &8| " + sc("&7kalan ") + "&a" + kalan + ceza + "&8)";
        String l2 = "&8   " + sc("&7ifade: ") + "&c\"" + eslesen + "\" &8| " + sc("&7kanal: ") + "&f" + kanal
                + " &8| " + sc("&7sunucu: ") + "&f" + sunucu;
        String l3 = "&8   " + sc("&7mesaj: ") + "&f" + mesaj;
        for (Player o : server.getAllPlayers()) {
            if (o.hasPermission("yedilimasaguard.notify")) {
                msg(o, l1);
                msg(o, l2);
                msg(o, l3);
            }
        }
        logger.info("{} engellendi [{}] {} ifade='{}' uyari={}/{}{} mesaj='{}'", name, kanal, kat, eslesen, w, MAX_WARNINGS,
                muteTxt != null ? " MUTE " + muteTxt : "", mesaj);

        // ---- mute yediyse: yedigi sunucuya genel duyuru (kelime/cumle gostermez) ----
        if (muteTxt != null) {
            String ann = GUARD + "&e" + name + " " + sc("&7oyuncusu ") + "&c" + kat + " " + sc("&7sebebiyle ")
                    + "&e" + muteTxt + " " + sc("&7sure ile ") + "&c" + (ipMute ? sc("ip mute") : sc("susturuldu")) + "&7.";
            Component comp = LEGACY.deserialize(ann);
            p.getCurrentServer().ifPresent(cs -> cs.getServer().sendMessage(comp));
        }
    }

    // =====================================================================
    //  VERITABANI (Neon PostgreSQL)
    // =====================================================================
    private Connection connect() throws SQLException {
        java.util.Properties pr = new java.util.Properties();
        pr.setProperty("user", dbUser);
        pr.setProperty("password", dbPass);
        Connection c = new org.postgresql.Driver().connect(dbUrl, pr);
        if (c == null) throw new SQLException("Baglanti kurulamadi: " + dbUrl);
        return c;
    }

    private void dbInit() {
        dbExec.submit(() -> {
            try (Connection c = connect(); Statement st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS yg_punishments ("
                        + "id BIGSERIAL PRIMARY KEY,"
                        + "player_name TEXT NOT NULL,"
                        + "player_uuid TEXT NOT NULL,"
                        + "type TEXT NOT NULL,"
                        + "category TEXT NOT NULL,"
                        + "channel TEXT,"
                        + "duration TEXT,"
                        + "warn_no INT,"
                        + "server_name TEXT,"
                        + "detail TEXT,"
                        + "created_at TIMESTAMPTZ NOT NULL DEFAULT now(),"
                        + "expires_at TIMESTAMPTZ)");
                st.execute("CREATE INDEX IF NOT EXISTS yg_punishments_created ON yg_punishments (created_at DESC)");
                // site icin: yazilan kelime/cumle (detail) YOK
                st.execute("CREATE OR REPLACE VIEW yg_public_punishments AS "
                        + "SELECT id, player_name, type, category, channel, duration, warn_no, server_name, created_at, expires_at "
                        + "FROM yg_punishments");
                logger.info("Neon veritabani baglandi, tablolar hazir.");
            } catch (Exception ex) {
                logger.error("Neon veritabani baglantisi basarisiz: {}", ex.getMessage());
            }
        });
    }

    private void dbLog(Player p, String type, String kat, String kanal, String dur, int warnNo, String sunucu,
                       String detail, long expiresMs) {
        if (!dbEnabled || dbExec == null) return;
        String name = p.getUsername();
        String uuid = p.getUniqueId().toString();
        dbExec.submit(() -> {
            try (Connection c = connect();
                 PreparedStatement ps = c.prepareStatement(
                         "INSERT INTO yg_punishments (player_name, player_uuid, type, category, channel, duration, warn_no, server_name, detail, expires_at) "
                                 + "VALUES (?,?,?,?,?,?,?,?,?,?)")) {
                ps.setString(1, name);
                ps.setString(2, uuid);
                ps.setString(3, type);
                ps.setString(4, kat);
                ps.setString(5, kanal);
                ps.setString(6, dur);
                ps.setInt(7, warnNo);
                ps.setString(8, sunucu);
                ps.setString(9, detail);
                ps.setTimestamp(10, new Timestamp(expiresMs));
                ps.executeUpdate();
            } catch (Exception ex) {
                logger.error("Veritabanina yazilamadi: {}", ex.getMessage());
            }
        });
    }

    // =====================================================================
    //  KOMUTLAR
    // =====================================================================
    private final class AdminCommand implements SimpleCommand {
        @Override
        public boolean hasPermission(Invocation inv) {
            return inv.source().hasPermission("yedilimasaguard.admin");
        }

        @Override
        public void execute(Invocation inv) {
            CommandSource src = inv.source();
            String[] a = inv.arguments();
            if (a.length == 0) {
                msg(src, "&d&lʏᴇᴅɪʟɪɴᴇᴛᴡᴏʀᴋ ɢᴜᴀʀᴅ &7- " + sc("komutlar"));
                msg(src, "&f/ymg status <oyuncu> &7- " + sc("uyari / mute durumu"));
                msg(src, "&f/ymg sifirla <oyuncu> &7- " + sc("uyari ve mute seviyesini sifirlar"));
                msg(src, "&f/ymg reload &7- " + sc("config yeniler"));
                msg(src, "&f/ymgtest <mesaj> &7- " + sc("neden engellenecegini test eder"));
                msg(src, "&f/ymg kapat &7- " + sc("sohbeti kilitler"));
                msg(src, "&f/ymg ac &7- " + sc("kilidi acar"));
                msg(src, "&f/ymg temizle &7- " + sc("sohbeti siler"));
                return;
            }
            switch (a[0].toLowerCase(Locale.ROOT)) {
                case "reload" -> {
                    loadConfig();
                    msg(src, PREFIX + sc("&aconfig yenilendi."));
                }
                case "status", "durum" -> {
                    String n = a.length > 1 ? a[1] : (src instanceof Player pl ? pl.getUsername() : null);
                    if (n == null) { msg(src, PREFIX + sc("&ckullanim: /ymg status <oyuncu>")); return; }
                    State s = state(n);
                    long left = s.muteUntil - System.currentTimeMillis();
                    msg(src, PREFIX + "&e" + n + " &7- " + sc("uyari: ") + "&e" + s.warn + "&7/&e" + MAX_WARNINGS
                            + " &8| " + sc("&7mute seviyesi: ") + "&e" + s.level
                            + (left > 0 ? " &8| &c" + fmt(left) + sc(" susturma kaldi") : ""));
                }
                case "sifirla", "sıfırla" -> {
                    if (a.length < 2) { msg(src, PREFIX + sc("&ckullanim: /ymg sifirla <oyuncu>")); return; }
                    states.remove(a[1].toLowerCase(Locale.ROOT));
                    msg(src, PREFIX + "&e" + a[1] + " " + sc("&aadli oyuncunun uyari ve mute seviyesi sifirlandi."));
                }
                case "kapat", "kilit" -> {
                    locked = true;
                    server.sendMessage(LEGACY.deserialize(PREFIX + sc("&csohbet yetkililer tarafindan kilitlendi.")));
                }
                case "ac", "aç", "unkilit" -> {
                    locked = false;
                    server.sendMessage(LEGACY.deserialize(PREFIX + sc("&asohbet tekrar acildi!")));
                }
                case "temizle", "sil" -> {
                    for (int i = 0; i < 100; i++) server.sendMessage(Component.empty());
                    server.sendMessage(LEGACY.deserialize(PREFIX + sc("&esohbet temizlendi.")));
                }
                default -> msg(src, PREFIX + sc("&cbilinmeyen komut. /ymg yaz."));
            }
        }
    }

    private final class TestCommand implements SimpleCommand {
        @Override
        public boolean hasPermission(Invocation inv) {
            return inv.source().hasPermission("yedilimasaguard.admin");
        }

        @Override
        public void execute(Invocation inv) {
            String text = String.join(" ", inv.arguments());
            String[] r = Filter.analyze(text);
            if (r == null) msg(inv.source(), PREFIX + sc("&atemiz: bu mesaj engellenmezdi."));
            else msg(inv.source(), PREFIX + sc("&cengellenir ") + "&8(&e" + r[0] + "&8) " + sc("&7kural: ") + "&e" + r[1]
                    + " &8| " + sc("&7ifade: ") + "&c\"" + r[2] + "\"");
        }
    }
}
