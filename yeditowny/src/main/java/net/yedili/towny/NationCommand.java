package net.yedili.towny;

import net.yedili.towny.Model.Nation;
import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import org.bukkit.Bukkit;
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

/** /nation (/ulus): ulus kurma, kasaba davet, katilma, vezir atama. */
final class NationCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("kur", "davet", "katil", "ayril", "at", "vezir", "vezirsil", "sil", "bilgi", "liste", "yardim");

    private final YediliTowny pl;

    NationCommand(YediliTowny pl) { this.pl = pl; }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); return true; }
        TownManager tm = pl.towns;
        String sub = a.length == 0 ? "bilgi" : TownCommand.norm(a[0]);
        switch (sub) {
            case "kur", "create" -> { if (a.length < 2) pl.msg.send(p, "kullanim.ulus-kur"); else tm.createNation(p, a[1]); }
            case "davet", "invite" -> { if (a.length < 2) pl.msg.send(p, "kullanim.ulus-davet"); else tm.nationInvite(p, a[1]); }
            case "katil", "join" -> { if (a.length < 2) pl.msg.send(p, "kullanim.ulus-katil"); else tm.nationJoin(p, a[1]); }
            case "ayril", "leave" -> tm.nationLeave(p);
            case "at", "kick" -> { if (a.length < 2) pl.msg.send(p, "kullanim.ulus-at"); else tm.nationKick(p, a[1]); }
            case "vezir" -> { if (a.length < 2) pl.msg.send(p, "kullanim.ulus-vezir"); else tm.setVizier(p, a[1], true); }
            case "vezirsil" -> { if (a.length < 2) pl.msg.send(p, "kullanim.ulus-vezir"); else tm.setVizier(p, a[1], false); }
            case "sil", "delete" -> {
                if (a.length < 2 || !TownCommand.norm(a[1]).equals("onayla")) pl.msg.send(p, "ulus.sil-onay"); else tm.deleteNation(p);
            }
            case "bilgi", "info" -> {
                Nation n = a.length >= 2 ? tm.nations.get(Model.key(a[1])) : tm.nationOf(tm.townOf(p));
                if (n == null) pl.msg.send(p, a.length >= 2 ? "ulus.bulunamadi" : "ulus.ulusta-degil", "ulus", a.length >= 2 ? a[1] : "");
                else info(p, n);
            }
            case "liste", "list" -> list(p);
            default -> { for (String l : pl.msg.list("yardim.ulus")) p.sendMessage(Messages.c(l)); }
        }
        return true;
    }

    private void info(CommandSender s, Nation n) {
        Resident king = pl.towns.residents.get(n.king);
        pl.msg.sendRaw(s, "ulusbilgi.baslik", "ulus", n.name);
        pl.msg.sendRaw(s, "ulusbilgi.kral", "oyuncu", king == null ? "?" : king.name);
        StringBuilder v = new StringBuilder();
        for (UUID id : n.viziers) { Resident r = pl.towns.residents.get(id); if (r != null) { if (v.length() > 0) v.append("&7, "); v.append("&f").append(r.name); } }
        pl.msg.sendRaw(s, "ulusbilgi.vezirler", "liste", v.length() == 0 ? pl.msg.raw("ulus.yok") : v.toString());
        Town cap = pl.towns.towns.get(n.capital);
        pl.msg.sendRaw(s, "ulusbilgi.baskent", "kasaba", cap == null ? "?" : cap.name);
        StringBuilder t = new StringBuilder();
        for (String k : n.towns) { Town x = pl.towns.towns.get(k); if (x != null) { if (t.length() > 0) t.append("&7, "); t.append("&f").append(x.name); } }
        pl.msg.sendRaw(s, "ulusbilgi.kasabalar", "sayi", String.valueOf(n.towns.size()), "liste", t.toString());
    }

    private void list(CommandSender s) {
        List<Nation> all = new ArrayList<>(pl.towns.nations.values());
        all.sort(Comparator.comparingInt((Nation n) -> -n.towns.size()));
        pl.msg.sendRaw(s, "ulusliste.baslik", "sayi", String.valueOf(all.size()));
        int i = 0;
        for (Nation n : all) {
            if (++i > 15) break;
            pl.msg.sendRaw(s, "ulusliste.satir", "sira", String.valueOf(i), "ulus", n.name, "kasaba", String.valueOf(n.towns.size()));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        if (a.length == 1) { for (String x : SUBS) if (x.startsWith(last)) out.add(x); return out; }
        if (a.length == 2) {
            switch (TownCommand.norm(a[0])) {
                case "davet", "at" -> { for (Town t : pl.towns.towns.values()) if (t.name.toLowerCase(Locale.ROOT).startsWith(last)) out.add(t.name); }
                case "katil", "bilgi" -> { for (Nation n : pl.towns.nations.values()) if (n.name.toLowerCase(Locale.ROOT).startsWith(last)) out.add(n.name); }
                case "vezir", "vezirsil" -> { for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName()); }
                case "sil" -> { if ("onayla".startsWith(last)) out.add("onayla"); }
                default -> { }
            }
        }
        return out;
    }
}
