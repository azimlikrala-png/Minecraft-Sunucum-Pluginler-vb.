package net.yedili.guard;

import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static net.yedili.guard.Msg.sc;
import static net.yedili.guard.YediliGuard.send;

/** /ban /ipban /mute /ipmute /warn /ipwarn /kick /unban /unmute /unwarn /history /yediliguard */
final class Cmds {
    private final YediliGuard pl;

    Cmds(YediliGuard pl) {
        this.pl = pl;
    }

    private void reg(CommandManager cm, Object plugin, String name, SimpleCommand cmd, String... aliases) {
        cm.register(cm.metaBuilder(name).aliases(aliases).plugin(plugin).build(), cmd);
    }

    void register(CommandManager cm, Object plugin) {
        reg(cm, plugin, "ban", new Punish(Punishment.BAN, "ban"));
        reg(cm, plugin, "ipban", new Punish(Punishment.IPBAN, "ban"));
        reg(cm, plugin, "mute", new Punish(Punishment.MUTE, "mute"));
        reg(cm, plugin, "ipmute", new Punish(Punishment.IPMUTE, "mute"));
        reg(cm, plugin, "warn", new Punish(Punishment.WARN, "warn"));
        reg(cm, plugin, "ipwarn", new Punish(Punishment.IPWARN, "warn"));
        reg(cm, plugin, "kick", new Punish(Punishment.KICK, "kick"));
        reg(cm, plugin, "unban", new Un(Set.of(Punishment.BAN, Punishment.IPBAN), "ban"));
        reg(cm, plugin, "unmute", new Un(Set.of(Punishment.MUTE, Punishment.IPMUTE), "mute"));
        reg(cm, plugin, "unwarn", new Unwarn());
        reg(cm, plugin, "history", new History(), "ceza", "gecmis");
        reg(cm, plugin, "yediliguard", new Main(), "yg", "ymg", "yedilimasaguard", "sohbet");
        reg(cm, plugin, "ymgtest", new TestCmd());
        reg(cm, plugin, "discord", inv -> inv.source().sendMessage(pl.discordInvite()), "dc");
    }

    private static String actorOf(CommandSource s) {
        return s instanceof Player p ? p.getUsername() : "Konsol";
    }

    private void noPerm(CommandSource s) {
        send(s, pl.cfg.prefix + sc("&cbu komutu kullanmak için yetkin yok."));
    }

    private void err(CommandSource s, String text) {
        send(s, pl.cfg.prefix + "&c" + text);
    }

    // =====================================================================
    //  /ban /ipban /mute /ipmute /warn /ipwarn /kick
    // =====================================================================
    private final class Punish implements SimpleCommand {
        private final String type, node;

        Punish(String type, String node) {
            this.type = type;
            this.node = node;
        }

        @Override
        public boolean hasPermission(Invocation inv) {
            return pl.can(inv.source(), node);
        }

        @Override
        public List<String> suggest(Invocation inv) {
            String[] a = inv.arguments();
            if (a.length <= 1) return pl.onlineNames(a.length == 0 ? "" : a[0]);
            return List.of();
        }

        private String usage() {
            boolean ip = type.startsWith("ip");
            String who = ip ? "<oyuncu|ip>" : "<oyuncu>";
            if (type.equals(Punishment.KICK)) return "/kick <oyuncu> [sebep] [-s]";
            return "/" + type + " " + who + " [süre] [sebep] [-s]   (süre yazmazsan kalıcı)";
        }

