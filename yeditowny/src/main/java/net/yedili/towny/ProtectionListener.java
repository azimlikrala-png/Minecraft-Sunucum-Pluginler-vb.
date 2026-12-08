package net.yedili.towny;

import net.yedili.towny.Model.Claim;
import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Kasaba korumasi, sinir radari (yabanci uyarisi, ActionBar) ve parcacik sinir gosterimi. */
final class ProtectionListener implements Listener {
    private static final Set<String> USE_BLOCKS = Set.of("CHEST", "TRAPPED_CHEST", "BARREL", "FURNACE", "BLAST_FURNACE", "SMOKER",
            "HOPPER", "DROPPER", "DISPENSER", "BREWING_STAND", "LEVER", "COMPARATOR", "REPEATER", "LECTERN", "JUKEBOX",
            "CHISELED_BOOKSHELF", "CRAFTER", "DECORATED_POT", "ENCHANTING_TABLE", "BEACON", "NOTE_BLOCK", "CAKE", "FLOWER_POT");

    private final YediliTowny pl;
    private final Map<UUID, String> lastTown = new HashMap<>();
    private final Map<String, Long> alarmCd = new HashMap<>();

    ProtectionListener(YediliTowny pl) { this.pl = pl; }

    // ------------------------------------------------------------------ kurallar
    /** Oyuncu bu konumda verilen izinle (Model.P_*) islem yapabilir mi? */
    boolean canDo(Player p, Location l, int bit) {
        if (p.hasPermission("yeditilowny.bypass")) return true;
        Claim c = pl.towns.claimAt(l);
        if (c == null) return true;
        Town t = pl.towns.towns.get(c.town);
        if (t == null || t.ruined) return true;
        Resident r = pl.towns.residents.get(p.getUniqueId());
        if (r != null && t.key.equals(r.town)) {
            if (c.owner == null) return pl.towns.hasPerm(t, r, bit);
            if (c.owner.equals(r.id)) return true;                       // kendi arsasi
            return pl.towns.isStaff(r) && pl.towns.hasPerm(t, r, bit);   // baskasinin arsasi: sadece yetkililer
        }
        return r != null && r.town != null && pl.getConfig().getBoolean("savas.blok-etkilesimi", true) && pl.wars.areAtWar(r.town, t.key);
    }

    boolean canBuild(Player p, Location l) { return canDo(p, l, Model.P_KIR | Model.P_KOY); }

    private void deny(Player p, Location l) {
        Town t = pl.towns.townAt(l);
        Resident r = pl.towns.residents.get(p.getUniqueId());
        boolean own = t != null && r != null && t.key.equals(r.town);
        p.sendActionBar(Messages.c(pl.msg.raw(own ? "koruma.izin-yok" : "koruma.yasak", "kasaba", t == null ? "" : t.name)));
    }

    private boolean guard(Player p, Location l, int bit) {
        if (canDo(p, l, bit)) return false;
        deny(p, l);
        return true;
    }

    private boolean pvpAllowed(Player a, Player v) {
        if (a.equals(v)) return true;
        Resident ra = pl.towns.residents.get(a.getUniqueId()), rv = pl.towns.residents.get(v.getUniqueId());
        // savas sirasinda ayni kasaba (veya ayni ulus) uyeleri birbirine hasar vermez
        if (ra != null && rv != null && ra.town != null && rv.town != null && pl.getConfig().getBoolean("savas.dost-ates-engel", true)) {
            Town ta = pl.towns.towns.get(ra.town), tv = pl.towns.towns.get(rv.town);
            boolean sameTown = ra.town.equals(rv.town);
            boolean sameNation = ta != null && tv != null && ta.nation != null && ta.nation.equals(tv.nation);
            if ((sameTown && pl.wars.inWar(ra.town)) || (sameNation && (pl.wars.inWar(ra.town) || pl.wars.inWar(rv.town)))) return false;
        }
        boolean war = ra != null && rv != null && ra.town != null && rv.town != null && pl.wars.areAtWar(ra.town, rv.town);
        if (war) return true;
        for (Location l : new Location[]{a.getLocation(), v.getLocation()}) {
            Town t = pl.towns.townAt(l);
            if (t != null && !t.ruined) return false;
        }
        return true;
    }

