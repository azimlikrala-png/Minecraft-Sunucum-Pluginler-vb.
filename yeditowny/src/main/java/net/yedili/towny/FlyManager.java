package net.yedili.towny;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.yedili.towny.Model.Claim;
import net.yedili.towny.Model.Town;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** /fly: kasaba baskani sadece kendi kasaba sinirlari icinde ucabilir. Sinirdan cikinca ucus aninda kapanir. */
final class FlyManager implements CommandExecutor, Listener {
    private final YediliTowny pl;
    private final Set<UUID> flying = new HashSet<>();
    /** Ucus kapaninca dusme hasari almasin diye kisa sureli koruma (bitis zamani). */
    private final Map<UUID, Long> noFall = new HashMap<>();

    FlyManager(YediliTowny pl) { this.pl = pl; }

    /** null = serbest; degilse sebep mesaj anahtari. */
    private String denyReason(Player p) {
        if (p.hasPermission("yeditilowny.fly.her-yerde")) return null;
        Town t = pl.towns.townOf(p);
        if (t == null || t.ruined) return "fly.yetki-yok";
        if (!pl.towns.isStaff(pl.towns.res(p)) && !p.hasPermission("yeditilowny.fly")) return "fly.yetki-yok";
        Claim c = pl.towns.claimAt(p.getLocation());
        if (c == null || !c.town.equals(t.key)) return "fly.kasaba-disi";
        if (pl.wars.inWar(t.key)) return "fly.savasta";
        if (pl.combat.inCombat(p.getUniqueId())) return "fly.savasta-kapandi";
        return null;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); return true; }
        if (!pl.getConfig().getBoolean("kasaba.fly-aktif", true)) { pl.msg.send(p, "fly.yetki-yok"); return true; }
        if (flying.contains(p.getUniqueId())) { disable(p, "fly.kapandi", false); return true; }
        String why = denyReason(p);
        if (why != null) {
            pl.msg.send(p, why);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return true;
        }
        flying.add(p.getUniqueId());
        p.setAllowFlight(true);
        p.setFlying(true);
        pl.msg.send(p, "fly.acildi");
        p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.6f, 1.4f);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.6f);
        return true;
    }

    void tick() {
        enforceOthers();
        long now = System.currentTimeMillis();
        noFall.values().removeIf(t -> t < now);
        for (UUID id : new ArrayList<>(flying)) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) { flying.remove(id); continue; }
            if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) { flying.remove(id); continue; }
            String why = denyReason(p);
            if (why == null) continue;
            boolean border = why.equals("fly.kasaba-disi");
            disable(p, border ? "fly.sinir-disi" : why.equals("fly.savasta") ? "fly.savas-basladi" : why, border);
        }
    }

    /** Baska eklentilerin (Essentials vb.) actigi ucusu da kasaba sinirina zorlar. */
    private void enforceOthers() {
        if (!pl.getConfig().getBoolean("kasaba.fly-zorla", true)) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (flying.contains(p.getUniqueId())) continue;
            if (!p.getAllowFlight() && !p.isFlying()) continue;
            if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) continue;
            if (p.hasPermission("yeditilowny.fly.her-yerde")) continue;
            if (denyReason(p) == null) continue;
            p.setFlying(false);
            p.setAllowFlight(false);
            noFall.put(p.getUniqueId(), System.currentTimeMillis() + 15_000L);
            pl.msg.send(p, "fly.sinir-disi");
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.6f, 1.3f);
        }
    }

    /** /fly baska eklentiye gitmesin: her zaman bizim kontrolumuz calissin. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onFlyCmd(PlayerCommandPreprocessEvent e) {
        String m = e.getMessage();
        int sp = m.indexOf(' ');
        String lab = m.substring(1, sp < 0 ? m.length() : sp).toLowerCase(java.util.Locale.ROOT);
        if (!lab.equals("fly") && !lab.equals("essentials:fly") && !lab.equals("efly") && !lab.equals("uc")) return;
        e.setCancelled(true);
        onCommand(e.getPlayer(), null, "fly", new String[0]);
    }

    private void disable(Player p, String msgKey, boolean alarm) {
        flying.remove(p.getUniqueId());
        if (p.getGameMode() != GameMode.CREATIVE && p.getGameMode() != GameMode.SPECTATOR) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
        noFall.put(p.getUniqueId(), System.currentTimeMillis() + 15_000L);
        pl.msg.send(p, msgKey);
        if (alarm) {
            p.showTitle(Title.title(Component.empty(), Messages.c(pl.msg.raw("fly.sinir-disi")),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(400))));
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.6f, 1.3f);
        }
        p.playSound(p.getLocation(), Sound.ENTITY_BAT_TAKEOFF, 0.8f, 0.6f);
    }

    @EventHandler
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof Player p)) return;
        Long until = noFall.get(p.getUniqueId());
        if (until != null && until >= System.currentTimeMillis()) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        if (flying.remove(id) && e.getPlayer().getGameMode() != GameMode.CREATIVE && e.getPlayer().getGameMode() != GameMode.SPECTATOR) {
            e.getPlayer().setFlying(false);
            e.getPlayer().setAllowFlight(false);
        }
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) { /* tick zaten kasaba disina cikilmis sayip kapatir */ }
}
