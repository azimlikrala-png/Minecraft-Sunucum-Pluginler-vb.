package net.yedili.towny;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Combat (savas) sayaci: PvP'de 20 sn, yenilenir. Bu surede komut yok, cikarsan oyuncu olur ve esyalari duser. */
final class CombatManager implements Listener {
    private final YediliTowny pl;
    private final Map<UUID, Long> until = new HashMap<>();

    CombatManager(YediliTowny pl) { this.pl = pl; }

    boolean enabled() { return pl.getConfig().getBoolean("combat.aktif", true); }

    boolean inCombat(UUID id) {
        Long u = until.get(id);
        return u != null && u > System.currentTimeMillis();
    }

    private long left(UUID id) {
        Long u = until.get(id);
        return u == null ? 0 : Math.max(0, (u - System.currentTimeMillis() + 999) / 1000);
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(pl, () -> {
            long now = System.currentTimeMillis();
            for (UUID id : List.copyOf(until.keySet())) {
                Player p = Bukkit.getPlayer(id);
                Long u = until.get(id);
                if (p == null || u == null) { until.remove(id); continue; }
                if (u <= now) {
                    until.remove(id);
                    p.sendActionBar(Messages.c(pl.msg.raw("combat.bitti-bar")));
                    pl.msg.send(p, "combat.bitti");
                } else {
                    bar(p);
                }
            }
        }, 20L, 20L);
    }

    private void bar(Player p) {
        p.sendActionBar(Messages.c(pl.msg.raw("combat.bar", "sn", String.valueOf(left(p.getUniqueId())))));
    }

    private void tag(Player p, long ms) {
        boolean first = !inCombat(p.getUniqueId());
        until.put(p.getUniqueId(), System.currentTimeMillis() + ms);
        if (first) pl.msg.send(p, "combat.basladi", "sn", String.valueOf(ms / 1000));
        bar(p);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!enabled() || !(e.getEntity() instanceof Player victim)) return;
        Entity d = e.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Entity s) d = s;
        if (!(d instanceof Player attacker) || attacker.equals(victim)) return;
        long ms = Math.max(1, pl.getConfig().getInt("combat.sure", 20)) * 1000L;
        tag(attacker, ms);
        tag(victim, ms);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) { until.remove(e.getEntity().getUniqueId()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (!enabled() || !inCombat(p.getUniqueId()) || p.hasPermission("yeditilowny.bypass")) return;
        String cmd = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        int colon = cmd.indexOf(':');
        if (colon >= 0) cmd = cmd.substring(colon + 1);
        for (String ok : pl.getConfig().getStringList("combat.izinli-komutlar")) if (ok.equalsIgnoreCase(cmd)) return;
        e.setCancelled(true);
        pl.msg.send(p, "combat.komut", "sn", String.valueOf(left(p.getUniqueId())));
    }

    /** Savas sirasinda cikan oyuncu olur, esyalari yere duser. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (!enabled() || !inCombat(p.getUniqueId())) { until.remove(p.getUniqueId()); return; }
        until.remove(p.getUniqueId());
        Bukkit.getServer().broadcast(Messages.c(pl.msg.prefix + pl.msg.raw("combat.cikis", "oyuncu", p.getName())));
        p.setHealth(0.0);
    }
}
