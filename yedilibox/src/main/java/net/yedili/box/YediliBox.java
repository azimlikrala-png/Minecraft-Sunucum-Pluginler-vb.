package net.yedili.box;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class YediliBox extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private NamespacedKey xpKey, projKey;
    private final Map<String, Long> cd = new HashMap<>();
    private final Map<UUID, Long> frozen = new HashMap<>();
    private final Random rnd = new Random();
    private Set<String> offRegions = new HashSet<>(), offWorlds = new HashSet<>();
    private int[] lv = {0};
    private String prefix = "";
    private String packSha1 = "";
    private UUID packId = UUID.randomUUID();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        xpKey = new NamespacedKey(this, "xp");
        projKey = new NamespacedKey(this, "proj");
        loadAll();
        Bukkit.getPluginManager().registerEvents(this, this);
        getCommand("yedilibox").setExecutor(this);
        getCommand("yedilibox").setTabCompleter(this);
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 40L, 20L);
        getLogger().info("YediliBox hazir: " + Items.ALL.size() + " esya.");
    }

    private void loadAll() {
        reloadConfig();
        FileConfiguration c = getConfig();
        prefix = c.getString("prefix", "&8[&dYediliBox&8] ");
        offRegions = new HashSet<>();
        for (String s : c.getStringList("disabled-regions")) offRegions.add(s.toLowerCase(Locale.ROOT));
        offWorlds = new HashSet<>(c.getStringList("disabled-worlds"));
        List<Integer> l = c.getIntegerList("level-xp");
        if (l.isEmpty()) l = List.of(0, 40, 120, 260, 480, 800, 1300, 2000, 3000, 4500);
        lv = l.stream().mapToInt(Integer::intValue).toArray();
        try (InputStream in = getResource("YediliBox-Pack.zip")) {
            if (in != null) {
                byte[] b = in.readAllBytes();
                MessageDigest md = MessageDigest.getInstance("SHA-1");
                StringBuilder sb = new StringBuilder();
                for (byte x : md.digest(b)) sb.append(String.format("%02x", x));
                packSha1 = sb.toString();
                packId = UUID.nameUUIDFromBytes(b);
            }
        } catch (Exception ex) {
            getLogger().warning("Kaynak paketi okunamadi: " + ex);
        }
    }

    // ------------------------------------------------------------ yardimcilar
    private void msg(CommandSender s, String text) { s.sendMessage(Items.deco(prefix + text)); }

    private boolean off(Location loc) {
        World w = loc.getWorld();
        if (w != null && offWorlds.contains(w.getName())) return true;
        return Regions.inAny(loc, offRegions, getLogger());
    }

    private boolean cool(Player p, String key, long ms) {
        String k = p.getUniqueId() + key;
        long now = System.currentTimeMillis();
        Long until = cd.get(k);
        if (until != null && until > now) return false;
        cd.put(k, now + ms);
        return true;
    }

    private long secs(double s) { return (long) (s * 1000); }

    private int levelOf(int xp) {
        int n = 0;
        for (int t : lv) if (xp >= t) n++;
        return Math.max(1, n);
    }

    private int xpOf(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return 0;
        return it.getItemMeta().getPersistentDataContainer().getOrDefault(xpKey, PersistentDataType.INTEGER, 0);
    }

    private int levelOf(ItemStack it) { return levelOf(xpOf(it)); }

    private void writeXp(ItemStack it, int xp) {
        ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(xpKey, PersistentDataType.INTEGER, xp);
        int L = levelOf(xp);
        List<Component> lore = m.lore() == null ? new ArrayList<>() : new ArrayList<>(m.lore());
        lore.removeIf(c -> PlainTextComponentSerializer.plainText().serialize(c).startsWith("Seviye"));
        String next = L < lv.length ? String.valueOf(lv[L]) : "MAX";
        lore.add(Items.deco("&7Seviye: &e" + L + " &8(" + xp + "/" + next + ")"));
        m.lore(lore);
        it.setItemMeta(m);
    }

    /** Esyaya XP ekler; level atladiysa oyuncuya haber verir. */
    private void addXp(ItemStack it, int amt, Player p) {
        if (it == null || amt <= 0 || YItem.of(it) == null) return;
        int before = levelOf(it), xp = xpOf(it) + amt;
        writeXp(it, xp);
        int after = levelOf(xp);
        if (after > before && p != null) {
            msg(p, "&a&lSEVİYE ATLADIN! &7Eşyan artık &eSeviye " + after + "&7!");
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        }
    }

    // ------------------------------------------------------------ set bonusu
    private record SetInfo(String theme, int pieces) {}

    private SetInfo setOf(Player p) {
        Map<String, Integer> cnt = new HashMap<>();
        for (ItemStack s : p.getInventory().getArmorContents()) {
            YItem y = YItem.of(s);
            if (y != null && y.armor()) cnt.merge(y.theme(), 1, Integer::sum);
        }
        String best = null;
        int n = 0;
        for (Map.Entry<String, Integer> e : cnt.entrySet())
            if (e.getValue() > n) { best = e.getKey(); n = e.getValue(); }
        return best == null ? null : new SetInfo(best, n);
    }

    private boolean fullSet(Player p, String theme) {
        SetInfo s = setOf(p);
        return s != null && s.pieces() >= 4 && s.theme().equals(theme);
    }

    // ------------------------------------------------------------ hasar
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        EntityDamageEvent.DamageCause c = e.getCause();
        if (c == EntityDamageEvent.DamageCause.FLY_INTO_WALL) {
            YItem ch = YItem.of(p.getInventory().getChestplate());
            if (ch != null && ch.kind().equals("elytra")) { e.setCancelled(true); return; }
        }
        SetInfo s = setOf(p);
        if (s == null) return;
        if (s.pieces() >= 4) {
            boolean imm = switch (s.theme()) {
                case "venom" -> c == EntityDamageEvent.DamageCause.POISON || c == EntityDamageEvent.DamageCause.WITHER;
                case "buzul" -> c == EntityDamageEvent.DamageCause.FREEZE;
                default -> c == EntityDamageEvent.DamageCause.FIRE || c == EntityDamageEvent.DamageCause.FIRE_TICK
                        || c == EntityDamageEvent.DamageCause.LAVA || c == EntityDamageEvent.DamageCause.HOT_FLOOR;
            };
            if (imm) { e.setCancelled(true); return; }
        }
        double perPiece = getConfig().getDouble("armor.reduction-per-piece", 0.04);
        double perLevel = getConfig().getDouble("armor.reduction-per-level", 0.003);
        double max = getConfig().getDouble("armor.max-reduction", 0.70);
        double red = 0;
        ItemStack[] arm = p.getInventory().getArmorContents();
        int xpGain = getConfig().getInt("xp.armor-hit-taken", 1);
        for (ItemStack a : arm) {
            YItem y = YItem.of(a);
            if (y == null || !y.armor()) continue;
            red += perPiece + perLevel * levelOf(a);
            if (c != EntityDamageEvent.DamageCause.POISON && c != EntityDamageEvent.DamageCause.WITHER)
                addXp(a, xpGain, p);
        }
        p.getInventory().setArmorContents(arm);
        red = Math.min(red, max);
        if (red > 0) e.setDamage(e.getDamage() * (1 - red));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof LivingEntity v)) return;
        LivingEntity attacker = null;
        if (e.getDamager() instanceof LivingEntity le) attacker = le;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof LivingEntity s) attacker = s;
        if (attacker == null) return;
        if (off(v.getLocation()) || off(attacker.getLocation())) return;

        // 1) Zirh tepkisi (dikenli): zirhli kisiye vuran yanar / zehirlenir / yavaslar
        if (v instanceof Player vp) {
            SetInfo s = setOf(vp);
            if (s != null && s.pieces() >= 4 && attacker != v) {
                switch (s.theme()) {
                    case "alev" -> attacker.setFireTicks(80);
                    case "buzul" -> attacker.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
                    default -> { if (rnd.nextDouble() < 0.25) attacker.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60, 0)); }
                }
            }
        }

        // 2) Silah gucu (sadece dogrudan oyuncu vurusu)
        if (!(e.getDamager() instanceof Player a)) return;
        ItemStack hand = a.getInventory().getItemInMainHand();
        YItem y = YItem.of(hand);
        if (y == null || !y.weapon()) return;
        int L = levelOf(hand);
        hitPower(a, v, y, L, e);
        addXp(hand, v instanceof Player ? getConfig().getInt("xp.hit-player", 3) : getConfig().getInt("xp.hit-mob", 1), a);
        a.getInventory().setItemInMainHand(hand);
    }

    private void hitPower(Player a, LivingEntity v, YItem y, int L, EntityDamageByEntityEvent e) {
        FileConfiguration c = getConfig();
        switch (y.theme()) {
            case "venom" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 40 + L * 10, Math.min(2, L / 4)));
                if (L >= 3) v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0));
                if (L >= 6) v.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60, 0));
                if (L >= 9) {
                    double max = a.getAttribute(Attribute.MAX_HEALTH).getValue();
                    a.setHealth(Math.min(max, a.getHealth() + 1.0));
                }
                double chance = c.getDouble("venom.blast-chance", 0.20) + 0.03 * L;
                long cdm = secs(c.getDouble("venom.blast-cooldown", 9.0));
                if (rnd.nextDouble() < chance && cool(a, "blast", cdm)) blast(a, v, L);
            }
            case "buzul" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60 + L * 10, 1));
                double fcd = Math.max(8.0, c.getDouble("buzul.freeze-cooldown", 20.0) - L);
                if (cool(a, "freeze", secs(fcd)))
                    freeze(v, (int) ((c.getDouble("buzul.freeze-seconds", 5.0) + 0.2 * L) * 20), a);
                if (L >= 7 && isFrozen(v)) e.setDamage(e.getDamage() * 1.2);
            }
            default -> {
                v.setFireTicks((int) ((c.getDouble("alev.ignite-seconds", 3.0) + 0.5 * L) * 20));
                if (L >= 5) v.setVelocity(v.getVelocity().add(a.getLocation().getDirection().setY(0.25).multiply(0.35)));
                if (L >= 8 && v.getFireTicks() > 0) e.setDamage(e.getDamage() * 1.15);
                if (L >= 3 && cool(a, "burst", 6000)) {
                    for (Entity n : v.getNearbyEntities(3, 2, 3))
                        if (n instanceof LivingEntity le && n != a) le.setFireTicks(60);
                    v.getWorld().spawnParticle(Particle.FLAME, v.getLocation().add(0, 1, 0), 40, 1, 0.6, 1, 0.05);
                }
            }
        }
    }

    private void blast(Player a, LivingEntity v, int L) {
        double r = getConfig().getDouble("venom.blast-radius", 3.0) + 0.3 * L;
        Location at = v.getLocation();
        at.getWorld().spawnParticle(Particle.WITCH, at.clone().add(0, 1, 0), 60, r / 2, 0.8, r / 2, 0.1);
        at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.4f);
        for (Entity n : at.getWorld().getNearbyEntities(at, r, r, r)) {
            if (!(n instanceof LivingEntity le) || n == a) continue;
            if (n instanceof Player np && fullSet(np, "venom")) continue;
            le.setVelocity(new Vector(0, 0.9 + 0.06 * L, 0));
        }
    }

    // ------------------------------------------------------------ donma
    private boolean isFrozen(LivingEntity v) {
        if (v instanceof Player p) {
            Long u = frozen.get(p.getUniqueId());
            return u != null && u > System.currentTimeMillis();
        }
        return v.hasPotionEffect(PotionEffectType.SLOWNESS) && v.getPotionEffect(PotionEffectType.SLOWNESS).getAmplifier() >= 8;
    }

    private void freeze(LivingEntity v, int ticks, Player src) {
        if (v instanceof Player vp) {
            if (fullSet(vp, "buzul")) { msg(vp, "&b❄ &7Buzul seti seni dondurmadan korudu!"); return; }
            frozen.put(vp.getUniqueId(), System.currentTimeMillis() + ticks * 50L);
            vp.setFreezeTicks(Math.min(ticks, vp.getMaxFreezeTicks()));
            msg(vp, "&b❄ &7Donduruldun! &e" + (ticks / 20) + " &7saniye hareket edemezsin.");
        } else {
            v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 9));
        }
        v.getWorld().spawnParticle(Particle.SNOWFLAKE, v.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.02);
        v.getWorld().playSound(v.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 0.6f);
        if (src != null) msg(src, "&b❄ &7Rakibi dondurdun!");
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Long u = frozen.get(e.getPlayer().getUniqueId());
        if (u == null) return;
        if (u <= System.currentTimeMillis()) { frozen.remove(e.getPlayer().getUniqueId()); return; }
        if (e.hasChangedPosition()) e.setCancelled(true);
    }

    // ------------------------------------------------------------ sag tik
    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        YItem y = YItem.of(hand);
        if (y == null || !(y.kind().equals("sword") || y.kind().equals("mace"))) return;
        if (off(p.getLocation())) return;
        int L = levelOf(hand);
        FileConfiguration c = getConfig();
        double cdSec = Math.max(c.getDouble("right-click.min-cooldown", 4.0),
                c.getDouble("right-click.base-cooldown", 12.0) - c.getDouble("right-click.per-level", 0.6) * L);
        if (!cool(p, "rc", secs(cdSec))) return;
        Vector dir = p.getEyeLocation().getDirection().normalize().multiply(1.5);
        Projectile pr;
        if (y.theme().equals("alev")) {
            pr = p.launchProjectile(DragonFireball.class, dir);
        } else {
            pr = p.launchProjectile(Snowball.class, dir);
        }
        pr.getPersistentDataContainer().set(projKey, PersistentDataType.STRING, y.theme() + ":" + L);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_SHOOT, 0.7f, y.theme().equals("buzul") ? 1.6f : 1.0f);
        addXp(hand, 1, p);
        p.getInventory().setItemInMainHand(hand);
    }

    @EventHandler
    public void onProjectile(ProjectileHitEvent e) {
        String tag = e.getEntity().getPersistentDataContainer().get(projKey, PersistentDataType.STRING);
        if (tag == null) return;
        String[] sp = tag.split(":");
        String theme = sp[0];
        int L = Integer.parseInt(sp[1]);
        Location at = e.getHitEntity() != null ? e.getHitEntity().getLocation() : e.getEntity().getLocation();
        if (off(at)) return;
        Player shooter = e.getEntity().getShooter() instanceof Player p ? p : null;
        double dmg = 3 + L * 0.6;
        double r = 2.5 + 0.1 * L;
        for (Entity n : at.getWorld().getNearbyEntities(at, r, r, r)) {
            if (!(n instanceof LivingEntity le) || n == shooter) continue;
            if (n instanceof Player np && off(np.getLocation())) continue;
            le.damage(dmg, shooter);
            switch (theme) {
                case "alev" -> le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 2)); // 3 sn yavaş
                case "buzul" -> {
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60 + L * 6, 3));
                    if (L >= 5) freeze(le, 40 + L * 4, shooter);
                }
                default -> {
                    le.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 80 + L * 10, 1));
                    le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60, 0));
                }
            }
        }
        Particle part = theme.equals("alev") ? Particle.FLAME : theme.equals("buzul") ? Particle.SNOWFLAKE : Particle.WITCH;
        at.getWorld().spawnParticle(part, at.clone().add(0, 1, 0), 50, r / 2, 0.6, r / 2, 0.05);
    }

    // ------------------------------------------------------------ aletler
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        YItem y = YItem.of(hand);
        if (y == null) return;
        if (y.kind().equals("pickaxe") || y.kind().equals("axe") || y.kind().equals("shovel")) {
            addXp(hand, getConfig().getInt("xp.block-break", 1), p);
            p.getInventory().setItemInMainHand(hand);
        }
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            YItem y = YItem.of(p.getInventory().getItemInMainHand());
            if (y != null) {
                int L = levelOf(p.getInventory().getItemInMainHand());
                switch (y.kind()) {
                    case "pickaxe" -> p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, Math.min(4, L / 2)));
                    case "axe" -> p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, Math.min(3, L / 3)));
                    case "shovel" -> {
                        p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, Math.min(3, L / 3)));
                        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, Math.min(2, L / 4)));
                    }
                    default -> { }
                }
            }
            SetInfo s = setOf(p);
            if (s != null && s.pieces() >= 4) {
                switch (s.theme()) {
                    case "venom" -> { p.removePotionEffect(PotionEffectType.POISON); p.removePotionEffect(PotionEffectType.WITHER); }
                    case "buzul" -> { p.setFreezeTicks(0); frozen.remove(p.getUniqueId()); }
                    default -> { if (p.getFireTicks() > 0) p.setFireTicks(0); }
                }
            }
        }
    }

    // ------------------------------------------------------------ kaynak paketi
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        FileConfiguration c = getConfig();
        String url = c.getString("resource-pack.url", "");
        if (!c.getBoolean("resource-pack.send-on-join", true) || url.isBlank() || packSha1.isEmpty()) return;
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline())
                p.setResourcePack(packId, url, packSha1, Items.deco("&dYediliNETWORK eşya paketi"), c.getBoolean("resource-pack.force", false));
        }, 40L);
    }

    // ------------------------------------------------------------ komutlar
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("yedilibox.admin")) { msg(s, "&cBu komut için yetkin yok."); return true; }
        String sub = a.length == 0 ? "help" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> { loadAll(); msg(s, "&aYediliBox ayarları yenilendi."); }
            case "list" -> msg(s, "&7Eşyalar: &e" + String.join("&7, &e", Items.BY_ID.keySet()));
            case "give" -> {
                if (a.length < 3) { msg(s, "&cKullanım: /yedilibox give <oyuncu> <eşya|all>"); return true; }
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) { msg(s, "&cOyuncu çevrimiçi değil: " + a[1]); return true; }
                if (a[2].equalsIgnoreCase("all")) {
                    for (Items.Def d : Items.ALL) t.getInventory().addItem(Items.make(d)).values().forEach(r -> t.getWorld().dropItemNaturally(t.getLocation(), r));
                    msg(s, "&a36 eşya verildi: &e" + t.getName());
                } else {
                    Items.Def d = Items.BY_ID.get(a[2].toLowerCase(Locale.ROOT));
                    if (d == null) { msg(s, "&cBilinmeyen eşya. /yedilibox list yaz."); return true; }
                    t.getInventory().addItem(Items.make(d)).values().forEach(r -> t.getWorld().dropItemNaturally(t.getLocation(), r));
                    msg(s, "&aVerildi: &e" + d.id() + " &7→ &e" + t.getName());
                }
            }
            case "info" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                ItemStack h = p.getInventory().getItemInMainHand();
                YItem y = YItem.of(h);
                if (y == null) { msg(s, "&cElindeki bir YediliBox eşyası değil."); return true; }
                msg(s, "&e" + y.theme() + "_" + y.kind() + " &7- Seviye &e" + levelOf(h) + " &7- XP &e" + xpOf(h));
            }
            case "setlevel" -> {
                if (!(s instanceof Player p) || a.length < 2) { msg(s, "&cKullanım: /yedilibox setlevel <1-" + lv.length + ">"); return true; }
                ItemStack h = p.getInventory().getItemInMainHand();
                if (YItem.of(h) == null) { msg(s, "&cElindeki bir YediliBox eşyası değil."); return true; }
                int n;
                try { n = Integer.parseInt(a[1]); } catch (NumberFormatException ex) { msg(s, "&cSayı yaz."); return true; }
                n = Math.max(1, Math.min(lv.length, n));
                writeXp(h, lv[n - 1]);
                p.getInventory().setItemInMainHand(h);
                msg(s, "&aEşya seviyesi &e" + n + " &ayapıldı.");
            }
            default -> {
                msg(s, "&e/yedilibox give <oyuncu> <eşya|all> &8- &7eşya ver");
                msg(s, "&e/yedilibox list &8- &7eşya listesi");
                msg(s, "&e/yedilibox info &8- &7eldeki eşyanın seviyesi");
                msg(s, "&e/yedilibox setlevel <n> &8- &7eldeki eşyanın seviyesini ayarla");
                msg(s, "&e/yedilibox reload &8- &7ayarları yenile");
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission("yedilibox.admin")) return out;
        if (a.length == 1) {
            for (String x : List.of("give", "list", "info", "setlevel", "reload")) if (x.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(x);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("give")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(a[1].toLowerCase(Locale.ROOT))) out.add(p.getName());
        } else if (a.length == 3 && a[0].equalsIgnoreCase("give")) {
            out.add("all");
            for (String id : Items.BY_ID.keySet()) if (id.startsWith(a[2].toLowerCase(Locale.ROOT))) out.add(id);
        }
        return out;
    }
}
