package net.yedili.towny;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * AFK bolgeleri: /afk wand, balta ile iki kose sec, /afk set [ad], /afk unset [ad].
 * Bolgede durdukca her dakika para + kasaba bankasi kazanilir (rutbe izinleriyle daha cok).
 * Ekonomi korumasi: sadece bolgede kesintisiz 60 sn, gunluk dakika siniri, sunucu tarafli sayac.
 */
final class AfkManager implements CommandExecutor, TabCompleter, Listener {
    private final YediliTowny pl;
    private final NamespacedKey wandKey;

    private static final class Zone {
        final String name, world;
        final int x1, y1, z1, x2, y2, z2;
        Zone(String name, String world, int ax, int ay, int az, int bx, int by, int bz) {
            this.name = name; this.world = world;
            x1 = Math.min(ax, bx); x2 = Math.max(ax, bx);
            y1 = Math.min(ay, by); y2 = Math.max(ay, by);
            z1 = Math.min(az, bz); z2 = Math.max(az, bz);
        }
        boolean contains(Location l) {
            if (l.getWorld() == null || !l.getWorld().getName().equals(world)) return false;
            int x = l.getBlockX(), y = l.getBlockY(), z = l.getBlockZ();
            return x >= x1 && x <= x2 && y >= y1 - 1 && y <= y2 + 1 && z >= z1 && z <= z2;
        }
    }

    private static final class Sel { Location a, b; }

    private static final class State { String zone; int secs; int ticks; }

    private final Map<String, Zone> zones = new LinkedHashMap<>();
    private final Map<UUID, Sel> sel = new HashMap<>();
    private final Map<UUID, State> st = new HashMap<>();

    /** dusukten yuksege */
    private static final String[] TIERS = {"vip", "vipplus", "mvip", "mvipplus", "yedilivip", "yedilivipplus"};

    AfkManager(YediliTowny pl) {
        this.pl = pl;
        this.wandKey = new NamespacedKey(pl, "afkwand");
        pl.db.query("SELECT name,world,x1,y1,z1,x2,y2,z2 FROM afk_zones", rs -> {
            Zone z = new Zone(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getInt(7), rs.getInt(8));
            zones.put(z.name.toLowerCase(Locale.ROOT), z);
        });
    }

    private void say(CommandSender s, String m) { s.sendMessage(Messages.c(pl.msg.prefix + m)); }

    private boolean enabled() { return pl.getConfig().getBoolean("afk.aktif", true); }