        @Override
        public void execute(Invocation inv) {
            CommandSource src = inv.source();
            if (!pl.can(src, node)) {
                noPerm(src);
                return;
            }
            String[] a = inv.arguments();
            if (a.length == 0) {
                err(src, "Kullanım: " + usage());
                return;
            }
            List<String> rest = new ArrayList<>(Arrays.asList(a).subList(1, a.length));
            boolean silent = rest.removeIf(s -> s.equalsIgnoreCase("-s"));
            long dur = 0;
            if (!type.equals(Punishment.KICK) && !rest.isEmpty()) {
                String first = rest.get(0);
                if (Msg.isDuration(first)) {
                    dur = Msg.parseDur(first);
                    rest.remove(0);
                    if (dur <= 0) {
                        err(src, "Geçersiz süre. Örnek: 30m, 12h, 7d, 1w, 1mo, 1y, 1d12h");
                        return;
                    }
                } else if (first.equalsIgnoreCase("perm") || first.equalsIgnoreCase("kalici") || first.equalsIgnoreCase("kalıcı")) {
                    rest.remove(0);
                }
            }
            String reason = rest.isEmpty() ? pl.cfg.defaultReason : String.join(" ", rest);

            boolean ip = type.startsWith("ip");
            YediliGuard.Target t = pl.resolve(a[0], ip);
            if (t.error != null) {
                err(src, t.error);
                return;
            }
            String actor = actorOf(src);
            if (src instanceof Player sp && sp.getUsername().equalsIgnoreCase(t.name)) {
                err(src, "Kendine ceza veremezsin.");
                return;
            }
            if (t.online != null && src instanceof Player
                    && (t.online.hasPermission("yediliguard.exempt") || t.online.hasPermission("yediliguard.admin"))) {
                err(src, t.name + " oyuncusuna ceza veremezsin (korumalı).");
                return;
            }
            if (type.equals(Punishment.BAN) || type.equals(Punishment.IPBAN)) {
                Punishment ex = pl.store.activeBan(t.name, t.uuid, t.ip);
                if (ex != null) {
                    err(src, t.name + " zaten banlı (#" + ex.id + ").");
                    return;
                }
            }
            if (type.equals(Punishment.MUTE) || type.equals(Punishment.IPMUTE)) {
                Punishment ex = pl.store.activeMute(t.name, t.uuid, t.ip);
                if (ex != null) {
                    err(src, t.name + " zaten susturulmuş (#" + ex.id + ").");
                    return;
                }
            }

            YediliGuard.Req r = new YediliGuard.Req();
            r.type = type;
            r.name = t.name;
            r.uuid = t.uuid;
            r.ip = t.ip;
            r.actor = actor;
            r.reason = reason;
            r.channel = "komut";
            r.server = t.online == null ? null : t.online.getCurrentServer().map(s -> s.getServerInfo().getName()).orElse(null);
            r.durationMs = dur;
            r.silent = silent;
            Punishment p = pl.issue(r);

            send(src, pl.cfg.prefix + "&a" + sc("işlem tamam: ") + "&e" + t.name + " &8» &c" + sc(type)
                    + " &8(" + sc("&7süre: ") + "&e" + (p.permanent() ? "Kalıcı" : Msg.fmt(dur)) + " &8| &7#" + p.id + "&8)");
        }
    }

    // =====================================================================
    //  /unban /unmute
    // =====================================================================
    private final class Un implements SimpleCommand {
        private final Set<String> types;
        private final String node;

        Un(Set<String> types, String node) {
            this.types = types;
            this.node = node;
        }

        @Override
        public boolean hasPermission(Invocation inv) {
            return pl.can(inv.source(), node);
        }

        @Override
        public List<String> suggest(Invocation inv) {
            String[] a = inv.arguments();
            return a.length <= 1 ? pl.onlineNames(a.length == 0 ? "" : a[0]) : List.of();
        }

        @Override
        public void execute(Invocation inv) {
            CommandSource src = inv.source();
            if (!pl.can(src, node)) {
                noPerm(src);
                return;
            }
            String[] a = inv.arguments();
            if (a.length == 0) {
                err(src, "Kullanım: /" + (node.equals("ban") ? "unban" : "unmute") + " <oyuncu|ip>");
                return;
            }
            List<Punishment> list = pl.store.liveMatching(a[0], types);
            if (list.isEmpty()) {
                err(src, "Aktif ceza bulunamadı: " + a[0]);
                return;
            }
            String actor = actorOf(src);
            for (Punishment p : list) {
                pl.store.markRemoved(p, actor);
                pl.db.upsert(p);
                pl.notifyStaff(pl.cfg.guardPrefix + "&e" + actor + " &8» &a" + sc("kaldırıldı ") + "&e" + p.name
                        + " &8(&c" + sc(p.type) + " &7#" + p.id + "&8)");
                if (p.isMute()) {
                    for (Player o : pl.server.getAllPlayers()) {
                        if (p.name != null && o.getUsername().equalsIgnoreCase(p.name)) {
                            send(o, pl.cfg.prefix + sc("&asusturman kaldırıldı, tekrar yazabilirsin!"));
                        }
                    }
                }
            }
            send(src, pl.cfg.prefix + "&a" + sc(list.size() + " ceza kaldırıldı."));
        }
    }

    private final class Unwarn implements SimpleCommand {
        @Override
        public boolean hasPermission(Invocation inv) {
            return pl.can(inv.source(), "warn");
        }

        @Override
        public void execute(Invocation inv) {
            CommandSource src = inv.source();
            if (!pl.can(src, "warn")) {
                noPerm(src);
                return;
            }
            String[] a = inv.arguments();
            if (a.length == 0) {
                err(src, "Kullanım: /unwarn <id>   (id'yi /history ile görebilirsin)");
                return;
            }
            long id;
            try {
                id = Long.parseLong(a[0].replace("#", ""));
            } catch (NumberFormatException ex) {
                err(src, "Geçersiz id: " + a[0]);
                return;
            }
            Punishment p = pl.store.byId(id);
            if (p == null || !p.isWarn() || !p.active) {
                err(src, "Aktif bir uyarı bulunamadı: #" + id);
                return;
            }
            pl.store.markRemoved(p, actorOf(src));
            pl.db.upsert(p);
            send(src, pl.cfg.prefix + "&a" + sc("uyarı kaldırıldı: ") + "&e" + p.name + " &7#" + p.id);
        }
    }

