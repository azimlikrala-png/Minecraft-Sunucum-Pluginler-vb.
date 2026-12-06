package net.yedili.guard;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.player.PlayerChatEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static net.yedili.guard.Msg.sc;

@Plugin(id = "yediliguard", name = "YediliNETWORK Guard", version = "3.0.0", authors = {"YediliNETWORK"})
public final class YediliGuard {

    static final String ADMIN = "yediliguard.admin";
    private static final Pattern IPV4 = Pattern.compile("^(\\d{1,3})(\\.\\d{1,3}){3}$");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)\\}");
    private static final Set<String> TARGETED = Set.of("msg", "tell", "w", "whisper", "m", "t", "pm", "dm",
            "emsg", "etell", "ew", "ewhisper", "epm", "mesaj", "fisilda");
    private static final Set<String> REPLY = Set.of("r", "reply", "er", "ereply");

    final ProxyServer server;
    final Logger logger;
    private final Path dataDir;
    volatile Config cfg;
    Store store;
    Db db;
    volatile boolean locked = false;
    private final Map<String, long[]> chatState = new ConcurrentHashMap<>(); // {lastChat, lastMuteMsg}

    @Inject
    public YediliGuard(ProxyServer server, Logger logger, @DataDirectory Path dataDir) {
        this.server = server;
        this.logger = logger;
        this.dataDir = dataDir;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent e) {
        store = new Store(dataDir, logger);
        db = new Db(logger);
        store.load();
        reloadAll();
        new Cmds(this).register(server.getCommandManager(), this);
        logger.info("YediliNETWORK Guard v3 yuklendi.");
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent e) {
        if (db != null) db.shutdown();
        if (store != null) store.shutdown();
    }

    /** config.properties + filtre + veritabani yenile (/yediliguard reload) */
    void reloadAll() {
        cfg = Config.load(dataDir, logger);
        Filter.configure(cfg.whitelist, cfg.extraBad, cfg.extraHosts, cfg.fAds, cfg.fBad, cfg.fSrv);
        db.configure(cfg, store.snapshotAll());
    }

    // =====================================================================
    //  YETKI
    // =====================================================================
    boolean can(CommandSource s, String node) {
        if (!(s instanceof Player)) return true; // konsol
        return s.hasPermission(ADMIN) || s.hasPermission("yedilimasaguard.admin") || s.hasPermission("yediliguard." + node);
    }

    boolean canAny(CommandSource s) {
        return can(s, "ban") || can(s, "mute") || can(s, "warn") || can(s, "kick");
    }

    boolean isStaff(Player o) {
        return o.hasPermission(ADMIN) || o.hasPermission("yediliguard.notify") || o.hasPermission("yedilimasaguard.notify")
                || o.hasPermission("yedilimasaguard.admin");
    }

    private boolean bypass(Player p) {
        return p.hasPermission("yediliguard.bypass") || p.hasPermission("yedilimasaguard.bypass");
    }

    // =====================================================================
    //  MESAJ YARDIMCILARI
    // =====================================================================
    static void send(CommandSource to, String legacy) {
        to.sendMessage(Msg.c(legacy));
    }

    void notifyStaff(String legacy) {
        for (Player o : server.getAllPlayers()) {
            if (isStaff(o)) send(o, legacy);
        }
    }

    private static String fill(String tpl, Map<String, String> v) {
        Matcher m = PLACEHOLDER.matcher(tpl);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String val = v.get(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(val == null ? m.group() : val));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private Component link(String text, String url) {
        return Component.text(text, NamedTextColor.AQUA, TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(url))
                .hoverEvent(HoverEvent.showText(Msg.c(sc("&7tıkla ve aç"))));
    }

    /** /discord, /dc: prefix + tiklanabilir davet baglantisi. */
    Component discordInvite() {
        Config c = cfg;
        return Msg.c(c.prefix + c.dcCmdMessage)
                .append(Component.text(c.dcCmdText, NamedTextColor.AQUA, TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.openUrl(c.dcCmdUrl))
                        .hoverEvent(HoverEvent.showText(Msg.c(c.dcCmdHover))));
    }

    /** Itiraz icin: web » ... | discord » ... (tiklanabilir) */
    Component appeal() {
        Config c = cfg;
        return Msg.c(sc("&7itiraz için: &fweb ") + "&8» ")
                .append(link(c.siteText, c.siteUrl))
                .append(Msg.c(" &8| " + sc("&fdiscord ") + "&8» "))
                .append(link(c.discordText, c.discordUrl));
    }

    private static String title(String type) {
        return switch (type) {
            case Punishment.BAN -> sc("banlandın!");
            case Punishment.IPBAN -> sc("ip banlandın!");
            case Punishment.MUTE -> sc("susturuldun!");
            case Punishment.IPMUTE -> sc("ip susturuldun!");
            case Punishment.WARN -> sc("uyarı aldın!");
            case Punishment.IPWARN -> sc("ip uyarı aldın!");
            default -> sc("sunucudan atıldın!");
        };
    }

    private Map<String, String> baseVars() {
        Config c = cfg;
        Map<String, String> v = new HashMap<>();
        v.put("site", c.siteText);
        v.put("discord", c.discordText);
        v.put("gp", c.guardPrefix);
        v.put("prefix", c.prefix);
        return v;
    }

    private Map<String, String> vars(Punishment p) {
        long now = System.currentTimeMillis();
        Map<String, String> v = baseVars();
        v.put("actor", p.actor);
        v.put("reason", p.reason == null || p.reason.isBlank() ? cfg.defaultReason : p.reason);
        v.put("duration", p.permanent() ? "Kalıcı" : Msg.fmt(p.expires - p.created));
        v.put("expires", p.permanent() ? "Asla" : Msg.date(p.expires, cfg.zone));
        v.put("remaining", p.permanent() ? "Kalıcı" : Msg.fmt(Math.max(1000, p.expires - now)));
        v.put("id", String.valueOf(p.id));
        v.put("player", p.name == null ? "-" : p.name);
        v.put("title", title(p.type));
        v.put("category", p.category == null ? "" : p.category);
        return v;
    }

    /** Sablonu satirlara bol. clickable=true ise tek basina {appeal} satiri tiklanabilir olur. */
    private List<Component> render(String tpl, Map<String, String> v, boolean clickable) {
        List<Component> out = new ArrayList<>();
        for (String line : tpl.split("\n", -1)) {
            if (clickable && line.trim().equals("{appeal}")) {
                out.add(appeal());
                continue;
            }
            out.add(Msg.c(fill(line.replace("{appeal}", "&7{site} &8| &7{discord}"), v)));
        }
        return out;
    }

    private Component screen(String key, Map<String, String> v) {
        List<Component> lines = render(cfg.t(key), v, false);
        TextComponent.Builder b = Component.text();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) b.append(Component.newline());
            b.append(lines.get(i));
        }
        return b.build();
    }

    private void sendLines(Player p, String key, Map<String, String> v) {
        for (Component c : render(cfg.t(key), v, true)) p.sendMessage(c);
    }

    // =====================================================================
    //  CEZA VERME (hepsi buradan gecer)
    // =====================================================================
    static final class Req {
        String type, name, uuid, ip, actor, reason, category, channel, server, detail;
        long durationMs;            // 0 = kalici
        boolean silent;             // -s : herkese duyuru yapma
        boolean notifyPlayer = true;
        boolean notifyStaff = true;
        boolean broadcast = true;
    }

    static final class Target {
        String name, uuid, ip, error;
        Player online;
    }

    static String ipOf(Player p) {
        try {
            return p.getRemoteAddress().getAddress().getHostAddress();
        } catch (Exception ex) {
            return null;
        }
    }

    Target resolve(String arg, boolean wantIp) {
        Target t = new Target();
        if (IPV4.matcher(arg).matches()) {
            if (!wantIp) {
                t.error = "Bu komut için oyuncu adı gir. IP için /ip... komutlarını kullan.";
                return t;
            }
            t.name = arg;
            t.ip = arg;
            return t;
        }
        Player o = server.getPlayer(arg).orElse(null);
        if (o != null) {
            t.online = o;
            t.name = o.getUsername();
            t.uuid = o.getUniqueId().toString();
            t.ip = ipOf(o);
        } else {
            String[] k = store.known(arg);
            if (k != null) {
                t.name = k[0];
                t.uuid = k[1].isEmpty() ? null : k[1];
                t.ip = k[2].isEmpty() ? null : k[2];
            } else {
                t.name = arg;
            }
        }
        if (wantIp && (t.ip == null || t.ip.isEmpty())) {
            t.error = "Bu oyuncunun IP adresi bilinmiyor (hiç girmemiş). IP'yi doğrudan yazabilirsin.";
        }
        return t;
    }

    List<String> onlineNames(String prefix) {
        List<String> out = new ArrayList<>();
        for (Player p : server.getAllPlayers()) {
            if (p.getUsername().toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) out.add(p.getUsername());
        }
        return out;
    }

    private List<Player> onlineTargets(Punishment p) {
        List<Player> out = new ArrayList<>();
        for (Player o : server.getAllPlayers()) {
            boolean match = false;
            if (p.name != null && o.getUsername().equalsIgnoreCase(p.name)) match = true;
            if (p.uuid != null && o.getUniqueId().toString().equals(p.uuid)) match = true;
            if (p.isIpType() && p.ip != null && p.ip.equals(ipOf(o))) match = true;
            if (match) out.add(o);
        }
        return out;
    }

    private static String typeLabel(String type) {
        return switch (type) {
            case Punishment.BAN -> "ban";
            case Punishment.IPBAN -> "ipban";
            case Punishment.MUTE -> "mute";
            case Punishment.IPMUTE -> "ipmute";
            case Punishment.WARN -> "warn";
            case Punishment.IPWARN -> "ipwarn";
            default -> "kick";
        };
    }

    Punishment issue(Req r) {
        Config c = cfg;
        long now = System.currentTimeMillis();
        Punishment p = new Punishment();
        p.type = r.type;
        p.name = r.name;
        p.uuid = r.uuid;
        p.ip = r.ip;
        p.actor = r.actor;
        p.reason = r.reason;
        p.category = r.category;
        p.channel = r.channel;
        p.server = r.server;
        p.detail = r.detail;
        p.created = now;
        p.expires = r.durationMs > 0 ? now + r.durationMs : 0;
        store.add(p);
        db.upsert(p);

        List<Player> targets = onlineTargets(p);
        RegisteredServer where = null;
        for (Player t : targets) {
            var cs = t.getCurrentServer();
            if (cs.isPresent()) {
                where = cs.get().getServer();
                break;
            }
        }
        Map<String, String> v = vars(p);

        // ---- etkisi ----
        switch (p.type) {
            case Punishment.BAN, Punishment.IPBAN -> {
                Component s = screen("screen.ban", v);
                for (Player t : targets) t.disconnect(s);
            }
            case Punishment.KICK -> {
                Component s = screen("screen.kick", v);
                for (Player t : targets) t.disconnect(s);
            }
            case Punishment.MUTE, Punishment.IPMUTE -> {
                if (r.notifyPlayer) for (Player t : targets) sendLines(t, "chat.mute", v);
            }
            default -> {
                if (r.notifyPlayer) for (Player t : targets) sendLines(t, "chat.warn", v);
            }
        }

        // ---- yetkililere ----
        if (r.notifyStaff && c.punishNotifyStaff) {
            String dur = p.isBan() || p.isMute() || p.isWarn() ? v.get("duration") : "-";
            notifyStaff(c.guardPrefix + "&e" + p.actor + " &8» &c" + sc(typeLabel(p.type)) + " &e" + v.get("player")
                    + " &8(" + sc("&7sebep: ") + "&e" + v.get("reason") + "&8 | " + sc("&7süre: ") + "&e" + dur
                    + " &8| &7#" + p.id + "&8)");
        }
        logger.info("[{}] {} -> {} | sebep='{}' sure={} id={}", typeLabel(p.type), p.actor, p.name, p.reason,
                p.permanent() ? "kalici" : Msg.fmt(p.expires - p.created), p.id);

        // ---- duyuru (yedigi sunucuya) ----
        if (r.broadcast && !r.silent && c.punishBroadcast) {
            String tpl = c.t("broadcast." + typeLabel(p.type));
            if (!tpl.isBlank() && where != null) where.sendMessage(Msg.c(fill(tpl, v)));
        }
        return p;
    }

    // =====================================================================
    //  OLAYLAR
    // =====================================================================
    @Subscribe(order = PostOrder.FIRST)
    public void onLogin(LoginEvent e) {
        Player p = e.getPlayer();
        String ip = ipOf(p);
        store.remember(p.getUsername(), p.getUniqueId().toString(), ip);
        Punishment b = store.activeBan(p.getUsername(), p.getUniqueId().toString(), ip);
        if (b != null) e.setResult(ResultedEvent.ComponentResult.denied(screen("screen.ban", vars(b))));
    }

    private long[] cs(String name) {
        return chatState.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> new long[2]);
    }

    private void sendMuted(Player p, Punishment m, long now) {
        long[] st = cs(p.getUsername());
        if (now - st[1] < 1500) return; // spam olmasin
        st[1] = now;
        sendLines(p, "chat.mute", vars(m));
    }

    @Subscribe(order = PostOrder.EARLY)
    public void onChat(PlayerChatEvent e) {
        if (!e.getResult().isAllowed()) return;
        Player p = e.getPlayer();
        long now = System.currentTimeMillis();

        // susturulmus mu? (tum sunucularda gecerli)
        Punishment m = store.activeMute(p.getUsername(), p.getUniqueId().toString(), ipOf(p));
        if (m != null) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            sendMuted(p, m, now);
            return;
        }
        Config c = cfg;
        if (!c.guardEnabled || bypass(p)) return;
        long[] st = cs(p.getUsername());

        if (locked) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            send(p, c.prefix + sc("&csohbet şu an yetkililer tarafından kilitlenmiştir!"));
            return;
        }
        if (c.cooldown > 0 && !p.hasPermission("yediliguard.cooldown.bypass") && !p.hasPermission("yedilimasaguard.cooldown.bypass")
                && now - st[0] < c.cooldown) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            send(p, c.prefix + sc("&cçok hızlı konuşuyorsun! biraz bekle."));
            return;
        }
        String[] r = Filter.analyze(e.getMessage());
        if (r != null) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            guardPunish(p, r, e.getMessage(), "chat");
            return;
        }
        st[0] = now;
    }

    @Subscribe(order = PostOrder.EARLY)
    public void onCommand(CommandExecuteEvent e) {
        if (!(e.getCommandSource() instanceof Player p)) return;
        if (!e.getResult().isAllowed()) return;

        String[] parts = e.getCommand().trim().split("\\s+");
        String label = parts[0].toLowerCase(Locale.ROOT);
        int ci = label.indexOf(':');
        if (ci >= 0) label = label.substring(ci + 1);

        int from;
        if (TARGETED.contains(label)) from = 2;
        else if (REPLY.contains(label)) from = 1;
        else if (label.equals("mail") && parts.length > 1 && parts[1].equalsIgnoreCase("send")) from = 3;
        else return;

        long now = System.currentTimeMillis();
        Punishment m = store.activeMute(p.getUsername(), p.getUniqueId().toString(), ipOf(p));
        if (m != null) {
            e.setResult(CommandExecuteEvent.CommandResult.denied());
            sendMuted(p, m, now);
            return;
        }
        Config c = cfg;
        if (!c.guardEnabled || !c.pmCheck || bypass(p) || parts.length <= from) return;

        String text = String.join(" ", Arrays.copyOfRange(parts, from, parts.length));
        String[] r = Filter.analyze(text);
        if (r != null) {
            e.setResult(CommandExecuteEvent.CommandResult.denied());
            guardPunish(p, r, text, "pm");
        }
    }

    // =====================================================================
    //  GUARD (otomatik ceza) - YediliNetworkGuard adiyla
    // =====================================================================
    /** {uyari sayisi, mute seviyesi}: sadece Guard'in aktif kayitlari. */
    int[] guardCounts(String name) {
        Config c = cfg;
        long now = System.currentTimeMillis();
        List<Punishment> h = store.history(name);
        int level = 0;
        long lastMute = 0;
        for (Punishment x : h) {
            if (c.guardActor.equals(x.actor) && x.type.equals(Punishment.MUTE) && x.active) {
                if (now - x.created <= c.levelExpire) level++;
                lastMute = Math.max(lastMute, x.created);
            }
        }
        int warns = 0;
        for (Punishment x : h) {
            if (c.guardActor.equals(x.actor) && x.type.equals(Punishment.WARN) && x.active
                    && x.created > lastMute && now - x.created <= c.warnExpire) warns++;
        }
        return new int[]{warns, level};
    }

    private Req guardReq(String type, Player p, String sebep, String kat, String kanal, String detail, long dur) {
        Req r = new Req();
        r.type = type;
        r.name = p.getUsername();
        r.uuid = p.getUniqueId().toString();
        r.ip = ipOf(p);
        r.actor = cfg.guardActor;
        r.reason = sebep;
        r.category = kat;
        r.channel = kanal;
        r.server = p.getCurrentServer().map(s -> s.getServerInfo().getName()).orElse("-");
        r.detail = detail;
        r.durationMs = dur;
        r.notifyPlayer = false;
        r.notifyStaff = false;
        r.broadcast = false;
        return r;
    }

    private void guardPunish(Player p, String[] hit, String text, String kanal) {
        Config c = cfg;
        String name = p.getUsername();
        int[] cnt = guardCounts(name);
        int level = cnt[1];
        int w = cnt[0] + 1;
        int max = c.maxWarnings;
        int left = Math.max(0, max - w);
        String warnDur = c.warnDurs[Math.min(w, c.warnDurs.length) - 1];
        String kat = hit[0];
        String sebep = "Sohbet Koruması - " + kat + (kanal.equals("pm") ? " (Özel Mesaj)" : "");
        String matched = hit[2].replace("&", "").replace("§", "");
        String detail = text.length() > 200 ? text.substring(0, 200) : text;
        String sunucu = p.getCurrentServer().map(s -> s.getServerInfo().getName()).orElse("-");

        issue(guardReq(Punishment.WARN, p, sebep, kat, kanal, detail, Msg.parseDur(warnDur)));
        if (level >= c.ipwarnFromLevel) {
            issue(guardReq(Punishment.IPWARN, p, sebep, kat, kanal, detail, Msg.parseDur(warnDur)));
        }
        String ceza = warnDur + " warn";
        String muteDur = null;
        boolean ipm = false;
        if (w >= max) {
            muteDur = c.muteDurs[Math.min(level, c.muteDurs.length - 1)];
            long md = Msg.parseDur(muteDur);
            Req mr = guardReq(Punishment.MUTE, p, sebep, kat, kanal, detail, md);
            mr.broadcast = c.broadcastGuardMute;
            issue(mr);
            if (level >= c.ipmuteFromLevel) {
                ipm = true;
                issue(guardReq(Punishment.IPMUTE, p, sebep, kat, kanal, detail, md));
            }
            ceza += " + " + muteDur + (ipm ? " ipmute + mute" : " mute");
        }

        // ---- oyuncuya ----
        Map<String, String> v = baseVars();
        v.put("category", kat);
        v.put("matched", c.showMatched ? matched : "***");
        v.put("warn", String.valueOf(Math.min(w, max)));
        v.put("max", String.valueOf(max));
        v.put("left", String.valueOf(left));
        v.put("leftcolor", left > 0 ? "&a" : "&c");
        v.put("punishment", ceza);
        sendLines(p, "chat.guard-warn", v);

        // ---- yetkililere ----
        if (c.notifyStaffGuard) {
            String l1 = c.guardPrefix + "&e" + name + " &8» &c" + kat + " &8(" + sc("&7uyarı ") + "&e" + Math.min(w, max) + "/" + max
                    + " &8| " + sc("&7kalan ") + "&a" + left + (muteDur != null ? " &8| &c+" + muteDur + (ipm ? " ipmute" : " mute") : "") + "&8)";
            String l2 = "&8   " + sc("&7ifade: ") + "&c\"" + matched + "\" &8| " + sc("&7kanal: ") + "&f" + kanal
                    + " &8| " + sc("&7sunucu: ") + "&f" + sunucu;
            String l3 = "&8   " + sc("&7mesaj: ") + "&f" + text.replace("&", "");
            for (Player o : server.getAllPlayers()) {
                if (isStaff(o)) {
                    send(o, l1);
                    send(o, l2);
                    send(o, l3);
                }
            }
        }
        logger.info("{} engellendi [{}] {} ifade='{}' uyari={}/{}{} mesaj='{}'", name, kanal, kat, matched, Math.min(w, max), max,
                muteDur != null ? " MUTE " + muteDur : "", text);
    }
}
