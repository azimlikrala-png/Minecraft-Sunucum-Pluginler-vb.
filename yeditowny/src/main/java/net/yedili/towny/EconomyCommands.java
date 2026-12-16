package net.yedili.towny;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.yedili.towny.Model.Resident;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Ekonomi ve gunluk komutlar: bakiye, paragonder, ekonomi, enflasyon, altinbozdur, meslek, sat, harita. */
final class EconomyCommands implements CommandExecutor, TabCompleter {
    private final YediliTowny pl;

    EconomyCommands(YediliTowny pl) { this.pl = pl; }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "bakiye" -> balance(s, a);
            case "paragonder" -> {
                if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); break; }
                long v = a.length < 2 ? -1 : EconomyManager.parseAmount(a[1]);
                if (v <= 0) pl.msg.send(s, "kullanim.paragonder"); else pl.eco.transfer(p, a[0], v);
            }
            case "ekonomi" -> adminEco(s, a);
            case "enflasyon" -> inflation(s);
            case "altinbozdur" -> {
                if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); break; }
                pl.eco.sellGold(p);
            }
            case "meslek" -> {
                if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); break; }
                if (a.length == 0) { pl.gui.openJobs(p); break; }
                String j = TownCommand.norm(a[0]);
                if (j.equals("birak")) { pl.jobs.setJob(p, null); break; }
                String job = null;
                for (String x : JobAndShopManager.JOBS) if (TownCommand.norm(x).equals(j)) job = x;
                if (job == null) pl.msg.send(p, "kullanim.meslek"); else pl.jobs.setJob(p, job);
            }
            case "sat" -> {
                if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); break; }
                pl.gui.openShop(p);
            }
            case "harita" -> {
                if (a.length >= 1 && s.hasPermission("yeditilowny.admin") && pl.webMap != null) {
                    if (!pl.webMap.enabled()) { s.sendMessage("§cCanli harita kapali (config: canli-harita.aktif / jdbc-url)."); break; }
                    if (a[0].equalsIgnoreCase("render")) {
                        String w = a.length >= 2 ? a[1] : "earth";
                        int r = a.length >= 3 ? Math.max(256, (int) Math.min(100000, EconomyManager.parseAmount(a[2]))) : pl.getConfig().getInt("canli-harita.yaricap", 10000);
                        int n = pl.webMap.enqueueAll(w, r);
                        s.sendMessage(n < 0 ? "§cDunya bulunamadi: " + w : "§a" + n + " karo siraya alindi (" + w + "). Durum: /harita durum");
                    } else if (a[0].equalsIgnoreCase("test") && s instanceof org.bukkit.entity.Player tp) pl.webMap.testTile(tp);
                    else s.sendMessage("§7Harita durumu: §f" + pl.webMap.status());
                    break;
                }
                String url = pl.mapUrl();
                Component link = Component.text(url).color(NamedTextColor.AQUA).decorate(TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.openUrl(url))
                        .hoverEvent(HoverEvent.showText(Messages.c(pl.msg.raw("harita.ipucu"))));
                s.sendMessage(Messages.c(pl.msg.prefix + pl.msg.raw("harita.mesaj")).append(link));
            }
            default -> { }
        }
        return true;
    }

    private void balance(CommandSender s, String[] a) {
        if (a.length >= 1 && s.hasPermission("yeditilowny.admin")) {
            Resident r = pl.towns.byName(a[0]);
            if (r == null) { pl.msg.send(s, "oyuncu.bulunamadi", "oyuncu", a[0]); return; }
            pl.msg.send(s, "ekonomi.bakiye-diger", "oyuncu", r.name, "miktar", pl.eco.fmt(r.balance));
            return;
        }
        if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); return; }
        pl.msg.send(p, "ekonomi.bakiye", "miktar", pl.eco.fmt(pl.towns.res(p).balance));
    }

    private void adminEco(CommandSender s, String[] a) {
        if (!s.hasPermission("yeditilowny.admin")) { pl.msg.send(s, "genel.yetki-yok"); return; }
        if (a.length < 3) { pl.msg.send(s, "kullanim.ekonomi"); return; }
        Resident r = pl.towns.byName(a[1]);
        if (r == null) { pl.msg.send(s, "oyuncu.bulunamadi", "oyuncu", a[1]); return; }
        long v = EconomyManager.parseAmount(a[2]);
        if (v < 0) { pl.msg.send(s, "ekonomi.gecersiz-miktar"); return; }
        switch (TownCommand.norm(a[0])) {
            case "ver", "give" -> r.balance += v;
            case "al", "take" -> r.balance = Math.max(0, r.balance - v);
            case "ayarla", "set" -> r.balance = v;
            default -> { pl.msg.send(s, "kullanim.ekonomi"); return; }
        }
        pl.towns.dirty(r);
        pl.msg.send(s, "ekonomi.yonetici-tamam", "oyuncu", r.name, "miktar", pl.eco.fmt(r.balance));
    }

    private void inflation(CommandSender s) {
        double infl = pl.eco.inflation() * 100.0;
        String[] kv = {
            "birim", pl.eco.unit(),
            "toplam", pl.eco.fmt(pl.eco.totalSupply()),
            "oyuncu_toplam", pl.eco.fmt(pl.eco.playerTotal()),
            "banka_toplam", pl.eco.fmt(pl.eco.bankTotal()),
            "enflasyon", String.format(Locale.US, "%.1f", infl),
            "kur", String.format(Locale.US, "%.2f", pl.eco.goldRate()),
            "baz", String.format(Locale.US, "%.2f", pl.getConfig().getDouble("altin.baz-fiyat", 10)),
            "kasaba_maliyet", pl.eco.fmt(pl.getConfig().getLong("kasaba.kurma-maliyeti", 500)),
            "claim_maliyet", pl.eco.fmt(pl.getConfig().getLong("arazi.claim-maliyeti", 100)),
            "ulus_maliyet", pl.eco.fmt(pl.getConfig().getLong("kasaba.ulus-kurma-maliyeti", 2000)),
            "vergi", pl.eco.fmt(pl.getConfig().getLong("vergi.chunk-basina-gunluk", 10)),
            "gunluk_satis", String.valueOf(pl.towns.stat("gold_sold_today", 0)),
            "satis_etki", String.format(Locale.US, "%.1f", pl.eco.dailySalesEffect() * 100.0)
        };
        for (String l : pl.msg.list("enflasyon.satirlar")) {
            for (int i = 0; i + 1 < kv.length; i += 2) l = l.replace("{" + kv[i] + "}", kv[i + 1]);
            s.sendMessage(Messages.c(l));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        String c = cmd.getName().toLowerCase(Locale.ROOT);
        if ((c.equals("paragonder") || c.equals("bakiye")) && a.length == 1) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (c.equals("ekonomi")) {
            if (a.length == 1) { for (String x : List.of("ver", "al", "ayarla")) if (x.startsWith(last)) out.add(x); }
            else if (a.length == 2) { for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName()); }
        } else if (c.equals("meslek") && a.length == 1) {
            for (String x : List.of("madenci", "ciftci", "oduncu", "avci", "birak")) if (x.startsWith(last)) out.add(x);
        }
        return out;
    }
}
