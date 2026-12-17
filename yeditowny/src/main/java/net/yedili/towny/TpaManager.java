package net.yedili.towny;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** /tpa /tpahere /tpaccept /tpahereaccept /tpadeny /tpaheredeny. Istek 120 sn, 5 sn efektli geri sayim, hareket edersen iptal. */
final class TpaManager implements CommandExecutor, TabCompleter, Listener {
    private final YediliTowny pl;

    private record Req(UUID from, UUID to, boolean here, long exp) {}

    /** hedef -> gelen istekler */
    private final Map<UUID, List<Req>> inbox = new ConcurrentHashMap<>();

    TpaManager(YediliTowny pl) { this.pl = pl; }

    private void say(CommandSender s, String msg) { s.sendMessage(Messages.c(pl.msg.prefix + msg)); }

    private long ttl() { return pl.getConfig().getLong("tpa.istek-suresi", 120) * 1000L; }

    private List<Req> box(UUID id) { return inbox.computeIfAbsent(id, k -> new ArrayList<>()); }

    void purge() {
        long now = System.currentTimeMillis();
        for (List<Req> l : inbox.values()) l.removeIf(r -> r.exp < now);
        inbox.values().removeIf(List::isEmpty);
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); return true; }
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "tpa" -> request(p, a, false);
            case "tpahere" -> request(p, a, true);
            case "tpaccept" -> respond(p, a, false, true);
            case "tpahereaccept" -> respond(p, a, true, true);
            case "tpadeny" -> respond(p, a, false, false);
            case "tpaheredeny" -> respond(p, a, true, false);
            default -> { return false; }
        }
        return true;
    }

    private void request(Player p, String[] a, boolean here) {
        String cmd = here ? "tpahere" : "tpa";
        if (a.length < 1) { say(p, "&7Kullanım: &e/" + cmd + " <oyuncu>"); return; }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null) { say(p, "&cOyuncu bulunamadı ya da çevrimdışı."); return; }
        if (t.equals(p)) { say(p, "&cKendine istek gönderemezsin."); return; }
        if (!pl.settings.get(t.getUniqueId(), here ? "tpahere" : "tpa")) {
            say(p, "&c" + t.getName() + " &7ışınlanma isteklerini kapatmış. İstek gönderilemedi.");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return;
        }
        if (pl.combat.inCombat(p.getUniqueId())) { say(p, "&cSavaşırken ışınlanma isteği gönderemezsin."); return; }
        Req r = new Req(p.getUniqueId(), t.getUniqueId(), here, System.currentTimeMillis() + ttl());
        if (pl.settings.get(t.getUniqueId(), here ? "otokabul_tpahere" : "otokabul_tpa")) {
            say(p, "&a" + t.getName() + " &7isteğini otomatik kabul etti.");
            say(t, "&a" + p.getName() + " &7oyuncusunun isteği otomatik kabul edildi.");
            go(r);
            return;
        }
        List<Req> l = box(t.getUniqueId());
        l.removeIf(x -> x.from.equals(p.getUniqueId()) && x.here == here);
        l.add(r);
        long sec = ttl() / 1000;
        say(p, "&7İstek &e" + t.getName() + " &7oyuncusuna gönderildi. &8(" + sec + " saniye geçerli)");
        String acc = here ? "/tpahereaccept " : "/tpaccept ", den = here ? "/tpaheredeny " : "/tpadeny ";
        t.sendMessage(Messages.c(pl.msg.prefix + "&e" + p.getName() + (here
                ? " &7seni yanına çekmek istiyor!" : " &7sana ışınlanmak istiyor!")));
        t.sendMessage(Messages.c(pl.msg.prefix).append(Messages.c("&a&l[KABUL ET]").clickEvent(ClickEvent.runCommand(acc + p.getName())))
                .append(Component.text("  ")).append(Messages.c("&c&l[REDDET]").clickEvent(ClickEvent.runCommand(den + p.getName())))
                .append(Messages.c(" &8(" + sec + " sn)")));
        t.playSound(t.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.3f);
        t.playSound(t.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
        p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.6f, 1.5f);
    }

    private void respond(Player p, String[] a, boolean here, boolean accept) {
        purge();
        List<Req> l = inbox.get(p.getUniqueId());
        Req pick = null;
        if (l != null) {
            for (int i = l.size() - 1; i >= 0; i--) {
                Req r = l.get(i);
                if (r.here != here) continue;
                if (a.length >= 1) {
                    Player f = Bukkit.getPlayer(r.from);
                    if (f == null || !f.getName().equalsIgnoreCase(a[0])) continue;
                }
                pick = r;
                break;
            }
        }
        if (pick == null) {
            say(p, "&cBekleyen " + (here ? "&e/tpahere" : "&e/tpa") + " &cisteğin yok ya da süresi doldu.");
            return;
        }
        l.remove(pick);
        Player from = Bukkit.getPlayer(pick.from);
        if (from == null) { say(p, "&cİstek gönderen oyuncu çevrimdışı."); return; }
        if (!accept) {
            say(p, "&7İsteği reddettin.");
            say(from, "&c" + p.getName() + " &7isteğini reddetti.");
            from.playSound(from.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return;
        }
        say(p, "&aİstek kabul edildi.");
        say(from, "&a" + p.getName() + " &7isteğini kabul etti!");
        go(pick);
    }

    /** Kabul aninda tekrar sure ve cevrimici kontrolu; sonra efektli geri sayimi baslatir. */
    private void go(Req r) {
        Player from = Bukkit.getPlayer(r.from), to = Bukkit.getPlayer(r.to);
        if (from == null || to == null) return;
        if (r.exp < System.currentTimeMillis()) { say(to, "&cİsteğin süresi dolmuş."); return; }
        Player mover = r.here ? to : from, dest = r.here ? from : to;
        if (pl.combat.inCombat(mover.getUniqueId())) { say(mover, "&cSavaşırken ışınlanamazsın."); say(dest, "&cDiğer oyuncu savaşta, ışınlanma yapılamadı."); return; }
        Location loc = dest.getLocation().clone();
        pl.rtp.tpaTeleport(mover, loc);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        inbox.remove(id);
        for (List<Req> l : inbox.values()) l.removeIf(r -> r.from.equals(id));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length != 1) return out;
        String last = a[0].toLowerCase(Locale.ROOT);
        for (Player p : Bukkit.getOnlinePlayers()) if (!p.equals(s) && p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        return out;
    }
}
