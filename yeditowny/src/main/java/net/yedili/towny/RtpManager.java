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
    private final Map<UUID, Long> lastHome = new HashMap<>();
    private final Map<UUID, Long> lastLobby = new HashMap<>();

    RtpManager(YediliTowny pl) { this.pl = pl; }

    // ------------------------------------------------------------------ onceden bulunmus guvenli yerler (havuz): /rtp aninda isinlar
    private final java.util.ArrayDeque<Location> pool = new java.util.ArrayDeque<>();
    private int inFlight = 0;

    /** Arka planda guvenli yerleri hazirlar; boylece oyuncu beklemez. */
    void startFiller() {
        Bukkit.getScheduler().runTaskTimer(pl, () -> {
            var cfg = pl.getConfig();
            int target = cfg.getInt("rtp.havuz", 30);
            World w = Bukkit.getWorld(cfg.getString("rtp.dunya", "earth"));
            if (w == null || target <= 0) return;
            pool.removeIf(l -> l.getWorld() == null || !l.getWorld().equals(w));
            while (pool.size() + inFlight < target && inFlight < 3) {
                inFlight++;
                findSpot(w, 0, loc -> {
                    inFlight--;
                    if (loc != null && pool.size() < target) pool.add(loc);
                });
            }
        }, 100L, 10L);
    }

    private Location poll() {
        return pool.pollFirst();
    }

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
        final int timeoutRuns = Math.max(1, cfg.getInt("rtp.arama-zaman-asimi", 40)) * 4;   // gorev 5 tickte bir calisir: 4 calisma = 1 sn
        final Location[] spot = {null};
        final boolean[] searchDone = {false};
        Location pooled = poll();
        if (pooled != null) { spot[0] = pooled; searchDone[0] = true; }
        else startSearch(w, loc -> { spot[0] = loc; searchDone[0] = true; });
        pl.msg.send(p, "rtp.basliyor", "saniye", String.valueOf(total));

        final int[] left = {total};
        final int[] tick = {0};
        final int[] waited = {0};
        final boolean[] finishing = {false};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!p.isOnline()) { cancel(p.getUniqueId()); return; }
            Location c = p.getLocation();
            if (finishing[0]) {
                // geri sayim bitti, yer araniyor: bulunur bulunmaz isinla
                if (searchDone[0]) {
                    cancel(p.getUniqueId());
                    if (spot[0] == null) { pl.msg.send(p, "rtp.yer-yok"); return; }
                    teleport(p, c, spot[0], cost);
                } else if (++waited[0] > timeoutRuns) {
                    cancel(p.getUniqueId());
                    pl.msg.send(p, "rtp.yer-yok");
                } else if (waited[0] % 4 == 0) {
                    p.sendActionBar(Messages.c(pl.msg.raw("rtp.araniyor")));
                }
                return;
            }
            boolean moved = !c.getWorld().equals(from.getWorld())
                    || Math.abs(c.getX() - from.getX()) > 0.35 || Math.abs(c.getZ() - from.getZ()) > 0.35 || Math.abs(c.getY() - from.getY()) > 0.8;
            if (moved) {
                cancel(p.getUniqueId());
                p.sendActionBar(Messages.c(pl.msg.raw("rtp.iptal-aksiyon")));
                pl.msg.send(p, "rtp.iptal");
                p.playSound(c, Sound.BLOCK_ANVIL_LAND, 0.6f, 1.4f);
                return;
            }
            tick[0]++;
            double t = tick[0] / 4.0;
            for (int i = 0; i < 12; i++) {
                double a = t * 0.9 + i * Math.PI / 6.0;
                double y = (tick[0] % 20) / 20.0 * 2.0;
                Location pt = c.clone().add(Math.cos(a) * 1.1, y, Math.sin(a) * 1.1);
                c.getWorld().spawnParticle(Particle.REVERSE_PORTAL, pt, 1, 0, 0, 0, 0);
                if (i % 3 == 0) c.getWorld().spawnParticle(Particle.END_ROD, pt, 1, 0, 0, 0, 0);
            }
            c.getWorld().spawnParticle(Particle.PORTAL, c.clone().add(0, 1, 0), 10, 0.4, 0.8, 0.4, 0.3);
            if (tick[0] % 4 != 0) return;
            int sec = left[0];
            p.showTitle(Title.title(Messages.c("&6&l" + sec), Messages.c(pl.msg.raw("rtp.baslik-alt")),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
            p.playSound(c, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.7f + 0.15f * (total - sec));
            left[0]--;
            if (left[0] <= 0) finishing[0] = true;
        }, 5L, 5L);
        running.put(p.getUniqueId(), task);
    }

    /** Kasaba spawn'ina isinlanma: geri sayim, hareket edersen iptal. */
    void homeTeleport(Player p, Location dest) {
        timedTeleport(p, dest, "spawn.basliyor", "spawn.isinlandi", Math.max(1, pl.getConfig().getInt("kasaba.isinlanma-saniye", 5)),
                pl.getConfig().getLong("kasaba.isinlanma-bekleme-saniye", 30), lastHome);
    }

    private final Map<UUID, Long> lastWar = new HashMap<>();
    private final Map<UUID, Long> lastTpa = new HashMap<>();

    /** /tpa ve /tpahere: efektli geri sayim, hareket edersen iptal. */
    void tpaTeleport(Player p, Location dest) {
        timedTeleport(p, dest, "tpa.basliyor", "tpa.isinlandi", Math.max(1, pl.getConfig().getInt("tpa.bekleme-saniye", 5)), 0, lastTpa);
    }

    /** Savas cephesine isinlanma (geri sayim, hareket edersen iptal). */
    void warTeleport(Player p, Location dest) {
        timedTeleport(p, dest, "savas.isinlan-basliyor", "savas.isinlandi", Math.max(1, pl.getConfig().getInt("savas.isinlanma-saniye", 5)), 0, lastWar);
    }

    /** /spawn: lobby dunyasina isinlanma. */
    void lobbyTeleport(Player p, Location dest) {
        timedTeleport(p, dest, "lobi.basliyor", "lobi.isinlandi", Math.max(1, pl.getConfig().getInt("spawn.geri-sayim", 5)), 0, lastLobby);
    }

    private void timedTeleport(Player p, Location dest, String startKey, String doneKey, int total, long cdSec, Map<UUID, Long> cdMap) {
        if (running.containsKey(p.getUniqueId())) { pl.msg.send(p, "rtp.zaten"); return; }
        long cd = cdSec * 1000L;
        Long last = cdMap.get(p.getUniqueId());
        if (cd > 0 && last != null && !p.hasPermission("yeditilowny.bypass") && System.currentTimeMillis() - last < cd) {
            pl.msg.send(p, "rtp.bekleme", "saniye", String.valueOf((cd - (System.currentTimeMillis() - last) + 999) / 1000));
            return;
        }
        final Location from = p.getLocation().clone();
        final boolean moveCancel = pl.getConfig().getBoolean("spawn.hareket-iptal", true);
        pl.msg.send(p, startKey, "saniye", String.valueOf(total));
        final int[] left = {total};
        final int[] tick = {0};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!p.isOnline()) { cancel(p.getUniqueId()); return; }
            Location c = p.getLocation();
            boolean moved = !c.getWorld().equals(from.getWorld())
                    || Math.abs(c.getX() - from.getX()) > 0.35 || Math.abs(c.getZ() - from.getZ()) > 0.35 || Math.abs(c.getY() - from.getY()) > 0.8;
            if (moved && moveCancel) {
                cancel(p.getUniqueId());
                p.sendActionBar(Messages.c(pl.msg.raw("rtp.iptal-aksiyon")));
                pl.msg.send(p, "rtp.iptal");
                p.playSound(c, Sound.BLOCK_ANVIL_LAND, 0.6f, 1.4f);
                return;
            }
            tick[0]++;
            double t = tick[0] / 4.0;
            for (int i = 0; i < 8; i++) {
                double a = t * 0.9 + i * Math.PI / 4.0;
                c.getWorld().spawnParticle(Particle.END_ROD, c.clone().add(Math.cos(a) * 1.0, (tick[0] % 20) / 10.0, Math.sin(a) * 1.0), 1, 0, 0, 0, 0);
            }
            if (tick[0] % 4 != 0) return;
            p.sendActionBar(Messages.c("&6&l" + left[0]));
            p.playSound(c, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.8f + 0.1f * (total - left[0]));
            if (--left[0] > 0) return;
            cancel(p.getUniqueId());
            cdMap.put(p.getUniqueId(), System.currentTimeMillis());
            c.getWorld().spawnParticle(Particle.PORTAL, c.clone().add(0, 1, 0), 60, 0.5, 1, 0.5, 0.6);
            p.playSound(c, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            p.teleportAsync(dest).thenAccept(ok -> Bukkit.getScheduler().runTask(pl, () -> {
                if (!ok || !p.isOnline()) return;
                dest.getWorld().spawnParticle(Particle.REVERSE_PORTAL, dest.clone().add(0, 1, 0), 60, 0.5, 1, 0.5, 0.5);
                p.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.2f);
                dest.getWorld().spawnParticle(Particle.END_ROD, dest.clone().add(0, 1, 0), 25, 0.5, 1, 0.5, 0.1);
                pl.msg.send(p, doneKey);
            }));
        }, 5L, 5L);
        running.put(p.getUniqueId(), task);
    }

    private void teleport(Player p, Location c, Location dest, long cost) {
        if (cost > 0 && !pl.eco.take(pl.towns.res(p), cost)) { pl.msg.send(p, "ekonomi.yetersiz", "miktar", pl.eco.fmt(cost)); return; }
        lastUse.put(p.getUniqueId(), System.currentTimeMillis());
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
    }

    /** 4 arama zinciri paralel calisir; ilk guvenli yer kazanir, hepsi basarisiz olursa null doner. */
    private void startSearch(World w, Consumer<Location> done) {
        final int n = 4;
        final int[] failed = {0};
        final boolean[] fin = {false};
        for (int i = 0; i < n; i++) {
            findSpot(w, 0, loc -> {
                if (fin[0]) return;
                if (loc != null) { fin[0] = true; done.accept(loc); }
                else if (++failed[0] >= n) {
                    fin[0] = true;
                    pl.getLogger().warning("RTP: " + w.getName() + " dunyasinda guvenli yer bulunamadi (80 deneme).");
                    done.accept(null);
                }
            });
        }
    }

    private void cancel(UUID id) {
        BukkitTask t = running.remove(id);
        if (t != null) t.cancel();
    }

    /** Guvenli bir yer bulur (sinirli sayida deneme). Chunk'lar asenkron yuklenir, callback ana thread'dedir. */
    private void findSpot(World w, int attempt, Consumer<Location> done) {
        var cfg = pl.getConfig();
        if (attempt >= 20) { done.accept(null); return; }
        // rtp.yaricap: 10000 = 20.000 x 20.000 blokluk kare alan (merkez etrafinda)
        int half = Math.max(100, cfg.getInt("rtp.yaricap", 10000));
        int minD = Math.max(0, cfg.getInt("rtp.min-uzaklik", 200));
        double wb = w.getWorldBorder().getSize() / 2.0 - 16;
        if (wb > 0 && half > wb) half = (int) wb;
        int cx0 = cfg.getInt("rtp.merkez-x", 0), cz0 = cfg.getInt("rtp.merkez-z", 0);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int x = cx0 + r.nextInt(-half, half + 1), z = cz0 + r.nextInt(-half, half + 1);
        if (Math.abs(x - cx0) < minD && Math.abs(z - cz0) < minD) { findSpot(w, attempt + 1, done); return; }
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

    /** config: rtp.yasakli-bloklar (Material adlari). */
    private Set<Material> bannedBlocks() {
        Set<Material> out = new java.util.HashSet<>(BAD);
        for (String n : pl.getConfig().getStringList("rtp.yasakli-bloklar")) {
            Material m = Material.getMaterial(n.toUpperCase(java.util.Locale.ROOT));
            if (m != null) out.add(m);
        }
        return out;
    }

    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (p.hasPlayedBefore() || !pl.getConfig().getBoolean("spawn.ilk-giris-lobi", true)) return;
        World w = Bukkit.getWorld(pl.getConfig().getString("spawn.dunya", "lobby"));
        if (w == null) return;
        Bukkit.getScheduler().runTask(pl, () -> { if (p.isOnline()) p.teleportAsync(w.getSpawnLocation().add(0.5, 0, 0.5)); });
    }

    private boolean safeToLand(World w, int x, int z) {
        int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (y <= w.getMinHeight() + 1) return false;
        Block ground = w.getBlockAt(x, y, z);
        Material gm = ground.getType();
        Set<Material> banned = bannedBlocks();
        if (!gm.isSolid() || banned.contains(gm) || ground.isLiquid()) return false;
        Block feet = w.getBlockAt(x, y + 1, z), head = w.getBlockAt(x, y + 2, z);
        if (!feet.isPassable() || !head.isPassable() || feet.isLiquid() || head.isLiquid()) return false;
        if (banned.contains(feet.getType()) || banned.contains(head.getType())) return false;
        // etrafta lav / su / ates var mi (1 blok yaricap, ayak seviyesi ve bir alti)
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            Material side = w.getBlockAt(x + dx, y + 1, z + dz).getType(), below = w.getBlockAt(x + dx, y, z + dz).getType();
            if (banned.contains(side) || banned.contains(below)) return false;
        }
        String biome = String.valueOf(w.getBiome(x, y, z)).toLowerCase();
        if (biome.contains("ocean") || biome.contains("river") && gm == Material.WATER) return false;
        // baskalarinin arazisine inme
        if (pl.getConfig().getBoolean("rtp.claim-disinda", true)) {
            int buf = pl.getConfig().getInt("rtp.claim-mesafe-chunk", 3);
            if (pl.towns.nearestForeign(null, w.getName(), x >> 4, z >> 4) <= buf) return false;
        }
        return true;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { cancel(e.getPlayer().getUniqueId()); }
}
