package net.yedili.towny;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** /rtp: earth dunyasinda rastgele yere isinlanma. Geri sayim sirasinda hareket edilirse iptal olur. */
final class RtpManager implements Listener {
    private static final Set<Material> BAD = Set.of(Material.CACTUS, Material.MAGMA_BLOCK, Material.FIRE, Material.SOUL_FIRE, Material.LAVA,
            Material.WATER, Material.POWDER_SNOW, Material.SWEET_BERRY_BUSH, Material.WITHER_ROSE, Material.CAMPFIRE, Material.SOUL_CAMPFIRE,
            Material.BUBBLE_COLUMN, Material.KELP, Material.SEAGRASS, Material.TALL_SEAGRASS, Material.ICE, Material.BLUE_ICE, Material.PACKED_ICE);

    private final YediliTowny pl;
    private final Map<UUID, BukkitTask> running = new HashMap<>();
    private final Map<UUID, Long> lastUse = new HashMap<>();

    RtpManager(YediliTowny pl) { this.pl = pl; }

    void start(Player p) {
        var cfg = pl.getConfig();
        World w = Bukkit.getWorld(cfg.getString("rtp.dunya", "earth"));
        if (w == null) { pl.msg.send(p, "rtp.dunya-yok", "dunya", cfg.getString("rtp.dunya", "earth")); return; }
        if (running.containsKey(p.getUniqueId())) { pl.msg.send(p, "rtp.zaten"); return; }
        long cd = cfg.getLong("rtp.bekleme-saniye", 60) * 1000L;
        Long last = lastUse.get(p.getUniqueId());
        if (last != null && !p.hasPermission("yeditilowny.bypass") && System.currentTimeMillis() - last < cd) {
            pl.msg.send(p, "rtp.bekleme", "saniye", String.valueOf((cd - (System.currentTimeMillis() - last) + 999) / 1000));
            return;
        }
        long cost = cfg.getLong("rtp.ucret", 0);
        if (cost > 0 && pl.towns.res(p).balance < cost) { pl.msg.send(p, "ekonomi.yetersiz", "miktar", pl.eco.fmt(cost)); return; }

        final Location from = p.getLocation().clone();
        final int total = Math.max(1, cfg.getInt("rtp.geri-sayim", 5));
        final Location[] spot = {null};
        final boolean[] searchDone = {false};
        findSpot(w, 0, loc -> { spot[0] = loc; searchDone[0] = true; });
        pl.msg.send(p, "rtp.basliyor", "saniye", String.valueOf(total));

        final int[] left = {total};
        final int[] tick = {0};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!p.isOnline()) { cancel(p.getUniqueId()); return; }
            Location now = p.getLocation();
            boolean moved = !now.getWorld().equals(from.getWorld())
                    || Math.abs(now.getX() - from.getX()) > 0.35 || Math.abs(now.getZ() - from.getZ()) > 0.35 || Math.abs(now.getY() - from.getY()) > 0.8;
            if (moved) {
                cancel(p.getUniqueId());
                p.sendActionBar(Messages.c(pl.msg.raw("rtp.iptal-aksiyon")));
                pl.msg.send(p, "rtp.iptal");
                p.playSound(now, Sound.BLOCK_ANVIL_LAND, 0.6f, 1.4f);
                return;
            }
            tick[0]++;
            // her 5 tickte partikul halkasi (4 tick = 1 sn degil; 20 tick = 1 sn icin tick sayaci 4'te bir)
            double t = tick[0] / 4.0;
            Location c = p.getLocation();
            for (int i = 0; i < 12; i++) {
                double a = t * 0.9 + i * Math.PI / 6.0;
                double y = (tick[0] % 20) / 20.0 * 2.0;
                Location pt = c.clone().add(Math.cos(a) * 1.1, y, Math.sin(a) * 1.1);
                c.getWorld().spawnParticle(Particle.REVERSE_PORTAL, pt, 1, 0, 0, 0, 0);
                if (i % 3 == 0) c.getWorld().spawnParticle(Particle.END_ROD, pt, 1, 0, 0, 0, 0);
            }
            c.getWorld().spawnParticle(Particle.PORTAL, c.clone().add(0, 1, 0), 10, 0.4, 0.8, 0.4, 0.3);
            if (tick[0] % 4 != 0) return;           // gorevler 5 tickte bir calisir; 4 calisma = 1 sn
            int sec = left[0];
            p.showTitle(Title.title(Messages.c("&6&l" + sec), Messages.c(pl.msg.raw("rtp.baslik-alt")),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
            p.playSound(c, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.7f + 0.15f * (total - sec));
            left[0]--;
            if (left[0] > 0) return;
            // sure doldu
            cancel(p.getUniqueId());
            if (!searchDone[0] || spot[0] == null) {
                pl.msg.send(p, "rtp.yer-yok");
                return;
            }
            if (cost > 0 && !pl.eco.take(pl.towns.res(p), cost)) { pl.msg.send(p, "ekonomi.yetersiz", "miktar", pl.eco.fmt(cost)); return; }
            lastUse.put(p.getUniqueId(), System.currentTimeMillis());
            Location dest = spot[0];
            c.getWorld().spawnParticle(Particle.PORTAL, c.clone().add(0, 1, 0), 80, 0.5, 1, 0.5, 0.8);
            p.playSound(c, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            p.teleportAsync(dest).thenAccept(ok -> Bukkit.getScheduler().runTask(pl, () -> {
                if (!ok || !p.isOnline()) return;
                dest.getWorld().spawnParticle(Particle.REVERSE_PORTAL, dest.clone().add(0, 1, 0), 80, 0.5, 1, 0.5, 0.6);
                dest.getWorld().spawnParticle(Particle.END_ROD, dest.clone().add(0, 1, 0), 30, 0.5, 1, 0.5, 0.1);
                p.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.2f);
                p.playSound(dest, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.3f);
                p.showTitle(Title.title(Messages.c(pl.msg.raw("rtp.baslik-ok")), Component.empty()));
                pl.msg.send(p, "rtp.isinlandi", "x", String.valueOf(dest.getBlockX()), "y", String.valueOf(dest.getBlockY()), "z", String.valueOf(dest.getBlockZ()));
            }));
        }, 5L, 5L);
        running.put(p.getUniqueId(), task);
    }

    private void cancel(UUID id) {
        BukkitTask t = running.remove(id);
        if (t != null) t.cancel();
    }

    /** Guvenli bir yer bulur (sinirli sayida deneme). Chunk'lar asenkron yuklenir, callback ana thread'dedir. */
    private void findSpot(World w, int attempt, Consumer<Location> done) {
        var cfg = pl.getConfig();
        if (attempt >= 20) { done.accept(null); return; }
        int min = Math.max(0, cfg.getInt("rtp.min-yaricap", 500));
        int max = Math.max(min + 1, cfg.getInt("rtp.max-yaricap", 5000));
        double wb = w.getWorldBorder().getSize() / 2.0 - 16;
        if (wb > 0 && max > wb) max = (int) wb;
        int cx0 = cfg.getInt("rtp.merkez-x", 0), cz0 = cfg.getInt("rtp.merkez-z", 0);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double ang = r.nextDouble(Math.PI * 2);
        double dist = min + r.nextDouble() * Math.max(1, max - min);
        int x = cx0 + (int) (Math.cos(ang) * dist), z = cz0 + (int) (Math.sin(ang) * dist);
        w.getChunkAtAsync(x >> 4, z >> 4).thenAccept(ch -> Bukkit.getScheduler().runTask(pl, () -> {
            try {
                if (!safeToLand(w, x, z)) { findSpot(w, attempt + 1, done); return; }
                int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                done.accept(new Location(w, x + 0.5, y + 1.0, z + 0.5, r.nextFloat() * 360f - 180f, 0f));
            } catch (Throwable t) {
                findSpot(w, attempt + 1, done);
            }
        }));
    }

    private boolean safeToLand(World w, int x, int z) {
        int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (y <= w.getMinHeight() + 1) return false;
        Block ground = w.getBlockAt(x, y, z);
        Material gm = ground.getType();
        if (!gm.isSolid() || BAD.contains(gm) || ground.isLiquid()) return false;
        if (!w.getBlockAt(x, y + 1, z).isPassable() || !w.getBlockAt(x, y + 2, z).isPassable()) return false;
        if (w.getBlockAt(x, y + 1, z).isLiquid()) return false;
        String biome = String.valueOf(w.getBiome(x, y, z)).toLowerCase();
        if (biome.contains("ocean") || biome.contains("river") && gm == Material.WATER) return false;
        // baskalarinin arazisine inme
        if (pl.getConfig().getBoolean("rtp.claim-disinda", true) && pl.towns.claims.containsKey(new Model.ChunkKey(w.getName(), x >> 4, z >> 4))) return false;
        return true;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { cancel(e.getPlayer().getUniqueId()); }
}
