package net.yedili.towny;

import net.yedili.towny.Model.Resident;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Meslek sistemi (Madenci, Ciftci, Oduncu, Avci) ve Tuccar Pazari (/sat). */
final class JobAndShopManager implements Listener {
    static final List<String> JOBS = List.of("MADENCI", "CIFTCI", "ODUNCU", "AVCI");

    private final YediliTowny pl;
    final Map<Material, Long> prices = new LinkedHashMap<>();
    private final Set<Long> placed = new LinkedHashSet<>();

    JobAndShopManager(YediliTowny pl) {
        this.pl = pl;
        reload();
    }

    void reload() {
        prices.clear();
        ConfigurationSection s = pl.getConfig().getConfigurationSection("sat.fiyatlar");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            Material m = Material.matchMaterial(k);
            if (m != null && s.getLong(k) > 0) prices.put(m, s.getLong(k));
            else pl.getLogger().warning("sat.fiyatlar: gecersiz malzeme/fiyat: " + k);
        }
    }

    String jobName(String job) { return job == null ? pl.msg.raw("meslek.yok") : pl.msg.raw("meslek.ad." + job.toLowerCase(Locale.ROOT)); }

    boolean setJob(Player p, String job) {
        Resident r = pl.towns.res(p);
        if (job == null) {
            r.job = null;
            pl.towns.dirty(r);
            pl.msg.send(p, "meslek.birakildi");
            return true;
        }
        if (job.equals(r.job)) { pl.msg.send(p, "meslek.zaten", "meslek", jobName(job)); return false; }
        long cd = pl.getConfig().getLong("meslek.degistirme-bekleme-saat", 1) * 3600_000L;
        if (r.job != null && System.currentTimeMillis() - r.jobChanged < cd) {
            long left = (cd - (System.currentTimeMillis() - r.jobChanged) + 59_999) / 60_000;
            pl.msg.send(p, "meslek.bekleme", "dakika", String.valueOf(left));
            return false;
        }
        r.job = job;
        r.jobChanged = System.currentTimeMillis();
        pl.towns.dirty(r);
        pl.msg.send(p, "meslek.secildi", "meslek", jobName(job));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        return true;
    }

    // ------------------------------------------------------------------ oduller
    private long blockKey(Block b) { return b.getBlockKey() * 31L + b.getWorld().getName().hashCode(); }

    private void pay(Player p, Resident r, long amount) {
        if (amount <= 0) return;
        pl.eco.add(r, amount);
        p.sendActionBar(Messages.c(pl.msg.raw("meslek.kazandin", "miktar", pl.eco.fmt(amount), "meslek", jobName(r.job))));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        placed.add(blockKey(e.getBlockPlaced()));
        if (placed.size() > 30000) {
            Iterator<Long> it = placed.iterator();
            for (int i = 0; i < 5000 && it.hasNext(); i++) { it.next(); it.remove(); }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Resident r = pl.towns.residents.get(p.getUniqueId());
        if (r == null || r.job == null) return;
        Block b = e.getBlock();
        if (placed.remove(blockKey(b))) return;
        Material m = b.getType();
        ConfigurationSection s = pl.getConfig().getConfigurationSection("meslek." + r.job.toLowerCase(Locale.ROOT) + ".oduller");
        if (s == null) return;
        long amount = 0;
        switch (r.job) {
            case "MADENCI" -> {
                String n = m.name();
                if (!s.contains(n) && n.startsWith("DEEPSLATE_")) n = n.substring(10);
                amount = s.getLong(n, 0);
            }
            case "CIFTCI" -> {
                if (b.getBlockData() instanceof Ageable a && a.getAge() < a.getMaximumAge()) return;
                amount = s.getLong(m.name(), 0);
            }
            case "ODUNCU" -> { if (Tag.LOGS.isTagged(m)) amount = s.getLong("LOG", 1); }
            default -> { }
        }
        pay(p, r, amount);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent e) {
        LivingEntity v = e.getEntity();
        Player p = v.getKiller();
        if (p == null || v instanceof Player || v instanceof org.bukkit.entity.ArmorStand) return;
        Resident r = pl.towns.residents.get(p.getUniqueId());
        if (r == null || !"AVCI".equals(r.job)) return;
        ConfigurationSection s = pl.getConfig().getConfigurationSection("meslek.avci.oduller");
        if (s == null) return;
        long amount = s.contains(v.getType().name()) ? s.getLong(v.getType().name()) : s.getLong("DEFAULT", 1);
        pay(p, r, amount);
    }

    // ------------------------------------------------------------------ pazar
    long count(Player p, Material m) {
        long n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.getType() == m) n += it.getAmount();
        return n;
    }

    /** Tek malzemeyi tamamen satar. Dondurur: kazanilan para. */
    long sellMaterial(Player p, Material m) {
        Long price = prices.get(m);
        if (price == null) return 0;
        ItemStack[] inv = p.getInventory().getStorageContents();
        long n = 0;
        for (int i = 0; i < inv.length; i++) {
            ItemStack it = inv[i];
            if (it != null && it.getType() == m && !it.hasItemMeta()) { n += it.getAmount(); inv[i] = null; }
        }
        if (n <= 0) return 0;
        p.getInventory().setStorageContents(inv);
        long pay = n * price;
        pl.eco.add(pl.towns.res(p), pay);
        return pay;
    }

    void sellOne(Player p, Material m) {
        long pay = sellMaterial(p, m);
        if (pay <= 0) { pl.msg.send(p, "pazar.yok"); return; }
        pl.msg.send(p, "pazar.satildi", "miktar", pl.eco.fmt(pay));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

    void sellEverything(Player p) {
        long total = 0;
        for (Material m : prices.keySet()) total += sellMaterial(p, m);
        if (total <= 0) { pl.msg.send(p, "pazar.yok"); return; }
        pl.msg.send(p, "pazar.satildi", "miktar", pl.eco.fmt(total));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

}
