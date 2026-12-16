package net.yedili.towny;

import net.yedili.towny.Model.Nation;
import net.yedili.towny.Model.Rank;
import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /town (/t, /kasaba) ve yonetici komutu /yeditilowny. */
final class TownCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("kur", "sil", "isim", "davet", "katil", "ayril", "at", "banka", "claim", "unclaim",
            "rutbe", "savas", "savaskabul", "savasred", "spawn", "setspawn", "izinler", "settax", "plotsell", "plotbuy", "plotunsell", "alarm", "sinir", "bilgi", "liste", "yardim");

    private final YediliTowny pl;

    TownCommand(YediliTowny pl) { this.pl = pl; }

    static String norm(String s) {
        return Model.key(s).replace('ı', 'i').replace('ş', 's').replace('ğ', 'g').replace('ü', 'u').replace('ö', 'o').replace('ç', 'c');
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (cmd.getName().equalsIgnoreCase("yeditilowny")) return admin(s, a);
        if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); return true; }
        if (a.length == 0) { pl.gui.open(p); return true; }
        TownManager tm = pl.towns;
        String sub = norm(a[0]);
        switch (sub) {
            case "kur", "create", "new" -> {
                if (a.length < 2) pl.msg.send(p, "kullanim.kur"); else tm.createTown(p, a[1]);
            }
            case "sil", "delete" -> {
                Town t = tm.townOf(p);
                if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); break; }
                if (!tm.isMayor(t, p.getUniqueId())) { pl.msg.send(p, "kasaba.sadece-baskan"); break; }
                if (a.length < 2 || !norm(a[1]).equals("onayla")) { pl.msg.send(p, "kasaba.sil-onay"); break; }
                String name = t.name;
                UUID mayorId = t.mayor;
                tm.deleteTown(t);
                tm.setStat("founded:" + mayorId, Math.max(0, tm.stat("founded:" + mayorId, 0) - 1));
                tm.broadcast("kasaba.silindi", "kasaba", name);
            }
            case "isim", "rename" -> { if (a.length < 2) pl.msg.send(p, "kullanim.isim"); else tm.rename(p, a[1]); }
            case "davet", "invite" -> { if (a.length < 2) pl.msg.send(p, "kullanim.davet"); else tm.invite(p, a[1]); }
            case "katil", "join" -> { if (a.length < 2) pl.msg.send(p, "kullanim.katil"); else tm.join(p, a[1]); }
            case "ayril", "leave" -> tm.leave(p);
            case "at", "kick" -> { if (a.length < 2) pl.msg.send(p, "kullanim.at"); else tm.kick(p, a[1]); }
            case "banka", "bank" -> bank(p, a);
            case "claim", "arazial" -> tm.claim(p);
            case "unclaim", "arazibirak" -> tm.unclaim(p);
            case "rutbe", "rank" -> {
                if (a.length < 3) { pl.msg.send(p, "kullanim.rutbe"); break; }
                Rank r = switch (norm(a[2])) { case "baskan" -> Rank.BASKAN; case "yardimci" -> Rank.YARDIMCI; case "sakin" -> Rank.SAKIN; default -> null; };
                if (r == null) { pl.msg.send(p, "kullanim.rutbe"); break; }
                tm.setRank(p, a[1], r);
            }
            case "savas", "war" -> { if (a.length < 2) pl.msg.send(p, "kullanim.savas"); else pl.wars.declare(p, a[1]); }
            case "spawn", "ev", "home", "git", "tp" -> {
                Town t = tm.townOf(p);
                if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); break; }
                Location dest = tm.spawnOf(t);
                if (dest == null) { pl.msg.send(p, "spawn.dunya-yok"); break; }
                pl.rtp.homeTeleport(p, dest);
            }
            case "setspawn", "spawnayarla", "sethome" -> tm.setSpawn(p);
            case "izinler", "izin", "perms" -> pl.gui.openPerms(p);
            case "savaskabul", "savaskabulet" -> pl.wars.accept(p);
            case "savasisinlan" -> pl.wars.frontTeleport(p);
            case "savasred", "savasreddet" -> pl.wars.decline(p);
            case "settax", "vergi" -> {
                long v = a.length < 2 ? -1 : EconomyManager.parseAmount(a[1]);
                if (v < 0) pl.msg.send(p, "kullanim.settax"); else tm.setTax(p, v);
            }
            case "plotsell", "arsasat" -> {
                long v = a.length < 2 ? -1 : EconomyManager.parseAmount(a[1]);
                if (v <= 0) pl.msg.send(p, "kullanim.plotsell"); else tm.plotSell(p, v);
            }
            case "plotbuy", "arsaal" -> tm.plotBuy(p);
            case "plotunsell", "arsaiptal" -> tm.plotUnsell(p);
            case "alarm" -> {
                Boolean on = null;
                if (a.length >= 2) on = switch (norm(a[1])) { case "ac", "on", "acik" -> true; case "kapat", "off", "kapali" -> false; default -> null; };
                tm.toggleAlarm(p, on);
            }
            case "sinir", "border" -> {
                Resident r = tm.res(p);
                r.border = !r.border;
                pl.msg.send(p, r.border ? "sinir.gosterim-acik" : "sinir.gosterim-kapali");
            }
            case "bilgi", "info" -> {
                Town t = a.length >= 2 ? tm.find(a[1]) : tm.townOf(p);
                if (t == null) pl.msg.send(p, a.length >= 2 ? "kasaba.bulunamadi" : "kasaba.kasabada-degil", "kasaba", a.length >= 2 ? a[1] : "");
                else info(p, t);
            }
            case "liste", "list" -> list(p);
            default -> help(p);
        }
        return true;
    }

    private void help(CommandSender s) { for (String l : pl.msg.list("yardim.kasaba")) s.sendMessage(Messages.c(l)); }

    private void bank(Player p, String[] a) {
        String act = a.length < 2 ? "bakiye" : norm(a[1]);
        switch (act) {
            case "yatir", "deposit" -> {
                long v = a.length < 3 ? -1 : EconomyManager.parseAmount(a[2]);
                if (v <= 0) pl.msg.send(p, "kullanim.banka"); else pl.towns.deposit(p, v);
            }
            case "cek", "withdraw" -> {
                long v = a.length < 3 ? -1 : EconomyManager.parseAmount(a[2]);
                if (v <= 0) pl.msg.send(p, "kullanim.banka"); else pl.towns.withdraw(p, v);
            }
            default -> {
                Town t = pl.towns.townOf(p);
                if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return; }
                pl.msg.send(p, "banka.bakiye", "banka", pl.eco.fmt(t.bank), "borc", pl.eco.fmt(t.debt), "vergi", pl.eco.fmt(t.tax));
            }
        }
    }

    private void info(CommandSender s, Town t) {
        Nation n = pl.towns.nationOf(t);
        Resident mayor = pl.towns.residents.get(t.mayor);
        pl.msg.sendRaw(s, "bilgi.baslik", "kasaba", t.name);
        pl.msg.sendRaw(s, "bilgi.ulus", "ulus", n == null ? pl.msg.raw("ulus.yok") : n.name);
        pl.msg.sendRaw(s, "bilgi.baskan", "oyuncu", mayor == null ? "?" : mayor.name);
        pl.msg.sendRaw(s, "bilgi.durum", "durum", pl.towns.status(t));
        pl.msg.sendRaw(s, "bilgi.banka", "banka", pl.eco.fmt(t.bank));
        if (t.debt > 0) pl.msg.sendRaw(s, "bilgi.borc", "borc", pl.eco.fmt(t.debt));
        pl.msg.sendRaw(s, "bilgi.vergi", "vergi", pl.eco.fmt(t.tax));
        pl.msg.sendRaw(s, "bilgi.arazi", "sayi", String.valueOf(pl.towns.countClaims(t.key)), "limit", pl.towns.limitText(t));
        var nx = pl.towns.nextLevel(pl.towns.countClaims(t.key));
        pl.msg.sendRaw(s, "bilgi.seviye", "seviye", pl.towns.levelName(t));
        if (nx != null) pl.msg.sendRaw(s, "bilgi.sonraki", "sonraki", nx.name(), "kalan", String.valueOf(nx.chunks() - pl.towns.countClaims(t.key)), "maliyet", pl.eco.fmt(pl.towns.claimCost(t)));
        StringBuilder sb = new StringBuilder();
        for (UUID id : t.members) {
            Resident m = pl.towns.residents.get(id);
            if (m == null) continue;
            if (sb.length() > 0) sb.append("&7, ");
            boolean on = Bukkit.getPlayer(id) != null;
            sb.append(on ? "&a" : "&f").append(m.name).append(" &8(").append(pl.towns.rankLabel(t, m)).append("&8)");
        }
        pl.msg.sendRaw(s, "bilgi.uyeler", "sayi", String.valueOf(t.members.size()), "liste", sb.toString());
    }

    private void list(CommandSender s) {
        List<Town> all = new ArrayList<>(pl.towns.towns.values());
        all.sort(Comparator.comparingInt((Town t) -> -t.members.size()));
        pl.msg.sendRaw(s, "liste.baslik", "sayi", String.valueOf(all.size()));
        int i = 0;
        for (Town t : all) {
            if (++i > 15) break;
            Nation n = pl.towns.nationOf(t);
            pl.msg.sendRaw(s, "liste.satir", "sira", String.valueOf(i), "kasaba", t.name, "uye", String.valueOf(t.members.size()),
                    "ulus", n == null ? pl.msg.raw("ulus.yok") : n.name);
        }
    }

    // ------------------------------------------------------------------ yonetici
    private boolean admin(CommandSender s, String[] a) {
        if (!s.hasPermission("yeditilowny.admin")) { pl.msg.send(s, "genel.yetki-yok"); return true; }
        String sub = a.length == 0 ? "" : norm(a[0]);
        switch (sub) {
            case "reload" -> {
                pl.reloadAll();
                pl.msg.send(s, "yonetici.yenilendi");
            }
            case "savasbitir" -> {
                if (a.length < 2) { pl.wars.endAll(); }
                else {
                    Town t = pl.towns.find(a[1]);
                    if (t == null) { pl.msg.send(s, "kasaba.bulunamadi", "kasaba", a[1]); break; }
                    Model.War w = pl.wars.warOf(t.key);
                    if (w != null) pl.wars.end(w, "savas.bitti-yonetici");
                }
                pl.msg.send(s, "yonetici.savas-bitti");
            }
            case "kasabasil" -> {
                Town t = a.length < 2 ? null : pl.towns.find(a[1]);
                if (t == null) { pl.msg.send(s, "kasaba.bulunamadi", "kasaba", a.length < 2 ? "" : a[1]); break; }
                String name = t.name;
                pl.towns.deleteTown(t);
                pl.towns.broadcast("kasaba.silindi", "kasaba", name);
            }
            case "vergi" -> { pl.towns.runDaily(); pl.msg.send(s, "yonetici.vergi-calisti"); }
            case "haritayenile" -> { pl.map.tick(true); pl.msg.send(s, "yonetici.harita-yenilendi"); }
            default -> pl.msg.send(s, "yonetici.kullanim");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        if (cmd.getName().equalsIgnoreCase("yeditilowny")) {
            if (a.length == 1) for (String x : List.of("reload", "savasbitir", "kasabasil", "vergi", "haritayenile")) if (x.startsWith(last)) out.add(x);
            else if (a.length == 2 && (norm(a[0]).equals("kasabasil") || norm(a[0]).equals("savasbitir"))) townNames(out, last);
            return out;
        }
        if (a.length == 1) { for (String x : SUBS) if (x.startsWith(last)) out.add(x); return out; }
        String sub = norm(a[0]);
        if (a.length == 2) {
            switch (sub) {
                case "davet", "invite", "at", "kick", "rutbe", "rank" -> players(out, last);
                case "katil", "join", "savas", "war", "bilgi", "info" -> townNames(out, last);
                case "banka", "bank" -> { for (String x : List.of("yatir", "cek", "bakiye")) if (x.startsWith(last)) out.add(x); }
                case "alarm" -> { for (String x : List.of("ac", "kapat")) if (x.startsWith(last)) out.add(x); }
                case "sil" -> { if ("onayla".startsWith(last)) out.add("onayla"); }
                default -> { }
            }
        } else if (a.length == 3 && (sub.equals("rutbe") || sub.equals("rank"))) {
            for (String x : List.of("Başkan", "Yardımcı", "Sakin")) if (x.toLowerCase(Locale.ROOT).startsWith(last)) out.add(x);
        }
        return out;
    }

    private void players(List<String> out, String last) {
        for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
    }

    private void townNames(List<String> out, String last) {
        for (Town t : pl.towns.towns.values()) if (t.name.toLowerCase(Locale.ROOT).startsWith(last)) out.add(t.name);
    }
}