    // =====================================================================
    //  /history <oyuncu>
    // =====================================================================
    private void showHistory(CommandSource src, String name) {
        List<Punishment> h = pl.store.history(name);
        if (h.isEmpty()) {
            send(src, pl.cfg.prefix + sc("&7kayıt yok: ") + "&e" + name);
            return;
        }
        send(src, pl.cfg.prefix + "&e" + name + " &8- " + sc("&7son cezalar (" + h.size() + " kayıt)"));
        long now = System.currentTimeMillis();
        int from = Math.max(0, h.size() - 8);
        for (int i = h.size() - 1; i >= from; i--) {
            Punishment p = h.get(i);
            String durum = p.removedBy != null ? "&7kaldırıldı&8(" + p.removedBy + ")" : p.live(now) ? "&aaktif" : "&7bitti";
            send(src, "&8#" + p.id + " &c" + p.type + " &8| &f" + p.actor + " &8» &e" + (p.reason == null ? "-" : p.reason)
                    + " &8(&7" + (p.permanent() ? "Kalıcı" : Msg.fmt(p.expires - p.created)) + "&8) " + durum
                    + " &8" + Msg.date(p.created, pl.cfg.zone));
        }
    }

    private final class History implements SimpleCommand {
        @Override
        public boolean hasPermission(Invocation inv) {
            return pl.canAny(inv.source());
        }

        @Override
        public List<String> suggest(Invocation inv) {
            String[] a = inv.arguments();
            return a.length <= 1 ? pl.onlineNames(a.length == 0 ? "" : a[0]) : List.of();
        }

        @Override
        public void execute(Invocation inv) {
            CommandSource src = inv.source();
            if (!pl.canAny(src)) {
                noPerm(src);
                return;
            }
            String[] a = inv.arguments();
            if (a.length == 0) {
                err(src, "Kullanım: /history <oyuncu>");
                return;
            }
            showHistory(src, a[0]);
        }
    }

    // =====================================================================
    //  /yediliguard (yardim, reload, ...)
    // =====================================================================
    private void help(CommandSource src) {
        send(src, "&8&m                                    ");
        send(src, "&d&l" + sc("yediliguard") + " &7- " + sc("yardım menüsü"));
        String[][] cmds = {
                {"ban", "/ban <oyuncu> [süre] [sebep] [-s]", "oyuncuyu tüm sunuculardan banlar (süre yoksa kalıcı)"},
                {"ban", "/ipban <oyuncu|ip> [süre] [sebep] [-s]", "IP adresini banlar"},
                {"ban", "/unban <oyuncu|ip>", "banı kaldırır"},
                {"mute", "/mute <oyuncu> [süre] [sebep] [-s]", "oyuncuyu tüm sunucularda susturur"},
                {"mute", "/ipmute <oyuncu|ip> [süre] [sebep] [-s]", "IP adresini susturur"},
                {"mute", "/unmute <oyuncu|ip>", "susturmayı kaldırır"},
                {"warn", "/warn <oyuncu> [süre] [sebep] [-s]", "oyuncuyu uyarır"},
                {"warn", "/ipwarn <oyuncu|ip> [süre] [sebep] [-s]", "IP üzerindeki herkesi uyarır"},
                {"warn", "/unwarn <id>", "uyarıyı kaldırır"},
                {"kick", "/kick <oyuncu> [sebep] [-s]", "oyuncuyu proxy'den atar"},
                {"any", "/history <oyuncu>", "oyuncunun ceza geçmişi"},
                {"admin", "/yediliguard reload", "config.properties ve filtreyi yeniler"},
                {"admin", "/yediliguard status <oyuncu>", "Guard uyarı sayısı ve mute seviyesi"},
                {"admin", "/yediliguard sifirla <oyuncu>", "Guard uyarı ve mute sayacını sıfırlar"},
                {"admin", "/yediliguard test <mesaj>", "mesajın neden engelleneceğini test eder"},
                {"admin", "/yediliguard kapat | ac | temizle", "sohbeti kilitle / aç / temizle"},
        };
        for (String[] c : cmds) {
            boolean ok = c[0].equals("any") ? pl.canAny(src) : pl.can(src, c[0]);
            if (!ok) continue;
            send(src, "&f" + c[1] + " &8- &7" + sc(c[2]));
        }
        send(src, sc("&7süre örnekleri: ") + "&e30s 15m 2h 7d 1w 1mo 1y 1d12h " + sc("&7| süre yazma = kalıcı | -s = sessiz"));
        send(src, sc("&7yetkiler: ") + "&eyediliguard.admin " + "&8| &eyediliguard.ban &8| &eyediliguard.mute &8| &eyediliguard.warn &8| &eyediliguard.kick");
        send(src, "&8&m                                    ");
    }