    private boolean explosionProtected(Location l) {
        Town t = pl.towns.townAt(l);
        if (t == null || t.ruined) return false;
        return !(pl.getConfig().getBoolean("savas.savasta-patlama", true) && pl.wars.inWar(t.key));
    }

    /** Patlama blok kirabilir mi? Sadece savastaki veya harabe kasabalarin arazisinde. Vahsi dogada ve normal kasabalarda hayir. */
    private boolean explosionMayBreak(Location l) {
        Town t = pl.towns.townAt(l);
        if (t == null) return false;
        if (t.ruined) return pl.getConfig().getBoolean("patlama.harabe-kasaba", true);
        return pl.getConfig().getBoolean("savas.savasta-patlama", true) && pl.wars.inWar(t.key);
    }

    // ------------------------------------------------------------------ olaylar
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { if (guard(e.getPlayer(), e.getBlock().getLocation(), Model.P_KIR)) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { if (guard(e.getPlayer(), e.getBlock().getLocation(), Model.P_KOY)) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) { if (guard(e.getPlayer(), e.getBlock().getLocation(), Model.P_KOY)) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) { if (guard(e.getPlayer(), e.getBlock().getLocation(), Model.P_KIR)) e.setCancelled(true); }

    /** Sandik, varil, shulker, ocak, huni vb. (Ender sandigi kisiseldir, serbest). */
    static boolean isContainer(Material m) {
        String n = m.name();
        if (n.equals("ENDER_CHEST") || n.contains("CHESTPLATE")) return false;
        return n.contains("CHEST") || n.contains("BARREL") || n.contains("SHULKER_BOX") || n.contains("FURNACE") || n.equals("SMOKER")
                || n.equals("HOPPER") || n.equals("DROPPER") || n.equals("DISPENSER") || n.equals("BREWING_STAND") || n.equals("LECTERN")
                || n.equals("CRAFTER") || n.equals("DECORATED_POT") || n.equals("CHISELED_BOOKSHELF") || n.equals("JUKEBOX");
    }

    private boolean isUseBlock(Material m) {
        return USE_BLOCKS.contains(m.name()) || Tag.DOORS.isTagged(m) || Tag.TRAPDOORS.isTagged(m) || Tag.FENCE_GATES.isTagged(m)
                || Tag.BUTTONS.isTagged(m) || Tag.SHULKER_BOXES.isTagged(m) || Tag.ANVIL.isTagged(m);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        if (e.getAction() == Action.PHYSICAL) {
            if (b.getType() == Material.FARMLAND && !canDo(e.getPlayer(), b.getLocation(), Model.P_KIR)) e.setCancelled(true);
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || !pl.getConfig().getBoolean("koruma.kullanim-engelle", true)) return;
        boolean container = isContainer(b.getType());
        if (!container && !isUseBlock(b.getType())) return;
        if (guard(e.getPlayer(), b.getLocation(), container ? Model.P_SANDIK : Model.P_KULLAN)) {
            e.setUseInteractedBlock(Event.Result.DENY);
            e.setCancelled(true);
        }
    }

    private boolean protectedEntity(Entity en) {
        return en instanceof Hanging || en instanceof ArmorStand || en instanceof Vehicle
                || en instanceof org.bukkit.entity.Animals || en instanceof org.bukkit.entity.AbstractVillager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (protectedEntity(e.getRightClicked()) && guard(e.getPlayer(), e.getRightClicked().getLocation(), Model.P_VARLIK)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (guard(e.getPlayer(), e.getRightClicked().getLocation(), Model.P_VARLIK)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Entity d = e.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Entity s) d = s;
        if (!(d instanceof Player a)) return;
        if (e.getEntity() instanceof Player v) {
            if (!pvpAllowed(a, v)) {
                e.setCancelled(true);
                a.sendActionBar(Messages.c(pl.msg.raw("koruma.pvp-kapali")));
            }
        } else if (protectedEntity(e.getEntity()) && guard(a, e.getEntity().getLocation(), Model.P_VARLIK)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (!pl.getConfig().getBoolean("patlama.blok-hasari-engelle", true)) return;
        e.blockList().removeIf(b -> !explosionMayBreak(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!pl.getConfig().getBoolean("patlama.blok-hasari-engelle", true)) return;
        e.blockList().removeIf(b -> !explosionMayBreak(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (pl.getConfig().getBoolean("koruma.ates-koru", true) && explosionProtected(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (!pl.getConfig().getBoolean("koruma.ates-koru", true)) return;
        if (e.getPlayer() != null) {
            if (guard(e.getPlayer(), e.getBlock().getLocation(), Model.P_KOY)) e.setCancelled(true);
        } else if (explosionProtected(e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent e) {
        Entity en = e.getEntity();
        if (en instanceof Player || en instanceof FallingBlock) return;
        if (explosionProtected(e.getBlock().getLocation())) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ radar
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        pl.towns.res(e.getPlayer());
        lastTown.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        lastTown.remove(id);
        alarmCd.keySet().removeIf(k -> k.startsWith(id.toString()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location f = e.getFrom(), t = e.getTo();
        if (t == null) return;
        if (f.getWorld() == t.getWorld() && (f.getBlockX() >> 4) == (t.getBlockX() >> 4) && (f.getBlockZ() >> 4) == (t.getBlockZ() >> 4)
                && lastTown.containsKey(e.getPlayer().getUniqueId())) return;
        enter(e.getPlayer(), t);
    }

    private void enter(Player p, Location to) {
        Claim c = pl.towns.claimAt(to);
        Town town = c == null ? null : pl.towns.towns.get(c.town);
        String cur = town == null ? "" : town.key;
        String prev = lastTown.put(p.getUniqueId(), cur);
        if (Objects.equals(prev, cur)) return;
        if (town != null) {
            Model.Nation n = pl.towns.nationOf(town);
            p.sendActionBar(Messages.c(pl.msg.raw("sinir.giris", "kasaba", town.name,
                    "ulus", n == null ? pl.msg.raw("ulus.yok") : n.name, "durum", pl.towns.status(town))));
            Resident r = pl.towns.res(p);
            if (town.alarm && !town.ruined && !town.key.equals(r.town) && !p.hasPermission("yeditilowny.bypass")) {
                String key = p.getUniqueId() + ":" + town.key;
                long now = System.currentTimeMillis();
                Long last = alarmCd.get(key);
                if (last == null || now - last >= pl.getConfig().getLong("sinir.alarm-bekleme-saniye", 30) * 1000L) {
                    alarmCd.put(key, now);
                    for (Player m : pl.towns.online(town)) pl.msg.send(m, "sinir.yabanci", "oyuncu", p.getName());
                }
            }
        } else if (prev != null && !prev.isEmpty()) {
            p.sendActionBar(Messages.c(pl.msg.raw("sinir.vahsi")));
        }
    }

    // ------------------------------------------------------------------ parcacik sinir gosterimi (/town sinir)
    void borderTick() {
        for (Player p : pl.getServer().getOnlinePlayers()) {
            Resident r = pl.towns.residents.get(p.getUniqueId());
            if (r != null && r.border) drawBorder(p, r);
        }
    }

    private void drawBorder(Player p, Resident r) {
        Location l = p.getLocation();
        String w = l.getWorld().getName();
        int cx = l.getBlockX() >> 4, cz = l.getBlockZ() >> 4;
        Claim here = pl.towns.claims.get(new Model.ChunkKey(w, cx, cz));
        String ht = here == null ? null : here.town;
        Color col = here == null ? Color.fromRGB(255, 170, 0) : (ht.equals(r.town) ? Color.fromRGB(80, 255, 80) : Color.fromRGB(255, 60, 60));
        Particle.DustOptions dust = new Particle.DustOptions(col, 1.3f);
        int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] d : dirs) {
            Claim nb = pl.towns.claims.get(new Model.ChunkKey(w, cx + d[0], cz + d[1]));
            if (Objects.equals(nb == null ? null : nb.town, ht)) continue;
            for (int i = 0; i <= 16; i += 2) {
                double x, z;
                if (d[0] != 0) { x = d[0] < 0 ? cx * 16 : cx * 16 + 16; z = cz * 16 + i; }
                else { z = d[1] < 0 ? cz * 16 : cz * 16 + 16; x = cx * 16 + i; }
                for (double o = 0.2; o < 3; o += 1.0) p.spawnParticle(Particle.DUST, x, l.getY() + o, z, 1, 0, 0, 0, 0, dust);
            }
        }
    }
}