    // ------------------------------------------------------------------ komut
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("yeditilowny.admin")) { say(s, "&cBu komutu sadece yetkililer kullanabilir."); return true; }
        if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); return true; }
        String sub = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "wand" -> {
                ItemStack it = new ItemStack(Material.GOLDEN_AXE);
                ItemMeta m = it.getItemMeta();
                m.displayName(Messages.c("&d&l✦ AFK Seçici Balta").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
                m.lore(List.of(Messages.c("&7Sol tık: &f1. köşe").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false),
                        Messages.c("&7Sağ tık: &f2. köşe").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false),
                        Messages.c("&7Sonra: &e/afk set [ad]").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false)));
                m.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
                it.setItemMeta(m);
                p.getInventory().addItem(it);
                say(p, "&dSeçici balta verildi. &7Sol tık = 1. köşe, sağ tık = 2. köşe, sonra &e/afk set [ad]&7.");
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
            }
            case "set" -> {
                Sel c = sel.get(p.getUniqueId());
                if (c == null || c.a == null || c.b == null) { say(p, "&cÖnce baltayla iki köşeyi seç (&e/afk wand&c)."); return true; }
                if (!c.a.getWorld().equals(c.b.getWorld())) { say(p, "&cİki köşe aynı dünyada olmalı."); return true; }
                String name = a.length >= 2 ? a[1] : "afk" + (zones.size() + 1);
                String key = name.toLowerCase(Locale.ROOT);
                Zone z = new Zone(name, c.a.getWorld().getName(), c.a.getBlockX(), c.a.getBlockY(), c.a.getBlockZ(), c.b.getBlockX(), c.b.getBlockY(), c.b.getBlockZ());
                zones.put(key, z);
                pl.db.update("INSERT INTO afk_zones(name,world,x1,y1,z1,x2,y2,z2) VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(name) DO UPDATE SET world=excluded.world,x1=excluded.x1,y1=excluded.y1,z1=excluded.z1,x2=excluded.x2,y2=excluded.y2,z2=excluded.z2",
                        z.name, z.world, z.x1, z.y1, z.z1, z.x2, z.y2, z.z2);
                say(p, "&dAFK bölgesi oluşturuldu: &f" + z.name + " &8(" + (z.x2 - z.x1 + 1) + "x" + (z.y2 - z.y1 + 1) + "x" + (z.z2 - z.z1 + 1) + ")");
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 1f, 1f);
            }
            case "unset", "sil" -> {
                Zone z = null;
                if (a.length >= 2) z = zones.get(a[1].toLowerCase(Locale.ROOT));
                else for (Zone x : zones.values()) if (x.contains(p.getLocation())) { z = x; break; }
                if (z == null) { say(p, "&cBölge bulunamadı. &7Bölgenin içinde dur ya da &e/afk unset <ad>&7 yaz."); return true; }
                zones.remove(z.name.toLowerCase(Locale.ROOT));
                pl.db.update("DELETE FROM afk_zones WHERE name=?", z.name);
                sel.remove(p.getUniqueId());
                final String zn = z.name;
                st.values().removeIf(x -> zn.equals(x.zone));
                say(p, "&dAFK bölgesi kaldırıldı: &f" + z.name + " &7(yeniden seçmen gerekir)");
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1f, 1f);
            }
            case "liste", "list" -> {
                if (zones.isEmpty()) { say(p, "&7Hiç AFK bölgesi yok."); return true; }
                for (Zone z : zones.values()) say(p, "&f" + z.name + " &8- &7" + z.world + " (" + z.x1 + "," + z.y1 + "," + z.z1 + ") → (" + z.x2 + "," + z.y2 + "," + z.z2 + ")");
            }
            default -> say(p, "&7Kullanım: &e/afk wand &8| &e/afk set [ad] &8| &e/afk unset [ad] &8| &e/afk liste");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission("yeditilowny.admin")) return out;
        if (a.length == 1) { for (String x : List.of("wand", "set", "unset", "liste")) if (x.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(x); }
        else if (a.length == 2 && (a[0].equalsIgnoreCase("unset") || a[0].equalsIgnoreCase("sil"))) for (Zone z : zones.values()) out.add(z.name);
        return out;
    }

    // ------------------------------------------------------------------ secim
    private boolean isWand(ItemStack it) {
        return it != null && it.getType() == Material.GOLDEN_AXE && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null) return;
        Player p = e.getPlayer();
        if (!isWand(p.getInventory().getItemInMainHand())) return;
        if (!p.hasPermission("yeditilowny.admin")) return;
        e.setCancelled(true);
        Sel c = sel.computeIfAbsent(p.getUniqueId(), k -> new Sel());
        Location l = e.getClickedBlock().getLocation();
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) { c.a = l; say(p, "&d1. köşe: &f" + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ()); }
        else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) { c.b = l; say(p, "&d2. köşe: &f" + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ()); }
        else return;
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.5f);
        l.getWorld().spawnParticle(Particle.END_ROD, l.clone().add(0.5, 1.2, 0.5), 8, 0.2, 0.2, 0.2, 0.01);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { st.remove(e.getPlayer().getUniqueId()); sel.remove(e.getPlayer().getUniqueId()); }

    // ------------------------------------------------------------------ kazanc dongusu (saniyede bir)
    private Zone zoneAt(Location l) {
        for (Zone z : zones.values()) if (z.contains(l)) return z;
        return null;
    }

    private int[] rate(Player p) {
        long para = pl.getConfig().getLong("afk.dakika-para", 1), banka = pl.getConfig().getLong("afk.dakika-banka", 2);
        for (int i = TIERS.length - 1; i >= 0; i--) {
            if (p.hasPermission("yeditilowny.afk." + TIERS[i])) {
                String base = "afk.rutbeler." + TIERS[i];
                if (pl.getConfig().contains(base + ".para")) {
                    para = pl.getConfig().getLong(base + ".para", para);
                    banka = pl.getConfig().getLong(base + ".banka", banka);
                }
                break;
            }
        }
        return new int[]{(int) Math.max(0, Math.min(para, 1_000_000)), (int) Math.max(0, Math.min(banka, 1_000_000))};
    }

    void tick() {
        if (!enabled() || zones.isEmpty()) { st.clear(); return; }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) { st.remove(p.getUniqueId()); continue; }
            Zone z = zoneAt(p.getLocation());
            State s = st.get(p.getUniqueId());
            if (z == null) {
                if (s != null) { st.remove(p.getUniqueId()); p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, 0.6f, 1.2f); p.sendActionBar(Component.empty()); }
                continue;
            }
            if (s == null || !z.name.equals(s.zone)) {
                s = new State();
                s.zone = z.name;
                st.put(p.getUniqueId(), s);
                enter(p);
            }
            s.ticks++;
            s.secs++;
            Location c = p.getLocation();
            World w = c.getWorld();
            // amethyst temali parcaciklar
            if (s.ticks % 2 == 0) {
                double ang = s.ticks * 0.35;
                for (int i = 0; i < 3; i++) {
                    double a = ang + i * Math.PI * 2 / 3;
                    w.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * 0.9, 0.3 + (s.ticks % 10) * 0.18, Math.sin(a) * 0.9), 1, 0, 0, 0, 0,
                            new Particle.DustOptions(Color.fromRGB(155, 89, 182), 1.2f));
                }
                w.spawnParticle(Particle.END_ROD, c.clone().add(0, 1.6, 0), 1, 0.3, 0.2, 0.3, 0.01);
            }
            if (s.ticks % 5 == 0) p.playSound(c, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.35f, 0.8f + (s.ticks % 15) * 0.05f);
            int left = 60 - s.secs;
            int[] r = rate(p);
            p.sendActionBar(Messages.c("&d✦ &5AFK &d✦ &8| &f" + left + " sn sonra &a+" + r[0] + " " + pl.eco.unit() + " &8/ &6+" + r[1] + " Banka"));
            if (s.secs >= 60) { s.secs = 0; payout(p, r); }
        }
        st.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
    }

    private void enter(Player p) {
        p.showTitle(Title.title(Messages.c("&d&l✦ AFK BÖLGESİ ✦"), Messages.c("&5Burada beklerken her dakika kazanırsın"),
                Title.Times.times(Duration.ofMillis(400), Duration.ofSeconds(3), Duration.ofMillis(800))));
        Location c = p.getLocation();
        p.playSound(c, Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 1f, 1f);
        p.playSound(c, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
        p.playSound(c, Sound.BLOCK_BEACON_ACTIVATE, 0.4f, 1.8f);
        c.getWorld().spawnParticle(Particle.WITCH, c.clone().add(0, 1, 0), 40, 0.6, 0.9, 0.6, 0.05);
        c.getWorld().spawnParticle(Particle.END_ROD, c.clone().add(0, 1, 0), 30, 0.6, 0.9, 0.6, 0.05);
    }

    private void payout(Player p, int[] r) {
        // gunluk dakika siniri (ekonomiyi korur)
        long day = System.currentTimeMillis() / 86_400_000L;
        String kd = "afkgun:" + p.getUniqueId(), km = "afkdk:" + p.getUniqueId();
        long mins = pl.towns.stat(km, 0);
        if (pl.towns.stat(kd, 0) != day) { pl.towns.setStat(kd, day); mins = 0; }
        int cap = pl.getConfig().getInt("afk.gunluk-max-dakika", 600);
        if (cap > 0 && mins >= cap) {
            p.sendActionBar(Messages.c("&c✦ Günlük AFK kazanç sınırına ulaştın, yarın tekrar gel."));
            return;
        }
        pl.towns.setStat(km, mins + 1);
        Resident res = pl.towns.res(p);
        StringBuilder msg = new StringBuilder("&d✦ AFK kazancı: ");
        if (r[0] > 0) { pl.eco.add(res, r[0]); msg.append("&a+").append(r[0]).append(' ').append(pl.eco.unit()); }
        Town t = pl.towns.townOf(res);
        if (r[1] > 0 && t != null && !t.ruined) {
            t.bank += r[1];
            pl.towns.dirty(t);
            msg.append(" &8| &6+").append(r[1]).append(" Kasaba Bankası");
        }
        p.sendMessage(Messages.c(msg.toString()));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.4f);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8f, 1.3f);
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1.2, 0), 12, 0.4, 0.5, 0.4, 0);
    }
}