    private final class Main implements SimpleCommand {
        @Override
        public boolean hasPermission(Invocation inv) {
            return pl.canAny(inv.source());
        }

        @Override
        public List<String> suggest(Invocation inv) {
            String[] a = inv.arguments();
            if (a.length <= 1) {
                List<String> out = new ArrayList<>();
                String p = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
                for (String s : List.of("help", "reload", "status", "sifirla", "test", "kapat", "ac", "temizle", "history")) {
                    if (s.startsWith(p)) out.add(s);
                }
                return out;
            }
            return a.length == 2 ? pl.onlineNames(a[1]) : List.of();
        }

        @Override
        public void execute(Invocation inv) {
            CommandSource src = inv.source();
            if (!pl.canAny(src)) {
                noPerm(src);
                return;
            }
            String[] a = inv.arguments();
            if (a.length == 0 || a[0].equalsIgnoreCase("help") || a[0].equalsIgnoreCase("yardim")) {
                help(src);
                return;
            }
            String sub = a[0].toLowerCase(Locale.ROOT);
            if (sub.equals("history") || sub.equals("check")) {
                if (a.length < 2) err(src, "Kullanım: /yediliguard history <oyuncu>");
                else showHistory(src, a[1]);
                return;
            }
            if (!pl.can(src, "admin")) {
                noPerm(src);
                return;
            }
            switch (sub) {
                case "reload" -> {
                    pl.reloadAll();
                    send(src, pl.cfg.prefix + sc("&aconfig.properties ve filtre yenilendi."));
                }
                case "status", "durum" -> {
                    String n = a.length > 1 ? a[1] : (src instanceof Player pp ? pp.getUsername() : null);
                    if (n == null) {
                        err(src, "Kullanım: /yediliguard status <oyuncu>");
                        return;
                    }
                    int[] c = pl.guardCounts(n);
                    send(src, pl.cfg.prefix + "&e" + n + " &7- " + sc("uyarı: ") + "&e" + c[0] + "&7/&e" + pl.cfg.maxWarnings
                            + " &8| " + sc("&7mute seviyesi: ") + "&e" + c[1]);
                }
                case "sifirla", "sıfırla" -> {
                    if (a.length < 2) {
                        err(src, "Kullanım: /yediliguard sifirla <oyuncu>");
                        return;
                    }
                    String actor = actorOf(src);
                    int n = 0;
                    for (Punishment p : pl.store.history(a[1])) {
                        if (pl.cfg.guardActor.equals(p.actor) && p.active && (p.isWarn() || p.isMute())) {
                            pl.store.markRemoved(p, actor);
                            pl.db.upsert(p);
                            n++;
                        }
                    }
                    send(src, pl.cfg.prefix + "&e" + a[1] + " " + sc("&aGuard sayacı sıfırlandı (" + n + " kayıt)."));
                }
                case "test" -> {
                    String text = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
                    testMsg(src, text);
                }
                case "kapat", "kilit" -> {
                    pl.locked = true;
                    pl.server.sendMessage(Msg.c(pl.cfg.prefix + sc("&csohbet yetkililer tarafından kilitlendi.")));
                }
                case "ac", "aç", "unkilit" -> {
                    pl.locked = false;
                    pl.server.sendMessage(Msg.c(pl.cfg.prefix + sc("&asohbet tekrar açıldı!")));
                }
                case "temizle", "sil" -> {
                    for (int i = 0; i < 100; i++) pl.server.sendMessage(Component.empty());
                    pl.server.sendMessage(Msg.c(pl.cfg.prefix + sc("&esohbet temizlendi.")));
                }
                default -> err(src, "Bilinmeyen komut. /yediliguard help yaz.");
            }
        }
    }

    private void testMsg(CommandSource src, String text) {
        String[] r = Filter.analyze(text);
        if (r == null) {
            send(src, pl.cfg.prefix + sc("&atemiz: bu mesaj engellenmezdi."));
        } else {
            send(src, pl.cfg.prefix + sc("&cengellenir ") + "&8(&e" + r[0] + "&8) " + sc("&7kural: ") + "&e" + r[1]
                    + " &8| " + sc("&7ifade: ") + "&c\"" + r[2] + "\"");
        }
    }

    private final class TestCmd implements SimpleCommand {
        @Override
        public boolean hasPermission(Invocation inv) {
            return pl.can(inv.source(), "admin");
        }

        @Override
        public void execute(Invocation inv) {
            if (!pl.can(inv.source(), "admin")) {
                noPerm(inv.source());
                return;
            }
            testMsg(inv.source(), String.join(" ", inv.arguments()));
        }
    }
}
