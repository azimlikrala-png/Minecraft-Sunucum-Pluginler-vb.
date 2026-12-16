package net.yedili.towny;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import net.yedili.towny.Model.Claim;
import net.yedili.towny.Model.Nation;
import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Kendi canli haritamiz: dunyayi ust gorunumden karolara cizer, oyuncu/kasaba verisini Neon'a yazar.
 * Web sitesi (Vercel) bu verileri okuyup Leaflet ile gosterir. Ek TCP port gerekmez.
 */
final class WebMap {
    static final int TILE = 256;          // karo = 256x256 blok (seviye 0'da 1 piksel = 1 blok)
    static final int LEVELS = 4;          // seviye 1..4: 2,4,8,16 blok / piksel

    private final YediliTowny pl;
    private HikariDataSource ds;
    private boolean on;
    private final Map<String, String> worlds = new LinkedHashMap<>();   // dunya adi -> sekme etiketi
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "YediliTowny-WebMap");
        t.setDaemon(true);
        return t;
    });
    private final ArrayDeque<int[]> queue = new ArrayDeque<>();          // {dunyaIndex, tx, ty}
    private final List<String> queueWorlds = new ArrayList<>();
    private final Set<Long> dirty = new HashSet<>();                     // seviye-0 karo anahtarlari (dunya|tx|ty)
    private final Map<Long, String> dirtyWorld = new HashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger inFlight = new java.util.concurrent.atomic.AtomicInteger();
    private volatile String lastError = "-";
    private volatile long startedAt, lastPyramid;
    private volatile int saved;
    private final List<BukkitTask> tasks = new ArrayList<>();
    private volatile String status = "kapali";
    private volatile int total, done;

    WebMap(YediliTowny pl) { this.pl = pl; }

    boolean enabled() { return on; }
    String status() { return status + (total > 0 ? " (" + done + "/" + total + ")" : "") + " | kaydedilen karo: " + saved + " | aktif: " + inFlight.get() + " | chunksiz karo: " + cNoChunk + " | bos karo: " + cBlank + " | chunk hatasi: " + cSnapErr + " (" + firstSnapErr + ") | son hata: " + lastError; }

    void init() {
        if (!pl.getConfig().getBoolean("canli-harita.aktif", false)) {
            pl.getLogger().info("Canli harita (web) kapali. Acmak icin config.yml -> canli-harita.aktif: true");
            return;
        }
        String url = pl.getConfig().getString("canli-harita.jdbc-url", "");
        if (url == null || url.isBlank()) {
            pl.getLogger().warning("canli-harita.jdbc-url bos, canli harita acilmadi.");
            return;
        }
        try {
            HikariConfig hc = new HikariConfig();
            hc.setPoolName("YediliTowny-Harita");
            hc.setDriverClassName("org.postgresql.Driver");
            hc.setJdbcUrl(url);
            hc.setUsername(pl.getConfig().getString("canli-harita.kullanici", ""));
            hc.setPassword(pl.getConfig().getString("canli-harita.sifre", ""));
            hc.setMaximumPoolSize(2);
            hc.setMinimumIdle(0);
            hc.setConnectionTimeout(10000);
            hc.setIdleTimeout(60000);
            hc.setMaxLifetime(300000);
            ds = new HikariDataSource(hc);
            try (Connection c = ds.getConnection(); var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS tiles(world text NOT NULL, z int NOT NULL, x int NOT NULL, y int NOT NULL, png bytea NOT NULL, updated bigint NOT NULL, PRIMARY KEY(world,z,x,y))");
                st.execute("CREATE TABLE IF NOT EXISTS state(k text PRIMARY KEY, v text NOT NULL, updated bigint NOT NULL)");
            }
        } catch (Throwable t) {
            pl.getLogger().warning("Canli harita veritabanina baglanilamadi: " + t.getMessage());
            if (ds != null) ds.close();
            ds = null;
            return;
        }
        var sec = pl.getConfig().getConfigurationSection("canli-harita.dunyalar");
        if (sec != null) for (String k : sec.getKeys(false)) worlds.put(k, sec.getString(k, k));
        if (worlds.isEmpty()) worlds.put("earth", "Dünya");
        on = true;
        status = "bosta";

        var sch = pl.getServer().getScheduler();
        long pt = Math.max(20L, pl.getConfig().getLong("canli-harita.oyuncu-aralik-saniye", 3) * 20L);
        tasks.add(sch.runTaskTimer(pl, this::pushPlayers, 60L, pt));
        long tt = Math.max(200L, pl.getConfig().getLong("canli-harita.kasaba-aralik-saniye", 30) * 20L);
        tasks.add(sch.runTaskTimer(pl, this::pushTowns, 100L, tt));
        tasks.add(sch.runTaskTimer(pl, this::pump, 40L, 4L));
        long rt = Math.max(1L, pl.getConfig().getLong("canli-harita.yenileme-dakika", 5)) * 1200L;
        tasks.add(sch.runTaskTimer(pl, this::refreshAroundPlayers, rt, rt));
        pl.getLogger().info("Canli harita (web) acildi. Dunyalar: " + worlds.keySet());
    }

    void shutdown() {
        for (BukkitTask t : tasks) t.cancel();
        tasks.clear();
        io.shutdown();
        if (ds != null) { ds.close(); ds = null; }
        on = false;
    }

    // ------------------------------------------------------------------ durum verisi (oyuncular / kasabalar)
    private static String esc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 4);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                default -> { if (c >= 32) b.append(c); }
            }
        }
        return b.toString();
    }

    private void pushPlayers() {
        if (!on) return;
        StringBuilder b = new StringBuilder("{\"online\":");
        int n = 0;
        StringBuilder arr = new StringBuilder("[");
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() == GameMode.SPECTATOR || p.hasMetadata("vanished")) continue;
            if (!worlds.containsKey(p.getWorld().getName())) continue;
            Resident r = pl.towns.residents.get(p.getUniqueId());
            Town t = r == null || r.town == null ? null : pl.towns.towns.get(r.town);
            double hp = p.getHealth();
            var attr = p.getAttribute(Attribute.MAX_HEALTH);
            double max = attr == null ? 20 : attr.getValue();
            var ar = p.getAttribute(Attribute.ARMOR);
            if (n++ > 0) arr.append(',');
            var l = p.getLocation();
            arr.append("{\"n\":\"").append(esc(p.getName())).append("\",\"u\":\"").append(p.getUniqueId())
                    .append("\",\"w\":\"").append(esc(p.getWorld().getName())).append("\",\"x\":").append(l.getBlockX())
                    .append(",\"y\":").append(l.getBlockY()).append(",\"z\":").append(l.getBlockZ())
                    .append(",\"hp\":").append(Math.round(hp)).append(",\"mhp\":").append(Math.round(max))
                    .append(",\"ar\":").append(ar == null ? 0 : Math.round(ar.getValue()))
                    .append(",\"t\":\"").append(t == null ? "" : esc(t.name)).append("\",\"r\":\"")
                    .append(r == null || r.town == null ? "" : r.rank.name()).append("\"}");
        }
        arr.append(']');
        b.append(Bukkit.getOnlinePlayers().size()).append(",\"max\":").append(Bukkit.getMaxPlayers())
                .append(",\"time\":").append(System.currentTimeMillis()).append(",\"worlds\":[");
        int i = 0;
        for (var e : worlds.entrySet()) {
            if (i++ > 0) b.append(',');
            b.append("{\"id\":\"").append(esc(e.getKey())).append("\",\"label\":\"").append(esc(e.getValue())).append("\"}");
        }
        b.append("],\"p\":").append(arr).append('}');
        saveState("players", b.toString());
    }

    private void pushTowns() {
        if (!on) return;
        Map<String, Map<String, List<int[]>>> byTown = new HashMap<>();
        for (Claim c : pl.towns.claims.values()) {
            if (!worlds.containsKey(c.key.world())) continue;
            byTown.computeIfAbsent(c.town, k -> new HashMap<>()).computeIfAbsent(c.key.world(), k -> new ArrayList<>())
                    .add(new int[]{c.key.x(), c.key.z()});
        }
        StringBuilder b = new StringBuilder("{\"time\":").append(System.currentTimeMillis()).append(",\"t\":[");
        int i = 0;
        Map<String, Long> nationBank = new HashMap<>();
        Map<String, Integer> nationTowns = new HashMap<>();
        for (Town t : pl.towns.towns.values()) {
            Resident m = t.mayor == null ? null : pl.towns.residents.get(t.mayor);
            Nation na = t.nation == null ? null : pl.towns.nations.get(t.nation);
            if (na != null) {
                nationBank.merge(na.key, t.bank, Long::sum);
                nationTowns.merge(na.key, 1, Integer::sum);
            }
            var cw = byTown.get(t.key);
            int chunks = 0;
            if (cw != null) for (var l : cw.values()) chunks += l.size();
            if (i++ > 0) b.append(',');
            b.append("{\"k\":\"").append(esc(t.key)).append("\",\"n\":\"").append(esc(t.name)).append("\",\"m\":\"")
                    .append(m == null ? "" : esc(m.name)).append("\",\"na\":\"").append(na == null ? "" : esc(na.name))
                    .append("\",\"u\":").append(t.members.size()).append(",\"a\":").append(chunks).append(",\"b\":").append(t.bank)
                    .append(",\"h\":").append(t.ruined ? 1 : 0).append(",\"s\":").append(pl.wars.inWar(t.key) ? 1 : 0)
                    .append(",\"hw\":\"").append(esc(t.homeWorld)).append("\",\"hx\":").append(t.homeX * 16 + 8)
                    .append(",\"hz\":").append(t.homeZ * 16 + 8).append(",\"c\":{");
            if (cw != null) {
                int j = 0;
                for (var e : cw.entrySet()) {
                    if (j++ > 0) b.append(',');
                    b.append('"').append(esc(e.getKey())).append("\":[");
                    int q = 0;
                    for (int[] xz : e.getValue()) {
                        if (q++ > 0) b.append(',');
                        b.append('[').append(xz[0]).append(',').append(xz[1]).append(']');
                    }
                    b.append(']');
                }
            }
            b.append("}}");
        }
        b.append("],\"nations\":[");
        i = 0;
        for (Nation n : pl.towns.nations.values()) {
            Resident k = n.king == null ? null : pl.towns.residents.get(n.king);
            Town cap = n.capital == null ? null : pl.towns.towns.get(n.capital);
            if (i++ > 0) b.append(',');
            b.append("{\"k\":\"").append(esc(n.key)).append("\",\"n\":\"").append(esc(n.name)).append("\",\"l\":\"")
                    .append(k == null ? "" : esc(k.name)).append("\",\"c\":\"").append(cap == null ? "" : esc(cap.name))
                    .append("\",\"t\":").append(nationTowns.getOrDefault(n.key, 0)).append(",\"b\":").append(nationBank.getOrDefault(n.key, 0L)).append('}');
        }
        b.append("]}");
        saveState("towns", b.toString());
    }

    private void saveState(String key, String json) {
        io.execute(() -> {
            if (ds == null) return;
            try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO state(k,v,updated) VALUES(?,?,?) ON CONFLICT (k) DO UPDATE SET v=EXCLUDED.v, updated=EXCLUDED.updated")) {
                ps.setString(1, key);
                ps.setString(2, json);
                ps.setLong(3, System.currentTimeMillis());
                ps.executeUpdate();
            } catch (Exception e) {
                pl.getLogger().warning("Harita verisi yazilamadi (" + key + "): " + e.getMessage());
            }
        });
    }

    // ------------------------------------------------------------------ karo cizimi
    /** Dunyanin tamamini kuyruga ekler (yaricap blok). */
    int enqueueAll(String worldName, int radius) {
        World w = Bukkit.getWorld(worldName);
        if (w == null || !on) return -1;
        int wi = indexOfWorld(worldName);
        int r = Math.max(256, radius);
        int a = Math.floorDiv(-r, TILE), b = Math.floorDiv(r, TILE);
        int added = 0;
        File region = new File(w.getWorldFolder(), "region");
        for (int tx = a; tx <= b; tx++) {
            for (int ty = a; ty <= b; ty++) {
                // bolge dosyasi (512x512 blok) yoksa bu karoda uretilmis chunk yok
                int rx = Math.floorDiv(tx * TILE, 512), rz = Math.floorDiv(ty * TILE, 512);
                if (!new File(region, "r." + rx + "." + rz + ".mca").exists()) continue;
                queue.add(new int[]{wi, tx, ty});
                added++;
            }
        }
        if (total == 0 || done >= total) { total = 0; done = 0; saved = 0; startedAt = System.currentTimeMillis(); }
        total += added;
        status = "ciziyor";
        pl.getLogger().info("Harita: " + added + " karo siraya alindi (" + worldName + ").");
        return added;
    }

    private int indexOfWorld(String name) {
        int i = queueWorlds.indexOf(name);
        if (i < 0) { queueWorlds.add(name); i = queueWorlds.size() - 1; }
        return i;
    }

    private void refreshAroundPlayers() {
        if (!on) return;
        Set<Long> seen = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            String wn = p.getWorld().getName();
            if (!worlds.containsKey(wn)) continue;
            int tx = Math.floorDiv(p.getLocation().getBlockX(), TILE), ty = Math.floorDiv(p.getLocation().getBlockZ(), TILE);
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                long key = ((long) (tx + dx) << 32) ^ ((ty + dy) & 0xffffffffL) ^ ((long) wn.hashCode() << 8);
                if (seen.add(key)) queue.add(new int[]{indexOfWorld(wn), tx + dx, ty + dy});
            }
        }
        total += seen.size();
        if (!seen.isEmpty() && !status.equals("ciziyor")) { status = "ciziyor"; total = 0; done = 0; total += seen.size(); startedAt = System.currentTimeMillis(); } else total += 0;
    }

    /** Kuyruktan karolari isler (ayni anda en fazla "es-zamanli" tane). */
    private void pump() {
        if (!on) return;
        int max = Math.max(1, pl.getConfig().getInt("canli-harita.es-zamanli", 3));
        while (inFlight.get() < max) {
            int[] job = queue.poll();
            if (job == null) break;
            String wn = queueWorlds.get(job[0]);
            World w = Bukkit.getWorld(wn);
            if (w == null) { finished(); continue; }
            inFlight.incrementAndGet();
            try {
                renderTile(w, job[1], job[2]);
            } catch (Throwable t) {
                lastError = "karo baslatilamadi: " + t;
                pl.getLogger().warning("Harita " + lastError);
                inFlight.decrementAndGet();
                finished();
            }
        }
        long now = System.currentTimeMillis();
        if (queue.isEmpty() && inFlight.get() == 0) {
            if (status.startsWith("ciziyor")) {
                pl.getLogger().info("Harita: karolar bitti (" + saved + " kaydedildi). Yakinlastirma seviyeleri olusturuluyor...");
                status = "piramit";
                buildPyramid();
            }
        } else if (now - lastPyramid > 120_000L && !dirty.isEmpty()) {
            lastPyramid = now;
            buildPyramid();
        }
    }

    private void finished() {
        done++;
        if (done % 50 == 0) {
            pl.getLogger().info("Harita: " + done + "/" + total + " karo islendi, " + saved + " kaydedildi, bekleyen " + queue.size()
                    + ((System.currentTimeMillis() - startedAt) > 0 ? " (" + ((System.currentTimeMillis() - startedAt) / 1000) + " sn)" : ""));
        }
    }

    @SuppressWarnings("unchecked")
    private void renderTile(World w, int tx, int ty) { renderTile(w, tx, ty, null); }

    private final java.util.concurrent.atomic.AtomicInteger cNoChunk = new java.util.concurrent.atomic.AtomicInteger(),
            cBlank = new java.util.concurrent.atomic.AtomicInteger(), cSnapErr = new java.util.concurrent.atomic.AtomicInteger();
    private volatile String firstSnapErr = "-";

    /** /harita test: bulundugun karoyu cizer ve sonucu bildirir. */
    void testTile(org.bukkit.entity.Player p) {
        World w = p.getWorld();
        int tx = Math.floorDiv(p.getLocation().getBlockX(), TILE), ty = Math.floorDiv(p.getLocation().getBlockZ(), TILE);
        if (!on) { p.sendMessage("§cCanli harita kapali (config: canli-harita.aktif)."); return; }
        p.sendMessage("§7Test karosu cizilecek: " + w.getName() + " " + tx + "," + ty + " ...");
        inFlight.incrementAndGet();
        renderTile(w, tx, ty, msg -> Bukkit.getScheduler().runTask(pl, () -> p.sendMessage("§e[Harita testi] §f" + msg)));
    }

    private void renderTile(World w, int tx, int ty, java.util.function.Consumer<String> report) {
        int cx0 = tx * 16, cz0 = ty * 16;
        final String wn = w.getName();
        final int minY = w.getMinHeight();
        CompletableFuture<ChunkSnapshot>[] fs = new CompletableFuture[256];
        for (int i = 0; i < 256; i++) {
            int cx = cx0 + (i & 15), cz = cz0 + (i >> 4);
            fs[i] = w.getChunkAtAsync(cx, cz, false).thenApplyAsync(ch -> ch == null ? null : ch.getChunkSnapshot(true, false, false),
                            r -> Bukkit.getScheduler().runTask(pl, r))
                    .exceptionally(e -> {
                        cSnapErr.incrementAndGet();
                        if (firstSnapErr.equals("-")) { firstSnapErr = String.valueOf(e); pl.getLogger().warning("Harita: chunk okunamadi: " + e); }
                        return null;
                    });
        }
        CompletableFuture.allOf(fs).orTimeout(60, java.util.concurrent.TimeUnit.SECONDS).whenComplete((v, ex) -> {
            try {
                ChunkSnapshot[] snaps = new ChunkSnapshot[256];
                boolean any = false;
                for (int i = 0; i < 256; i++) {
                    snaps[i] = fs[i].isDone() ? fs[i].getNow(null) : null;
                    if (snaps[i] != null) any = true;
                }
                if (ex != null) { lastError = "chunk yukleme zaman asimi (" + tx + "," + ty + ")"; }
                if (!any) {
                    cNoChunk.incrementAndGet();
                    if (report != null) report.accept("Bu karoda yuklenebilen/uretilmis chunk yok (chunk dosyalari bulunamadi). Hata: " + firstSnapErr);
                    inFlight.decrementAndGet(); finished(); return;
                }
                io.execute(() -> {
                    try {
                        BufferedImage img = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
                        for (int i = 0; i < 256; i++) if (snaps[i] != null) paintChunk(img, snaps[i], (i & 15) * 16, (i >> 4) * 16, minY);
                        int px = 0;
                        for (int i = 0; i < TILE; i += 4) for (int j = 0; j < TILE; j += 4) if ((img.getRGB(i, j) >>> 24) != 0) px++;
                        boolean ok = saveTile(wn, 0, tx, ty, img);
                        if (report != null) {
                            int chunks = 0; for (ChunkSnapshot sn : snaps) if (sn != null) chunks++;
                            report.accept("chunk: " + chunks + "/256, dolu piksel (ornek): " + px + "/4096, veritabanina yazildi: " + ok
                                    + (ok ? "" : " (karo bos ya da DB kapali)") + " | son hata: " + lastError);
                        }
                        if (!ok) cBlank.incrementAndGet();
                        if (ok) {
                            saved++;
                            synchronized (dirty) {
                                long key = ((long) tx << 32) ^ (ty & 0xffffffffL);
                                dirty.add(key);
                                dirtyWorld.put(key, wn);
                            }
                        }
                    } catch (Throwable t) {
                        lastError = "karo cizilemedi " + tx + "," + ty + ": " + t;
                        pl.getLogger().warning("Harita " + lastError);
                    } finally {
                        inFlight.decrementAndGet();
                        finished();
                    }
                });
            } catch (Throwable t) {
                lastError = "karo hatasi " + tx + "," + ty + ": " + t;
                pl.getLogger().warning("Harita " + lastError);
                inFlight.decrementAndGet();
                finished();
            }
        });
    }

    private static int shade(int rgb, double f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * f));
        int b = Math.min(255, (int) ((rgb & 255) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void paintChunk(BufferedImage img, ChunkSnapshot s, int ox, int oy, int minY) {
        int[] hs = new int[256];
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) hs[z * 16 + x] = s.getHighestBlockYAt(x, z);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int y = hs[z * 16 + x];
                if (y < minY) continue;
                BlockData bd = s.getBlockData(x, y, z);
                if (bd.getMaterial().isAir()) continue;
                int rgb;
                if (bd.getMaterial() == Material.WATER || bd.getMaterial() == Material.BUBBLE_COLUMN || bd.getMaterial() == Material.KELP
                        || bd.getMaterial() == Material.KELP_PLANT || bd.getMaterial() == Material.SEAGRASS || bd.getMaterial() == Material.TALL_SEAGRASS) {
                    int depth = 0, yy = y;
                    while (yy > minY && depth < 40) {
                        Material m = s.getBlockData(x, yy, z).getMaterial();
                        if (m != Material.WATER && m != Material.BUBBLE_COLUMN && m != Material.KELP && m != Material.KELP_PLANT
                                && m != Material.SEAGRASS && m != Material.TALL_SEAGRASS) break;
                        depth++;
                        yy--;
                    }
                    Color bc = s.getBlockData(x, Math.max(minY, yy), z).getMapColor();
                    int floor = bc == null ? 0x3F76E4 : bc.asRGB();
                    double k = Math.min(1.0, depth / 14.0);
                    int fr = (int) (((floor >> 16) & 255) * (1 - k * 0.75) + 0x30 * k * 0.75);
                    int fg = (int) (((floor >> 8) & 255) * (1 - k * 0.75) + 0x5C * k * 0.75);
                    int fb = (int) ((floor & 255) * (1 - k * 0.75) + 0xD8 * k * 0.75);
                    rgb = 0xFF000000 | (fr << 16) | (fg << 8) | fb;
                    // su yuzeyini hafif mavi tonla karistir
                    rgb = shade(rgb, 0.92 + (depth % 2) * 0.04);
                } else {
                    Color c = bd.getMapColor();
                    if (c == null) continue;
                    int yn = z > 0 ? hs[(z - 1) * 16 + x] : y;
                    double f = y > yn ? 1.12 : (y < yn ? 0.86 : 1.0);
                    rgb = shade(c.asRGB(), f);
                }
                img.setRGB(ox + x, oy + z, rgb);
            }
        }
    }

    private boolean saveTile(String world, int z, int x, int y, BufferedImage img) throws Exception {
        boolean empty = true;
        outer:
        for (int i = 0; i < TILE; i += 2) for (int j = 0; j < TILE; j += 2) if ((img.getRGB(i, j) >>> 24) != 0) { empty = false; break outer; }
        if (empty) return false;
        ByteArrayOutputStream bo = new ByteArrayOutputStream(32768);
        ImageIO.write(img, "png", bo);
        if (ds == null) return false;
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO tiles(world,z,x,y,png,updated) VALUES(?,?,?,?,?,?) ON CONFLICT (world,z,x,y) DO UPDATE SET png=EXCLUDED.png, updated=EXCLUDED.updated")) {
            ps.setString(1, world);
            ps.setInt(2, z);
            ps.setInt(3, x);
            ps.setInt(4, y);
            ps.setBytes(5, bo.toByteArray());
            ps.setLong(6, System.currentTimeMillis());
            ps.executeUpdate();
        }
        return true;
    }

    // ------------------------------------------------------------------ yakinlastirma piramidi (seviye 1..4)
    private void buildPyramid() {
        Map<String, Set<Long>> cur = new HashMap<>();
        synchronized (dirty) {
            for (long k : dirty) cur.computeIfAbsent(dirtyWorld.get(k), x -> new HashSet<>()).add(k);
            dirty.clear();
            dirtyWorld.clear();
        }
        io.execute(() -> {
            try {
                for (var e : cur.entrySet()) {
                    Set<long[]> level = new HashSet<>();
                    Set<Long> seen = new HashSet<>();
                    for (long k : e.getValue()) { int x = (int) (k >> 32), y = (int) k; if (seen.add(k)) level.add(new long[]{x, y}); }
                    for (int z = 1; z <= LEVELS; z++) {
                        Set<Long> parents = new HashSet<>();
                        List<long[]> next = new ArrayList<>();
                        for (long[] t : level) {
                            int px = Math.floorDiv((int) t[0], 2), py = Math.floorDiv((int) t[1], 2);
                            long key = ((long) px << 32) ^ (py & 0xffffffffL);
                            if (parents.add(key)) next.add(new long[]{px, py});
                        }
                        for (long[] p : next) buildParent(e.getKey(), z, (int) p[0], (int) p[1]);
                        level = new HashSet<>(next);
                    }
                }
            } catch (Throwable t) {
                pl.getLogger().warning("Harita piramidi hatasi: " + t);
            } finally {
                if (status.equals("piramit")) { status = "bosta"; pl.getLogger().info("Harita: yakinlastirma seviyeleri hazir."); }
            }
        });
    }

    private void buildParent(String world, int z, int px, int py) throws Exception {
        BufferedImage out = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
        boolean any = false;
        if (ds == null) return;
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT x,y,png FROM tiles WHERE world=? AND z=? AND x BETWEEN ? AND ? AND y BETWEEN ? AND ?")) {
            ps.setString(1, world);
            ps.setInt(2, z - 1);
            ps.setInt(3, px * 2);
            ps.setInt(4, px * 2 + 1);
            ps.setInt(5, py * 2);
            ps.setInt(6, py * 2 + 1);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BufferedImage ch = ImageIO.read(new ByteArrayInputStream(rs.getBytes(3)));
                    if (ch == null) continue;
                    int qx = (rs.getInt(1) - px * 2) * 128, qy = (rs.getInt(2) - py * 2) * 128;
                    for (int i = 0; i < 128; i++) for (int j = 0; j < 128; j++) {
                        int a = 0, r = 0, g = 0, b = 0;
                        for (int di = 0; di < 2; di++) for (int dj = 0; dj < 2; dj++) {
                            int p = ch.getRGB(i * 2 + di, j * 2 + dj);
                            int pa = p >>> 24;
                            if (pa == 0) continue;
                            a += pa; r += ((p >> 16) & 255); g += ((p >> 8) & 255); b += (p & 255);
                        }
                        int n = 0;
                        for (int di = 0; di < 2; di++) for (int dj = 0; dj < 2; dj++) if ((ch.getRGB(i * 2 + di, j * 2 + dj) >>> 24) != 0) n++;
                        if (n == 0) continue;
                        out.setRGB(qx + i, qy + j, 0xFF000000 | ((r / n) << 16) | ((g / n) << 8) | (b / n));
                        any = true;
                    }
                }
            }
        }
        if (any) saveTile(world, z, px, py, out);
    }
}
