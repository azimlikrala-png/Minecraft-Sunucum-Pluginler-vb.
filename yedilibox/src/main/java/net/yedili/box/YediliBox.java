package net.yedili.box;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Registry;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.Trident;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.WitherSkull;
import org.bukkit.entity.ThrownPotion;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class YediliBox extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private NamespacedKey xpKey, projKey, powKey;
    private final Map<String, Long> cd = new HashMap<>();
    private final Map<UUID, Long> frozen = new HashMap<>();
    private final Random rnd = new Random();
    private Set<String> offRegions = new HashSet<>(), offWorlds = new HashSet<>(), mineOff = new HashSet<>();
    private final Map<String, Long> lastDeny = new HashMap<>();
    private int[] lv = {0};
    private String prefix = "";
    private String packSha1 = "";
    private UUID packId = UUID.randomUUID();
    private boolean busy; // ic ice hasar donguyu engeller
    private boolean fullHit; // son vurus tam sarjli miydi (saldiri cubugu dolu)
    private final Map<UUID, Long> lastRc = new HashMap<>();
    private final Map<UUID, Integer> rot = new HashMap<>();
    private final Map<String, Integer> shots = new HashMap<>();
    private final Map<UUID, Charge> charges = new HashMap<>();
    private final Map<org.bukkit.block.Block, Long> webBack = new java.util.LinkedHashMap<>();
    private final Set<org.bukkit.block.Block> tempWebs = new HashSet<>();
    private static final List<String> ROT = List.of("enderman", "ocean", "shulker", "devil", "ghast", "wither", "warden", "king", "amethyst", "ejderha", "orumcek", "cadi", "skeleton", "golem", "creeper", "zombie");
    private static final class Charge { String kind; long start, last; int L; }
    private Map<Material, ItemStack> smelt;
    private boolean areaBusy;
    private final Map<String, Long> lastCdMsg = new HashMap<>();
    private List<Enchantment> enchList;
    Data data;
    final Powers powers = new Powers();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        xpKey = new NamespacedKey(this, "xp");
        projKey = new NamespacedKey(this, "proj");
        powKey = new NamespacedKey(this, "power");
        getDataFolder().mkdirs();
        data = new Data(getDataFolder());
        data.load();
        ahLoad();
        loadAll();
        Bukkit.getPluginManager().registerEvents(this, this);
        for (String c : List.of("yedilibox", "seviye", "para", "partikul", "2para", "eparatektikla", "satinal", "paratektikla", "key", "far", "pay", "baltop", "bounty", "ah", "korumaac", "korumakapat", "korumasifirla", "rutbe", "rutbecheck", "rutbetop", "boxpvp", "kit")) {
            getCommand(c).setExecutor(this);
            getCommand(c).setTabCompleter(this);
        }
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 40L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, this::minute, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(this, this::fxTick, 60L, 4L);
        Bukkit.getScheduler().runTaskTimer(this, this::fastTick, 40L, 2L);
        Bukkit.getScheduler().runTaskTimer(this, this::afkTick, 100L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, this::rutbeTick, 100L, 100L);
        Bukkit.getScheduler().runTaskTimer(this, this::rutbeSure, Math.max(1, getConfig().getLong("rutbe.sure-dakika", 10)) * 1200L, Math.max(1, getConfig().getLong("rutbe.sure-dakika", 10)) * 1200L);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> data.save(), 6000L, 6000L);
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new Papi(this).register();
            new RutbePapi(this).register();
            getLogger().info("PlaceholderAPI bulundu: %yedili_...% yer tutucular hazir.");
        }
        getLogger().info("YediliBox hazir: " + Items.ALL.size() + " esya, " + powers.all.size() + " ek guc.");
    }

    @Override
    public void onDisable() {
        ahSave();
        for (org.bukkit.block.Block b : new ArrayList<>(tempWebs)) if (b.getType() == Material.COBWEB) b.setType(Material.AIR);
        for (org.bukkit.block.Block b : new ArrayList<>(webBack.keySet())) if (b.getType() == Material.AIR) b.setType(Material.COBWEB);
        if (data != null) data.save();
    }

    private void loadAll() {
        reloadConfig();
        FileConfiguration c = getConfig();
        try (InputStream din = getResource("config.yml")) {
            if (din != null) {
                c.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(din, StandardCharsets.UTF_8)));
                c.options().copyDefaults(true);
                saveConfig(); // yeni surumde eklenen ayarlar otomatik gelir
            }
        } catch (Exception ex) {
            getLogger().warning("Config birlestirilemedi: " + ex);
        }
        for (String old : List.of("kazma_5x5")) { // kaldirilan ek gucler
            if (c.contains("powers." + old)) { c.set("powers." + old, null); saveConfig(); }
        }
        prefix = c.getString("prefix", "&8[&dYediliBox&8] ");
        Rutbe.load(c);
        registerWarpCommands();
        mineOff = new HashSet<>();
        for (String r : c.getStringList("mine-area-disabled-regions")) mineOff.add(r.toLowerCase(Locale.ROOT));
        offRegions = new HashSet<>();
        for (String s : c.getStringList("disabled-regions")) offRegions.add(s.toLowerCase(Locale.ROOT));
        offWorlds = new HashSet<>(c.getStringList("disabled-worlds"));
        List<Integer> l = c.getIntegerList("level-xp");
        if (l.isEmpty()) l = List.of(0, 40, 120, 260, 480, 800, 1300, 2000, 3000, 4500);
        lv = l.stream().mapToInt(Integer::intValue).toArray();
        powers.load(c);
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

    // ================================================================ yardimcilar
    void msg(CommandSender s, String text) { s.sendMessage(Items.deco(prefix + text)); }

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


    // ================================================================ parcaciklar (oyuncu bazli ac/kapat)
    private void sp(Particle p, Location l, int n) { sp(p, l, n, 0, 0, 0, 0, null); }
    private void sp(Particle p, Location l, int n, double dx, double dy, double dz, double ex) { sp(p, l, n, dx, dy, dz, ex, null); }
    private <T> void sp(Particle p, Location l, int n, double dx, double dy, double dz, double ex, T data) {
        World w = l.getWorld();
        if (w == null) return;
        for (Player v : w.getPlayers()) {
            if (v.getLocation().distanceSquared(l) > 4096) continue;
            Data.PD d = this.data.map.get(v.getUniqueId());
            if (d != null && d.noFx) continue;
            v.spawnParticle(p, l, n, dx, dy, dz, ex, data);
        }
    }

    private long secs(double s) { return (long) (s * 1000); }

    /** Bekleme anahtarini elde tutulan esyaya ozel yapar: her esyanin kendi bekleme suresi olur. */
    private String ik(Player p, String key) {
        ItemStack it = p.getInventory().getItemInMainHand();
        if (YItem.of(it) == null) return key;
        ItemMeta m = it.getItemMeta();
        String u = m.getPersistentDataContainer().get(Items.UID_KEY, PersistentDataType.STRING);
        if (u == null) {
            u = UUID.randomUUID().toString().substring(0, 8);
            m.getPersistentDataContainer().set(Items.UID_KEY, PersistentDataType.STRING, u);
            it.setItemMeta(m);
            p.getInventory().setItemInMainHand(it);
        }
        return key + ":" + u;
    }

    /** Yasak bolgede guc kullanilmaya calisilinca oyuncuya (3 sn'de bir) bilgi verir. */
    private void deny(Player p, String key) {
        long now = System.currentTimeMillis();
        String k = p.getUniqueId() + key;
        Long last = lastDeny.get(k);
        if (last != null && now - last < 3000) return;
        lastDeny.put(k, now);
        msg(p, getConfig().getString("messages." + key, "&c✖ &7Bu bölgede özel güçler kullanılamaz."));
    }

    /** Bekleme suresindeyse oyuncuya kalan sureyi yazar (1 sn'de bir). Hazirsa suresi baslatir. */
    private boolean coolMsg(Player p, String key, long ms, String label) {
        String k = p.getUniqueId() + key;
        long now = System.currentTimeMillis();
        Long until = cd.get(k);
        if (until != null && until > now) {
            Long last = lastCdMsg.get(k);
            if (last == null || now - last >= 1000) {
                lastCdMsg.put(k, now);
                msg(p, "&c⏳ &7" + label + " bekleme süresinde: &e" + String.format(Locale.ROOT, "%.1f", (until - now) / 1000.0) + " &7saniye kaldı.");
            }
            return false;
        }
        cd.put(k, now + ms);
        return true;
    }

    private PotionEffectType eff(String name) {
        return PotionEffectType.getByKey(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT)));
    }

    private void passive(Player p, PotionEffectType t, int amp, int ticks) {
        if (t != null) p.addPotionEffect(new PotionEffect(t, ticks, Math.max(0, amp), true, false, false));
    }

    private void damage(LivingEntity v, double amt, Player src) {
        busy = true;
        try { v.damage(amt, src); } finally { busy = false; }
    }

    // ================================================================ esya seviyesi / lore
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

    Powers.Def extraOf(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        String id = it.getItemMeta().getPersistentDataContainer().get(powKey, PersistentDataType.STRING);
        return id == null ? null : powers.all.get(id);
    }

    private int pickHaste(YItem y, int L) {
        FileConfiguration c = getConfig();
        double per = c.getDouble("tools.pickaxe-haste-per-level", 0.4);
        int max = c.getInt("tools.pickaxe-haste-max", 5);
        int bonus = switch (y.theme()) { case "buzul", "amethyst", "warden", "ejderha", "devil", "legendary", "king" -> 1; default -> 0; };
        return Math.min(max, (int) (per * L) + bonus);
    }

    /** Esyanin lore'unu bastan kurar (guc aciklamasi, ek guc, seviye). */
    void rebuildLore(ItemStack it) {
        YItem y = YItem.of(it);
        if (y == null) return;
        ItemMeta m = it.getItemMeta();
        int xp = xpOf(it), L = levelOf(xp);
        String[] th = Items.THEMES.get(y.theme());
        String[] d = Items.desc(y.theme(), y.kind());
        List<Component> lore = new ArrayList<>();
        lore.add(Items.deco(th[1] + th[0] + " serisi &8- &7YediliNETWORK"));
        lore.add(Items.deco(""));
        lore.add(Items.deco("&6⚔ Ana Güç: &e" + d[0]));
        for (int i = 1; i < d.length; i++) lore.add(Items.deco("&7  " + d[i]));
        lore.add(Items.deco(""));
        Powers.Def ex = extraOf(it);
        lore.add(Items.deco("&d✦ Ek Güç: &f" + (ex == null ? "Yok &8(/seviye ile tak)" : ex.name())));
        if (ex != null) lore.add(Items.deco("&7  " + ex.desc()));
        lore.add(Items.deco(""));
        String next = L < lv.length ? String.valueOf(lv[L]) : "MAX";
        lore.add(Items.deco("&7Seviye: &e" + L + " &8(" + xp + "/" + next + ")"));
        if (y.kind().equals("pickaxe") || y.kind().equals("silkpick")) lore.add(Items.deco("&7Kazma Hızı: &eHaste " + (pickHaste(y, L) + 1)));
        m.lore(lore);
        m.setEnchantmentGlintOverride(L > 2 ? Boolean.TRUE : null);
        if (y.theme().equals("amethyst") && y.kind().equals("silkpick")) m.addEnchant(Enchantment.SILK_TOUCH, 1, true);
        if (y.theme().equals("amethyst") && y.kind().equals("pickaxe")) m.addEnchant(Enchantment.FORTUNE, 3, true);
        it.setItemMeta(m);
    }

    private void writeXp(ItemStack it, int xp) {
        ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(xpKey, PersistentDataType.INTEGER, xp);
        it.setItemMeta(m);
        rebuildLore(it);
    }

    private void addXp(ItemStack it, int amt, Player p) {
        if (it == null || amt <= 0 || YItem.of(it) == null) return;
        int before = levelOf(it), xp = xpOf(it) + amt;
        writeXp(it, xp);
        int after = levelOf(xp);
        if (after > before && p != null) {
            msg(p, "&a&lEŞYA SEVİYE ATLADI! &7Eşyan artık &eSeviye " + after + "&7!");
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        }
    }

    // ================================================================ oyuncu seviyesi / para
    int playerLevel(long xp) {
        int max = getConfig().getInt("player.max-level", 100);
        long base = getConfig().getLong("player.level-base", 50);
        int L = 1;
        while (L < max && xp >= base * (long) L * (L + 1) / 2) L++;
        return L;
    }

    long xpForLevel(int L) {
        return getConfig().getLong("player.level-base", 50) * (long) (L - 1) * L / 2;
    }

    void addPlayerXp(Player p, long delta) {
        Data.PD d = data.get(p.getUniqueId());
        int before = playerLevel(d.xp);
        d.xp = Math.max(0, d.xp + delta);
        int after = playerLevel(d.xp);
        if (after > before) {
            long coins = (long) after * getConfig().getLong("money.levelup-per-level", 100);
            d.coins += coins;
            msg(p, "&a&lSEVİYE ATLADIN! &7Seviye &e" + after + " &8| &6+" + Data.fmt(coins) + " para");
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        } else if (after < before) {
            msg(p, "&c&lSEVİYE DÜŞTÜN! &7Seviye &e" + after);
        }
    }

    private void minute() {
        long xp = getConfig().getLong("player.xp-per-minute", 1);
        for (Player p : Bukkit.getOnlinePlayers()) {
            data.get(p.getUniqueId()).playMin++;
            if (xp > 0) addPlayerXp(p, xp);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        FileConfiguration c = getConfig();
        Data.PD vd = data.get(v.getUniqueId());
        vd.deaths++;
        Player k = v.getKiller();
        boolean pvp = k != null && !k.getUniqueId().equals(v.getUniqueId());
        addPlayerXp(v, -(pvp ? c.getLong("player.death-xp-loss-pvp", 20) : c.getLong("player.death-xp-loss", 10)));
        if (!pvp) return;
        Data.PD kd = data.get(k.getUniqueId());
        kd.kills++;
        // kill farm korumasi
        double mult = 1.0;
        String why = null;
        if (k.getAddress() != null && v.getAddress() != null
                && k.getAddress().getAddress().equals(v.getAddress().getAddress())) { mult = 0; why = "aynı IP"; }
        long now = System.currentTimeMillis();
        long win = secs(c.getDouble("farm.window-minutes", 60) * 60);
        List<Long> rec = kd.recent.computeIfAbsent(v.getUniqueId(), x -> new ArrayList<>());
        rec.removeIf(t -> now - t > win);
        double drop = c.getDouble("farm.drop-per-repeat", 0.5);
        mult *= Math.max(0, 1 - drop * rec.size());
        if (rec.size() > 0 && why == null && mult <= 0) why = "aynı kişiyi tekrar tekrar öldürdün";
        rec.add(now);
        if (mult <= 0) {
            msg(k, "&c✖ &7Ödül yok: &e" + (why == null ? "kill farmı" : why) + "&7.");
            return;
        }
        long xp = Math.round(c.getLong("player.xp-per-kill", 25) * mult);
        long vl = playerLevel(vd.xp);
        long coins = Math.round((c.getLong("money.kill-base", 50) + c.getLong("money.kill-per-victim-level", 2) * vl) * mult);
        kd.coins += coins;
        addPlayerXp(k, xp);
        msg(k, "&a✔ &7Kill ödülü: &b+" + xp + " XP &8| &6+" + Data.fmt(coins) + " para" + (mult < 1 ? " &8(tekrar: %" + Math.round(mult * 100) + ")" : ""));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { Bukkit.getScheduler().runTaskAsynchronously(this, () -> data.save()); }

    // ================================================================ set bonusu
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

    // ================================================================ hasar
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
                case "alev", "devil", "legendary" -> c == EntityDamageEvent.DamageCause.FIRE || c == EntityDamageEvent.DamageCause.FIRE_TICK
                        || c == EntityDamageEvent.DamageCause.LAVA || c == EntityDamageEvent.DamageCause.HOT_FLOOR;
                case "amethyst", "cadi" -> c == EntityDamageEvent.DamageCause.MAGIC;
                case "golem" -> c == EntityDamageEvent.DamageCause.FALL;
                case "ocean" -> c == EntityDamageEvent.DamageCause.DROWNING;
                case "wither" -> c == EntityDamageEvent.DamageCause.WITHER;
                case "ghast" -> c == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION || c == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION;
                case "king" -> c == EntityDamageEvent.DamageCause.FALL || c == EntityDamageEvent.DamageCause.MAGIC;
                case "orumcek" -> c == EntityDamageEvent.DamageCause.POISON;
                case "enderman", "shulker" -> c == EntityDamageEvent.DamageCause.FALL;
                case "warden" -> c == EntityDamageEvent.DamageCause.SONIC_BOOM;
                case "ejderha" -> c == EntityDamageEvent.DamageCause.FALL || c == EntityDamageEvent.DamageCause.DRAGON_BREATH;
                case "creeper" -> c == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION || c == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION;
                default -> false;
            };
            if (!imm && s.theme().equals("legendary") && c == EntityDamageEvent.DamageCause.MAGIC) imm = true;
            if (imm) { e.setCancelled(true); return; }
            if (s.theme().equals("zombie") && e.getFinalDamage() >= p.getHealth()
                    && cool(p, "revive", secs(getConfig().getDouble("zombie.revive-cooldown", 180.0)))) {
                e.setCancelled(true);
                p.setHealth(Math.min(8.0, p.getAttribute(Attribute.MAX_HEALTH).getValue()));
                p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1));
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ZOMBIE_VILLAGER_CURE, 1f, 1f);
                sp(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 30, 0.5, 0.8, 0.5, 0.05);
                msg(p, "&2☠ &7Zombi seti seni ölümden geri getirdi!");
                return;
            }
            if (s.theme().equals("enderman") && (c == EntityDamageEvent.DamageCause.ENTITY_ATTACK || c == EntityDamageEvent.DamageCause.PROJECTILE)
                    && rnd.nextDouble() < 0.10) {
                e.setCancelled(true);
                sp(Particle.PORTAL, p.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.3);
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
                msg(p, "&5✦ &7Işınlanarak vuruştan kaçındın!");
                return;
            }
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
        if (busy) return;
        if (!(e.getEntity() instanceof LivingEntity v)) return;
        if (e.getDamager() instanceof Projectile pj0 && v instanceof Player vp0) {
            String t0 = pj0.getPersistentDataContainer().get(projKey, PersistentDataType.STRING);
            if (t0 != null && fullSet(vp0, t0.split(":")[0])) { e.setCancelled(true); return; }
        }
        LivingEntity attacker = null;
        if (e.getDamager() instanceof LivingEntity le) attacker = le;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof LivingEntity s) attacker = s;
        if (attacker == null) return;
        if (off(v.getLocation()) || off(attacker.getLocation())) {
            if (e.getDamager() instanceof Player ap && YItem.of(ap.getInventory().getItemInMainHand()) != null) deny(ap, "region-disabled");
            return;
        }

        if (v instanceof Player vp) {
            SetInfo s = setOf(vp);
            if (s != null && s.pieces() >= 4 && attacker != v) {
                switch (s.theme()) {
                    case "alev", "devil" -> attacker.setFireTicks(80);
                    case "golem" -> knock(attacker, vp.getLocation(), 1.1);
                    case "ocean" -> attacker.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
                    case "wither" -> { if (rnd.nextDouble() < 0.25) attacker.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 40, 0)); }
                    case "ghast" -> { if (rnd.nextDouble() < 0.12 && cool(vp, "revboom", 8000)) boom(vp, attacker.getLocation(), 2.5, 2); }
                    case "legendary", "king" -> { if (rnd.nextDouble() < 0.25) attacker.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 80, 0)); }
                    case "buzul" -> attacker.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
                    case "venom" -> { if (rnd.nextDouble() < 0.25) attacker.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60, 0)); }
                    case "amethyst" -> { if (rnd.nextDouble() < 0.20) { attacker.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 80, 0)); attacker.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 0)); } }
                    case "zombie" -> { if (rnd.nextDouble() < 0.25) { attacker.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 80, 1)); attacker.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 40, 0)); } }
                    case "orumcek" -> attacker.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
                    case "enderman" -> { if (rnd.nextDouble() < 0.25) attacker.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0)); }
                    case "cadi" -> attacker.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 80, 0));
                    case "warden" -> { if (rnd.nextDouble() < 0.25) attacker.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0)); }
                    case "shulker" -> { if (rnd.nextDouble() < 0.20) attacker.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 30, 0)); }
                    case "ejderha" -> { if (rnd.nextDouble() < 0.25) attacker.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 40, 0)); }
                    case "creeper" -> { if (rnd.nextDouble() < 0.15 && cool(vp, "revboom", 8000)) boom(vp, attacker.getLocation(), 2.5, 3); }
                    default -> { }
                }
            }
        }

        if (!(e.getDamager() instanceof Player a)) return;
        ItemStack hand = a.getInventory().getItemInMainHand();
        YItem y = YItem.of(hand);
        if (y == null || !y.weapon()) return;
        int L = levelOf(hand);
        fullHit = a.getAttackCooldown() >= 0.9f;
        String th = y.theme().equals("legendary") ? rotTheme(a) : y.theme();
        switch (y.kind()) {
            case "sword" -> { if (fullHit) swordHit(a, v, th, L, e); }
            case "mace" -> maceHit(a, v, th, L, e);
            case "axe" -> { if (fullHit) axeHit(a, v, th, L, e); }
            case "trident" -> tridentHit(a, v, y.theme(), L, e);
            case "spear" -> {
                switch (y.theme()) {
                    case "venom" -> v.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 40, 0));
                    case "buzul" -> v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0));
                    case "legendary" -> { v.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 60, 0)); v.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 40, 0)); }
                    case "king" -> { v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1)); v.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 60, 0)); }
                    default -> v.setFireTicks(40);
                }
            }
            default -> { }
        }
        extraHit(a, v, hand, e);
        addXp(hand, v instanceof Player ? getConfig().getInt("xp.hit-player", 3) : getConfig().getInt("xp.hit-mob", 1), a);
        a.getInventory().setItemInMainHand(hand);
    }

    // ---- kilic
    private void swordHit(Player a, LivingEntity v, String theme, int L, EntityDamageByEntityEvent e) {
        FileConfiguration c = getConfig();
        if (v instanceof Player vp && fullSet(vp, theme)) return; // ayni set giyen etkilenmez
        switch (theme) {
            case "venom" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 40 + L * 10, Math.min(2, L / 4)));
                if (L >= 3) v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0));
                if (L >= 6) v.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60, 0));
                if (L >= 9) a.setHealth(Math.min(a.getAttribute(Attribute.MAX_HEALTH).getValue(), a.getHealth() + 1.0));
                double chance = c.getDouble("venom.blast-chance", 0.20) + 0.03 * L;
                if (rnd.nextDouble() < chance && cool(a, ik(a, "blast"), secs(c.getDouble("venom.blast-cooldown", 9.0)))) blast(a, v, L);
            }
            case "buzul" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60 + L * 10, 1));
                double fcd = Math.max(8.0, c.getDouble("buzul.freeze-cooldown", 20.0) - L);
                if (cool(a, ik(a, "freeze"), secs(fcd))) freeze(v, (int) ((c.getDouble("buzul.freeze-seconds", 5.0) + 0.2 * L) * 20), a);
                if (L >= 7 && isFrozen(v)) e.setDamage(e.getDamage() * 1.2);
            }
            case "amethyst" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 80 + L * 10, 0));
                if (rnd.nextDouble() < 0.18 + 0.01 * L && cool(a, ik(a, "shard"), 5000)) {
                    v.getWorld().playSound(v.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.8f);
                    sp(Particle.END_ROD, v.getLocation().add(0, 1, 0), 40, 1, 0.6, 1, 0.05);
                    for (Entity n : v.getNearbyEntities(3, 2, 3))
                        if (n instanceof LivingEntity le && n != a) damage(le, 2 + L * 0.4, a);
                }
            }
            case "skeleton" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 40 + L * 4, 0));
                if (L >= 4) v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40 + L * 3, 1));
            }
            case "zombie" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60 + L * 8, 0));
                v.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 80 + L * 10, 1));
                v.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60 + L * 5, 0));
                if (L >= 5) v.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60 + L * 5, 0));
                if (L >= 3) a.setHealth(Math.min(a.getAttribute(Attribute.MAX_HEALTH).getValue(), a.getHealth() + 0.5));
            }
            case "orumcek" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60 + L * 8, 1));
                if (L >= 5) v.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 40 + L * 3, 0));
            }
            case "enderman" -> {
                if (rnd.nextDouble() < 0.25 + 0.01 * L) {
                    v.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40 + L * 5, 0));
                    sp(Particle.PORTAL, v.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.3);
                }
            }
            case "cadi" -> v.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 80 + L * 8, 0));
            case "warden" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 80, 0));
                if (rnd.nextDouble() < 0.18 + 0.01 * L && cool(a, ik(a, "sonic"), 6000)) {
                    v.getWorld().playSound(v.getLocation(), Sound.ENTITY_WARDEN_SONIC_BOOM, 1f, 1f);
                    sp(Particle.SONIC_BOOM, v.getLocation().add(0, 1, 0), 1);
                    for (Entity n : v.getNearbyEntities(3, 2, 3))
                        if (n instanceof LivingEntity le && n != a) damage(le, 3 + L * 0.5, a);
                }
            }
            case "shulker" -> v.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 30 + L * 3, 0));
            case "ejderha" -> {
                if (cool(a, ik(a, "breath"), 5000)) {
                    v.getWorld().playSound(v.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.2f);
                    sp(Particle.PORTAL, v.getLocation().add(0, 1, 0), 60, 1.2, 0.6, 1.2, 0.2);
                    for (Entity n : v.getNearbyEntities(3.5, 2, 3.5))
                        if (n instanceof LivingEntity le && n != a) {
                            damage(le, 2 + L * 0.4, a);
                            le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 40, 0));
                        }
                }
            }
            case "creeper" -> {
                boom(a, v.getLocation(), 3, 3 + L * 0.5); // dolu sarjda her vurus patlar
            }
            case "devil" -> {
                v.setFireTicks((int) ((3.0 + 0.5 * L) * 20));
                if (rnd.nextDouble() < 0.15) v.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 0));
            }
            case "golem" -> {
                v.setVelocity(new Vector(0, 1.0 + 0.02 * L, 0)); // demir golem gibi havaya firlatir
                e.setDamage(e.getDamage() + 6 + L * 0.3);
                v.getWorld().playSound(v.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, 1f, 1f);
            }
            case "ocean" -> {
                knock(v, a.getLocation(), 0.6);
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                if (rnd.nextDouble() < 0.2) v.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 80, 0));
            }
            case "wither" -> v.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60 + L * 5, 1));
            case "ghast" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 80, 0));
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0));
            }
            case "legendary" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0));
                if (rnd.nextDouble() < 0.15 + 0.01 * L && cool(a, ik(a, "thunder"), 6000)) {
                    v.getWorld().strikeLightningEffect(v.getLocation());
                    damage(v, 2 + L * 0.4, a);
                }
            }
            case "king" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40 + L * 3, 1));
                v.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 40 + L * 3, 0));
            }
            default -> {
                v.setFireTicks((int) ((c.getDouble("alev.ignite-seconds", 3.0) + 0.5 * L) * 20));
                if (L >= 5) v.setVelocity(v.getVelocity().add(a.getLocation().getDirection().setY(0.25).multiply(0.35)));
                if (L >= 8 && v.getFireTicks() > 0) e.setDamage(e.getDamage() * 1.15);
                if (L >= 3 && cool(a, ik(a, "burst"), 6000)) {
                    for (Entity n : v.getNearbyEntities(3, 2, 3))
                        if (n instanceof LivingEntity le && n != a) le.setFireTicks(60);
                    sp(Particle.FLAME, v.getLocation().add(0, 1, 0), 40, 1, 0.6, 1, 0.05);
                }
            }
        }
    }

    // ---- yeni temalar icin yardimcilar
    private void curse(LivingEntity v, int L) {
        PotionEffectType[] t = {PotionEffectType.POISON, PotionEffectType.WEAKNESS, PotionEffectType.SLOWNESS, PotionEffectType.BLINDNESS};
        v.addPotionEffect(new PotionEffect(t[rnd.nextInt(t.length)], 60 + L * 8, 0));
    }

    private void knock(LivingEntity le, Location from, double power) {
        if (le instanceof Player kp && prot(kp)) return;
        Vector d = le.getLocation().toVector().subtract(from.toVector());
        if (d.lengthSquared() < 0.01) d = new Vector(0, 0, 0); else d.normalize().multiply(power);
        le.setVelocity(d.setY(0.45));
    }

    /** Blok kirmayan patlama: ses, parcacik, hasar ve savurma. */
    private void boom(Player src, Location at, double r, double dmg) {
        World w = at.getWorld();
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
        sp(Particle.EXPLOSION, at.clone().add(0, 1, 0), 1);
        sp(Particle.SMOKE, at.clone().add(0, 1, 0), 20, r / 3, 0.5, r / 3, 0.05);
        for (Entity n : w.getNearbyEntities(at, r, r, r)) {
            if (!(n instanceof LivingEntity le) || n == src) continue;
            if (n instanceof Player np && (off(np.getLocation()) || prot(np) || fullSet(np, "creeper"))) continue;
            damage(le, dmg, src);
            knock(le, at, 0.9);
        }
    }

    private Particle partOf(String theme) {
        return switch (theme) {
            case "alev" -> Particle.FLAME;
            case "buzul" -> Particle.SNOWFLAKE;
            case "amethyst" -> Particle.END_ROD;
            case "enderman", "ejderha" -> Particle.PORTAL;
            case "warden" -> Particle.SMOKE;
            case "skeleton" -> Particle.SOUL_FIRE_FLAME;
            case "shulker" -> Particle.END_ROD;
            case "zombie" -> Particle.HAPPY_VILLAGER;
            case "creeper", "ghast" -> Particle.SMOKE;
            case "devil" -> Particle.FLAME;
            case "ocean" -> Particle.BUBBLE_POP;
            case "wither" -> Particle.SOUL_FIRE_FLAME;
            case "golem" -> Particle.CRIT;
            case "legendary", "king" -> Particle.END_ROD;
            default -> Particle.WITCH;
        };
    }

    private Sound soundOf(String theme) {
        return switch (theme) {
            case "enderman" -> Sound.ENTITY_ENDERMAN_TELEPORT;
            case "cadi" -> Sound.ENTITY_WITCH_THROW;
            case "warden" -> Sound.ENTITY_WARDEN_SONIC_BOOM;
            case "shulker" -> Sound.ENTITY_SHULKER_SHOOT;
            case "ejderha" -> Sound.ENTITY_ENDER_DRAGON_GROWL;
            case "creeper" -> Sound.ENTITY_GENERIC_EXPLODE;
            case "ghast" -> Sound.ENTITY_GHAST_SCREAM;
            case "devil" -> Sound.ENTITY_BLAZE_SHOOT;
            case "golem" -> Sound.ENTITY_IRON_GOLEM_ATTACK;
            case "ocean" -> Sound.ENTITY_DOLPHIN_SPLASH;
            case "wither" -> Sound.ENTITY_WITHER_SHOOT;
            case "legendary", "king" -> Sound.ENTITY_LIGHTNING_BOLT_THUNDER;
            case "zombie" -> Sound.ENTITY_ZOMBIE_AMBIENT;
            case "orumcek" -> Sound.ENTITY_SPIDER_AMBIENT;
            default -> Sound.BLOCK_AMETHYST_BLOCK_CHIME;
        };
    }

    /** Enderman kilic sag tik: ileri isinlanma (en fazla 8 blok). */
    private boolean blink(Player p) {
        Location eye = p.getEyeLocation();
        Vector d = eye.getDirection().normalize();
        RayTraceResult r = p.getWorld().rayTraceBlocks(eye, d, 8, org.bukkit.FluidCollisionMode.NEVER, true);
        double dist = r == null ? 8 : Math.max(0, r.getHitPosition().distance(eye.toVector()) - 0.8);
        for (int i = 0; i < 16 && dist > 0.5; i++, dist -= 0.5) {
            Location t = eye.clone().add(d.clone().multiply(dist));
            t.setY(t.getY() - 1.62);
            if (t.getBlock().isPassable() && t.clone().add(0, 1, 0).getBlock().isPassable()) {
                if (off(t)) return false;
                sp(Particle.PORTAL, p.getLocation().add(0, 1, 0), 40, 0.3, 0.8, 0.3, 0.3);
                t.setYaw(p.getLocation().getYaw()); t.setPitch(p.getLocation().getPitch());
                p.teleport(t);
                sp(Particle.PORTAL, t.clone().add(0, 1, 0), 40, 0.3, 0.8, 0.3, 0.3);
                p.getWorld().playSound(t, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
                return true;
            }
        }
        return false;
    }

    private void blast(Player a, LivingEntity v, int L) {
        double r = getConfig().getDouble("venom.blast-radius", 3.0) + 0.3 * L;
        Location at = v.getLocation();
        sp(Particle.WITCH, at.clone().add(0, 1, 0), 60, r / 2, 0.8, r / 2, 0.1);
        at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.4f);
        for (Entity n : at.getWorld().getNearbyEntities(at, r, r, r)) {
            if (!(n instanceof LivingEntity le) || n == a) continue;
            if (n instanceof Player np && fullSet(np, "venom")) continue;
            le.setVelocity(new Vector(0, 0.9 + 0.06 * L, 0));
        }
    }

    // ---- gurz: havadan dalis
    private void maceHit(Player a, LivingEntity v, String theme, int L, EntityDamageByEntityEvent e) {
        double fall = a.getFallDistance();
        if (fall < 1.5 || !cool(a, ik(a, "smash"), 1500)) return;
        e.setDamage(e.getDamage() + L * 0.7 + fall * 0.4);
        double r = 3 + L * 0.2;
        Location at = v.getLocation();
        World w = at.getWorld();
        switch (theme) {
            case "venom" -> {
                w.playSound(at, Sound.ENTITY_WARDEN_ANGRY, 0.9f, 1.3f);
                w.playSound(at, Sound.ENTITY_SPIDER_AMBIENT, 1f, 0.5f);
                sp(Particle.WITCH, at.clone().add(0, 0.5, 0), 80, r / 2, 0.4, r / 2, 0.15);
            }
            case "buzul" -> {
                w.playSound(at, Sound.BLOCK_GLASS_BREAK, 1f, 0.5f);
                sp(Particle.SNOWFLAKE, at.clone().add(0, 0.5, 0), 80, r / 2, 0.4, r / 2, 0.1);
            }
            case "alev" -> {
                w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.8f);
                sp(Particle.FLAME, at.clone().add(0, 0.5, 0), 80, r / 2, 0.4, r / 2, 0.1);
            }
            default -> {
                w.playSound(at, soundOf(theme), 1f, 0.8f);
                sp(partOf(theme), at.clone().add(0, 0.5, 0), 80, r / 2, 0.4, r / 2, 0.1);
            }
        }
        for (Entity n : w.getNearbyEntities(at, r, r, r)) {
            if (!(n instanceof LivingEntity le) || n == a) continue;
            if (n instanceof Player np && (off(np.getLocation()) || prot(np) || fullSet(np, theme))) continue;
            switch (theme) {
                case "venom" -> {
                    le.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60 + L * 10, 1));
                    if (L >= 5) le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60, 0));
                }
                case "buzul" -> freeze(le, 40 + L * 4, a);
                case "alev" -> le.setFireTicks(80 + L * 10);
                case "skeleton" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60 + L * 5, 0)); le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1)); }
                case "enderman" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60 + L * 5, 0)); le.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 80, 0)); }
                case "cadi" -> curse(le, L);
                case "warden" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 80, 0)); damage(le, 2 + L * 0.4, a); }
                case "shulker" -> le.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 40, 1));
                case "ejderha" -> le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60 + L * 5, 1));
                case "creeper" -> { knock(le, at, 1.0); damage(le, 3 + L * 0.5, a); }
                case "devil" -> le.setFireTicks(100 + L * 10);
                case "golem" -> { le.setVelocity(new Vector(0, 1.0, 0)); damage(le, 7 + L * 0.5, a); }
                case "ocean" -> { knock(le, at, 1.3); le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 1)); }
                case "wither" -> le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 80 + L * 5, 1));
                case "legendary" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0)); le.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 80, 0)); knock(le, at, 0.8); }
                case "king" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 1)); knock(le, at, 1.0); }
                default -> { }
            }
        }
        if (theme.equals("ejderha")) {
            int cnt = 0;
            for (Entity n : w.getNearbyEntities(at, r, r, r)) {
                if (!(n instanceof LivingEntity le) || n == a || cnt >= 4) continue;
                if (n instanceof Player np && (off(np.getLocation()) || prot(np) || fullSet(np, "ejderha"))) continue;
                DragonFireball f = w.spawn(le.getLocation().add(0, 4, 0), DragonFireball.class);
                f.setShooter(a); f.setDirection(new Vector(0, -1, 0)); f.setYield(0); f.setIsIncendiary(false);
                f.getPersistentDataContainer().set(projKey, PersistentDataType.STRING, "ejderha:" + L);
                cnt++;
            }
        }
        a.setFallDistance(0f);
    }

    // ---- balta
    private void axeHit(Player a, LivingEntity v, String theme, int L, EntityDamageByEntityEvent e) {
        switch (theme) {
            case "venom" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60 + L * 5, 0));
                e.setDamage(e.getDamage() * (1 + 0.02 * L));
            }
            case "buzul" -> {
                if (v.hasPotionEffect(PotionEffectType.SLOWNESS) || isFrozen(v)) e.setDamage(e.getDamage() * (1.25 + 0.02 * L));
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0));
            }
            case "amethyst" -> {
                if (v.hasPotionEffect(PotionEffectType.GLOWING)) e.setDamage(e.getDamage() * (1.15 + 0.01 * L));
                v.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 60, 0));
            }
            case "zombie" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0));
                v.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 0));
                e.setDamage(e.getDamage() * (1 + 0.02 * L));
            }
            case "orumcek" -> {
                if (v.hasPotionEffect(PotionEffectType.POISON)) e.setDamage(e.getDamage() * 1.2);
                v.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60 + L * 5, 0));
            }
            case "enderman" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0));
                e.setDamage(e.getDamage() * (1 + 0.02 * L));
            }
            case "cadi" -> {
                curse(v, L);
                e.setDamage(e.getDamage() * (1 + 0.015 * L));
            }
            case "warden" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0));
                e.setDamage(e.getDamage() * (1.1 + 0.015 * L));
            }
            case "shulker" -> { if (!v.isOnGround()) e.setDamage(e.getDamage() * (1.3 + 0.01 * L)); }
            case "ejderha" -> {
                e.setDamage(e.getDamage() * 1.1);
                for (Entity n : v.getNearbyEntities(2.5, 1.5, 2.5))
                    if (n instanceof LivingEntity le && n != a) damage(le, 2 + L * 0.4, a);
            }
            case "devil" -> { v.setFireTicks(80); e.setDamage(e.getDamage() * (1 + 0.02 * L)); }
            case "golem" -> { v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1)); e.setDamage(e.getDamage() * (1.1 + 0.02 * L)); }
            case "ocean" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0));
                if (v.isInWater()) e.setDamage(e.getDamage() * 1.25);
            }
            case "wither" -> {
                if (v.hasPotionEffect(PotionEffectType.WITHER)) e.setDamage(e.getDamage() * 1.2);
                v.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60 + L * 4, 0));
            }
            case "ghast" -> { v.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 0)); e.setDamage(e.getDamage() * (1 + 0.02 * L)); }
            case "legendary" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 80, 0));
                e.setDamage(e.getDamage() * 1.1);
                for (Entity n : v.getNearbyEntities(2.5, 1.5, 2.5))
                    if (n instanceof LivingEntity le && n != a) damage(le, 2 + L * 0.4, a);
            }
            case "king" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 1));
                e.setDamage(e.getDamage() * (1.1 + 0.02 * L));
            }
            case "creeper" -> {
                e.setDamage(e.getDamage() * (1 + 0.02 * L));
                if (rnd.nextDouble() < 0.20 && cool(a, ik(a, "fuse"), 4000)) boom(a, v.getLocation(), 2.5, 2 + L * 0.4);
            }
            default -> {
                v.setFireTicks(60);
                for (Entity n : v.getNearbyEntities(2.5, 1.5, 2.5)) {
                    if (!(n instanceof LivingEntity le) || n == a) continue;
                    le.setFireTicks(60);
                    damage(le, 2 + L * 0.4, a);
                }
            }
        }
    }

    // ---- trident
    private void tridentHit(Player a, LivingEntity v, String theme, int L, EntityDamageByEntityEvent e) {
        switch (theme) {
            case "venom" -> {
                Vector pull = a.getLocation().toVector().subtract(v.getLocation().toVector());
                if (pull.lengthSquared() > 0.01) v.setVelocity(pull.normalize().multiply(0.9).setY(0.3));
                v.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60 + L * 8, 0));
            }
            case "buzul" -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                for (Entity n : v.getNearbyEntities(3, 2, 3))
                    if (n instanceof LivingEntity le && n != a) le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                sp(Particle.SNOWFLAKE, v.getLocation().add(0, 1, 0), 30, 1.5, 0.5, 1.5, 0.02);
            }
            default -> {
                if (cool(a, ik(a, "bolt"), 3000)) {
                    v.getWorld().strikeLightningEffect(v.getLocation());
                    e.setDamage(e.getDamage() + 2 + L * 0.5);
                    v.setFireTicks(60);
                }
            }
        }
    }

    // ---- ek guc (hit)
    private void extraHit(Player a, LivingEntity v, ItemStack it, EntityDamageByEntityEvent e) {
        Powers.Def pd = extraOf(it);
        if (pd == null) return;
        switch (pd.type()) {
            case "hit-effect" -> {
                PotionEffectType t = eff(pd.effect());
                if (t != null && rnd.nextDouble() < pd.chance())
                    v.addPotionEffect(new PotionEffect(t, (int) (pd.seconds() * 20), pd.amp()));
            }
            case "hit-fire" -> v.setFireTicks((int) (pd.seconds() * 20));
            case "lifesteal" -> a.setHealth(Math.min(a.getAttribute(Attribute.MAX_HEALTH).getValue(), a.getHealth() + pd.amount()));
            case "bonus-damage" -> e.setDamage(e.getDamage() * (1 + pd.amount()));
            case "lightning" -> {
                if (rnd.nextDouble() < pd.chance() && cool(a, ik(a, "xbolt"), 3000)) {
                    v.getWorld().strikeLightningEffect(v.getLocation());
                    damage(v, pd.amount(), a);
                }
            }
            default -> { }
        }
    }

    // ================================================================ donma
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
        sp(Particle.SNOWFLAKE, v.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.02);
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

    // ================================================================ sag tik: kilic topu, mizrak atilisi
    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        YItem y = YItem.of(hand);
        if (y == null) return;
        boolean sword = y.kind().equals("sword"), spear = y.kind().equals("spear");
        if (!sword && !spear) return;
        if (off(p.getLocation())) { deny(p, "region-disabled"); return; }
        if (prot(p)) { msg(p, "&cKorumadayken özel güçleri kullanamazsınız! Kapatmak için: &b/korumakapat"); return; }
        int L = levelOf(hand);
        FileConfiguration c = getConfig();
        long cdMs = secs(Math.max(c.getDouble("right-click.min-cooldown", 4.0),
                c.getDouble("right-click.base-cooldown", 12.0) - c.getDouble("right-click.per-level", 0.6) * L));
        if (spear) {
            if (!coolMsg(p, ik(p, "dash"), cdMs, "Atılış gücü")) return;
            dash(p, y.theme(), L);
        } else if (!rightClick(p, y, L, cdMs)) {
            return;
        }
        addXp(hand, 1, p);
        p.getInventory().setItemInMainHand(hand);
    }

    // ---- kilic sag tik gucleri
    private String rotTheme(Player a) { return ROT.get(rot.getOrDefault(a.getUniqueId(), 0) % ROT.size()); }

    private void advanceRot(Player p) {
        int n = (rot.getOrDefault(p.getUniqueId(), 0) + 1) % ROT.size();
        rot.put(p.getUniqueId(), n);
        String[] th = Items.THEMES.get(ROT.get(n));
        p.sendActionBar(Items.deco("&6✦ Efsanevi güç sırası: &e" + (th == null ? ROT.get(n) : th[0])));
    }

    private long remain(Player p, String key) {
        Long u = cd.get(p.getUniqueId() + key);
        return u == null ? 0 : Math.max(0, u - System.currentTimeMillis());
    }

    private void tag(Entity en, String theme, int L) {
        en.getPersistentDataContainer().set(projKey, PersistentDataType.STRING, theme + ":" + L);
    }

    private LivingEntity target(Player p, double range) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTraceEntities(eye, eye.getDirection(), range, 0.6,
                en -> en != p && en instanceof LivingEntity && !(en instanceof org.bukkit.entity.ArmorStand));
        if (r == null || !(r.getHitEntity() instanceof LivingEntity le)) return null;
        return le;
    }

    /** true = guc kullanildi. */
    private boolean rightClick(Player p, YItem y, int L, long cdMs) {
        boolean leg = y.theme().equals("legendary");
        String th = leg ? rotTheme(p) : y.theme();
        UUID id = p.getUniqueId();
        boolean fired;
        if (th.equals("cadi") || th.equals("skeleton")) {
            chargeClick(p, L, th);
            return false;
        } else if (th.equals("enderman")) {
            long now = System.currentTimeMillis();
            Long last = lastRc.get(id);
            if (last == null || now - last > 1200) {
                lastRc.put(id, now);
                p.sendActionBar(Items.deco("&5✦ &7Işınlanmak için tekrar sağ tıkla"));
                return false;
            }
            if (now - last < 120) return false;
            lastRc.remove(id);
            if (!coolMsg(p, ik(p, "rc"), cdMs, "Işınlanma")) return false;
            fired = enderPower(p);
        } else if (th.equals("wither") && !leg) {
            fired = witherShots(p, L, cdMs);
        } else {
            LivingEntity t = null;
            if (th.equals("orumcek")) {
                t = target(p, 15);
                if (t == null) { p.sendActionBar(Items.deco("&8✦ &7Bir hedefe bakarak sağ tıkla")); return false; }
            }
            if (!coolMsg(p, ik(p, "rc"), cdMs, "Sağ tık gücü")) return false;
            cast(p, th, L, t);
            fired = true;
        }
        if (fired && leg) advanceRot(p);
        return fired;
    }

    private boolean enderPower(Player p) {
        if (p.isSneaking() && fullSet(p, "enderman")) {
            LivingEntity t = target(p, 25);
            if (t instanceof Player tp && !off(tp.getLocation()) && !prot(tp)) {
                Vector d = p.getLocation().getDirection().setY(0);
                if (d.lengthSquared() < 0.01) d = new Vector(0, 0, 1);
                Location dest = p.getLocation().add(d.normalize().multiply(1.6));
                dest.setYaw(tp.getLocation().getYaw()); dest.setPitch(tp.getLocation().getPitch());
                sp(Particle.PORTAL, tp.getLocation().add(0, 1, 0), 40, 0.3, 0.8, 0.3, 0.3);
                tp.teleport(dest);
                sp(Particle.PORTAL, dest.clone().add(0, 1, 0), 40, 0.3, 0.8, 0.3, 0.3);
                p.getWorld().playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.8f);
                msg(tp, "&5✦ &7Biri seni yanına çekti!");
                return true;
            }
        }
        if (!blink(p)) { msg(p, "&5✦ &7Önünde ışınlanacak boş yer yok."); return false; }
        return true;
    }

    private boolean witherShots(Player p, int L, long cdMs) {
        String ck = ik(p, "wcd"), sk = ik(p, "wshots");
        long rem = remain(p, ck);
        if (rem > 0) {
            p.sendActionBar(Items.deco("&c⏳ &7Wither dolumu: &e" + String.format(Locale.ROOT, "%.1f", rem / 1000.0) + " sn"));
            return false;
        }
        if (!cool(p, ik(p, "wdelay"), 350)) return false;
        int max = Math.min(5, 3 + L / 4);
        int left = Math.min(max, shots.getOrDefault(sk, max));
        cast(p, "wither", L, null);
        left--;
        if (left <= 0) { shots.remove(sk); cool(p, ck, cdMs); p.sendActionBar(Items.deco("&5☠ &7Wither atışı bitti, dolum başladı")); }
        else { shots.put(sk, left); p.sendActionBar(Items.deco("&5☠ &7Wither atışı kalan: &e" + left + "&8/&e" + max)); }
        return true;
    }

    private void cast(Player p, String th, int L, LivingEntity tgt) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World w = p.getWorld();
        switch (th) {
            case "shulker" -> lift(p, th, L, false);
            case "devil" -> lift(p, th, L, true);
            case "orumcek" -> webCast(p, tgt, L);
            case "warden" -> sonic(p, L);
            case "ghast" -> {
                LargeFireball f = p.launchProjectile(LargeFireball.class, dir.clone().multiply(1.2));
                f.setYield(0); f.setIsIncendiary(false); tag(f, th, L);
                w.playSound(eye, Sound.ENTITY_GHAST_SHOOT, 1f, 1f);
            }
            case "wither" -> {
                WitherSkull f = p.launchProjectile(WitherSkull.class, dir.clone().multiply(1.3));
                f.setYield(0); f.setIsIncendiary(false); tag(f, th, L);
                w.playSound(eye, Sound.ENTITY_WITHER_SHOOT, 1f, 1f);
            }
            case "ejderha", "alev" -> {
                DragonFireball f = p.launchProjectile(DragonFireball.class, dir.clone().multiply(1.4));
                f.setYield(0); f.setIsIncendiary(false); tag(f, th, L);
                w.playSound(eye, Sound.ENTITY_ENDER_DRAGON_SHOOT, 0.8f, 1f);
            }
            default -> {
                Snowball b = p.launchProjectile(Snowball.class, dir.clone().multiply(1.6));
                tag(b, th, L);
                trail(b, th);
                switch (th) {
                    case "amethyst" -> w.playSound(eye, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1f, 1.3f);
                    case "ocean" -> w.playSound(eye, Sound.ENTITY_PLAYER_SPLASH, 1f, 1.2f);
                    case "king" -> w.playSound(eye, Sound.ENTITY_EVOKER_CAST_SPELL, 1f, 1f);
                    default -> w.playSound(eye, Sound.ENTITY_ENDER_DRAGON_SHOOT, 0.7f, th.equals("buzul") ? 1.6f : 1.0f);
                }
            }
        }
    }

    private void trail(Entity pr, String theme) {
        Bukkit.getScheduler().runTaskTimer(this, new java.util.function.Consumer<org.bukkit.scheduler.BukkitTask>() {
            int n = 0;
            @Override public void accept(org.bukkit.scheduler.BukkitTask t) {
                if (++n > 80 || !pr.isValid()) { t.cancel(); return; }
                fxSpawn(pr.getLocation(), fxOf(theme), 3, 0.1);
                if (theme.equals("amethyst") && n % 5 == 0) pr.getWorld().playSound(pr.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.4f);
            }
        }, 1L, 1L);
    }

    private void lift(Player p, String th, int L, boolean burn) {
        Location at = p.getLocation();
        World w = at.getWorld();
        w.playSound(at, burn ? Sound.ENTITY_BLAZE_SHOOT : Sound.ENTITY_SHULKER_SHOOT, 1f, 0.8f);
        for (double a = 0; a < Math.PI * 2; a += 0.4) sp(Particle.DUST, at.clone().add(Math.cos(a) * 3, 0.3, Math.sin(a) * 3), 1, 0, 0, 0, 0,
                new Particle.DustOptions(burn ? Color.fromRGB(230, 40, 20) : Color.fromRGB(190, 130, 220), 1.5f));
        for (Entity n : p.getNearbyEntities(6, 4, 6)) {
            if (!(n instanceof LivingEntity le)) continue;
            if (le instanceof Player np && (off(np.getLocation()) || prot(np) || fullSet(np, th))) continue;
            le.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 50 + L * 3, 1));
            if (burn) le.setFireTicks(100 + L * 10);
            sp(burn ? Particle.FLAME : Particle.END_ROD, le.getLocation().add(0, 1, 0), 25, 0.3, 0.8, 0.3, 0.05);
        }
    }

    private void sonic(Player p, int L) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World w = p.getWorld();
        w.playSound(eye, Sound.ENTITY_WARDEN_SONIC_CHARGE, 1f, 1f);
        w.playSound(eye, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.2f, 1f);
        Set<UUID> hit = new HashSet<>();
        for (int i = 1; i <= 22; i++) {
            Location l = eye.clone().add(dir.clone().multiply(i));
            if (!l.getBlock().isPassable()) break;
            if (i % 2 == 0) sp(Particle.SONIC_BOOM, l, 1);
            for (Entity n : w.getNearbyEntities(l, 1.2, 1.2, 1.2)) {
                if (!(n instanceof LivingEntity le) || n == p || !hit.add(n.getUniqueId())) continue;
                if (le instanceof Player np && (off(np.getLocation()) || prot(np) || fullSet(np, "warden"))) continue;
                damage(le, 7 + L * 0.6, p);
                le.setVelocity(dir.clone().multiply(1.0).setY(0.3));
            }
        }
    }

    private void webCast(Player p, LivingEntity t, int L) {
        if (t == null) return;
        if (t instanceof Player tp && (fullSet(tp, "orumcek") || off(tp.getLocation()) || prot(tp))) { msg(p, "&8✦ &7Hedef örümcek ağından etkilenmiyor."); return; }
        int ticks = 80 + L * 4;
        List<org.bukkit.block.Block> mine = new ArrayList<>();
        org.bukkit.block.Block base = t.getLocation().getBlock();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy <= 1; dy++) {
            if (Math.abs(dx) + Math.abs(dz) > 1) continue;
            org.bukkit.block.Block b = base.getRelative(dx, dy, dz);
            if (b.getType() != Material.AIR || off(b.getLocation())) continue;
            b.setType(Material.COBWEB);
            mine.add(b); tempWebs.add(b);
        }
        t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 3));
        p.getWorld().playSound(t.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 1f, 0.7f);
        sp(Particle.SMOKE, t.getLocation().add(0, 1, 0), 30, 0.4, 0.8, 0.4, 0.02);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            for (org.bukkit.block.Block b : mine) { if (tempWebs.remove(b) && b.getType() == Material.COBWEB) b.setType(Material.AIR); }
        }, ticks);
    }

    // ---- basili tutarak atilan guc (yay gibi): su an cadi iksiri
    private double chargeMs(int L) { return Math.max(600, 1400 - L * 50); }

    private void chargeClick(Player p, int L, String kind) {
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        Charge c = charges.get(id);
        if (c == null || now - c.last > 450) {
            long rem = remain(p, ik(p, "cthrow"));
            if (rem > 0) { p.sendActionBar(Items.deco("&c⏳ &7İksir bekleme: &e" + String.format(Locale.ROOT, "%.1f", rem / 1000.0) + " sn")); return; }
            c = new Charge(); c.kind = kind; c.start = now; c.L = L;
            charges.put(id, c);
        }
        c.last = now;
    }

    private void shootArrows(Player p, Charge c) {
        double f = Math.min(1.0, (c.last - c.start) / chargeMs(c.L));
        if (!cool(p, ik(p, "cthrow"), 900)) return;
        boolean triple = rnd.nextDouble() < Math.min(0.6, 0.12 + 0.025 * c.L);
        Vector dir = p.getEyeLocation().getDirection().normalize();
        for (int i = (triple ? -1 : 0); i <= (triple ? 1 : 0); i++) {
            Vector d = dir.clone().rotateAroundY(Math.toRadians(-8 * i));
            org.bukkit.entity.Arrow ar = p.launchProjectile(org.bukkit.entity.Arrow.class, d.multiply(1.0 + 2.6 * f));
            ar.setPickupStatus(org.bukkit.entity.AbstractArrow.PickupStatus.DISALLOWED);
            ar.setDamage(2.0 + 5.0 * f + c.L * 0.3);
            tag(ar, "skeleton", c.L);
            trail(ar, "skeleton");
        }
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_SKELETON_SHOOT, 1f, 0.8f + (float) f * 0.5f);
        YItem hy = YItem.of(p.getInventory().getItemInMainHand());
        if (hy != null && hy.theme().equals("legendary")) advanceRot(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSkelArrow(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof org.bukkit.entity.AbstractArrow ar) || !(e.getEntity() instanceof LivingEntity v)) return;
        if (v instanceof Player vp && fullSet(vp, "skeleton")) { e.setCancelled(true); return; } // iskelet seti oklara bagisik
        String t = ar.getPersistentDataContainer().get(projKey, PersistentDataType.STRING);
        if (t == null || !t.startsWith("skeleton:")) return;
        int L = Integer.parseInt(t.split(":")[1]);
        PotionEffectType[] fx = {PotionEffectType.SLOWNESS, PotionEffectType.POISON, PotionEffectType.WITHER, PotionEffectType.WEAKNESS};
        v.addPotionEffect(new PotionEffect(fx[rnd.nextInt(fx.length)], 50 + L * 5, 0));
    }

    private void releaseCharge(Player p, Charge c) {
        if (c.last - c.start < 250 || off(p.getLocation())) return;
        if (c.kind.equals("skeleton")) { shootArrows(p, c); return; }
        double f = Math.min(1.0, (c.last - c.start) / chargeMs(c.L));
        if (!cool(p, ik(p, "cthrow"), 2500)) return;
        Vector v = p.getEyeLocation().getDirection().normalize().multiply(0.5 + 1.3 * f);
        ThrownPotion tp = p.launchProjectile(ThrownPotion.class, v);
        ItemStack pot = new ItemStack(Material.SPLASH_POTION);
        PotionMeta pm = (PotionMeta) pot.getItemMeta();
        pm.setColor(Color.fromRGB(150, 60, 200));
        int dur = 80 + c.L * 8;
        pm.addCustomEffect(new PotionEffect(PotionEffectType.POISON, dur, 0), true);
        pm.addCustomEffect(new PotionEffect(PotionEffectType.WEAKNESS, dur, 0), true);
        pm.addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, dur, 1), true);
        if (f > 0.8) pm.addCustomEffect(new PotionEffect(PotionEffectType.INSTANT_DAMAGE, 1, 0), true);
        pot.setItemMeta(pm);
        tp.setItem(pot);
        tag(tp, "cadi_potion", c.L);
        trail(tp, "cadi");
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WITCH_THROW, 1f, 1f);
        YItem hy = YItem.of(p.getInventory().getItemInMainHand());
        if (hy != null && hy.theme().equals("legendary")) advanceRot(p);
    }

    @EventHandler
    public void onSplash(PotionSplashEvent e) {
        String t = e.getPotion().getPersistentDataContainer().get(projKey, PersistentDataType.STRING);
        if (t == null || !t.startsWith("cadi_potion")) return;
        for (LivingEntity le : new ArrayList<>(e.getAffectedEntities())) {
            if (le.equals(e.getPotion().getShooter()) || (le instanceof Player pl && (off(pl.getLocation()) || fullSet(pl, "cadi"))))
                e.setIntensity(le, 0);
        }
    }

    // ---- yan etki ve patlama kurallari
    @EventHandler(ignoreCancelled = true)
    public void onPrime(ExplosionPrimeEvent e) {
        if (e.getEntity().getPersistentDataContainer().has(projKey, PersistentDataType.STRING)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (e.getEntity().getPersistentDataContainer().has(projKey, PersistentDataType.STRING)) e.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && e.getFoodLevel() < p.getFoodLevel() && fullSet(p, "zombie")) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        PotionEffect ne = e.getNewEffect();
        if (ne == null) return;
        SetInfo s = setOf(p);
        if (s == null || s.pieces() < 4) return;
        PotionEffectType t = ne.getType();
        boolean imm = switch (s.theme()) {
            case "cadi" -> t.equals(PotionEffectType.POISON) || t.equals(PotionEffectType.WEAKNESS) || t.equals(PotionEffectType.SLOWNESS)
                    || t.equals(PotionEffectType.BLINDNESS) || t.equals(PotionEffectType.WITHER) || t.equals(PotionEffectType.HUNGER)
                    || t.equals(PotionEffectType.NAUSEA) || t.equals(PotionEffectType.DARKNESS) || t.equals(PotionEffectType.MINING_FATIGUE)
                    || t.equals(PotionEffectType.LEVITATION) || t.equals(PotionEffectType.INSTANT_DAMAGE);
            case "zombie" -> t.equals(PotionEffectType.HUNGER);
            case "shulker" -> t.equals(PotionEffectType.LEVITATION);
            case "wither" -> t.equals(PotionEffectType.WITHER);
            case "warden" -> t.equals(PotionEffectType.DARKNESS);
            case "enderman" -> t.equals(PotionEffectType.BLINDNESS);
            case "ocean" -> t.equals(PotionEffectType.NAUSEA) || t.equals(PotionEffectType.SLOWNESS);
            default -> false;
        };
        if (imm) e.setCancelled(true);
    }

    // ---- 2 tick'te bir: basili tutma, orumcek seti
    private void fastTick() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Charge>> it = charges.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Charge> en = it.next();
            Charge c = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !p.isOnline()) { it.remove(); continue; }
            if (now - c.last > 380) { it.remove(); releaseCharge(p, c); continue; }
            int n = (int) Math.min(10, 10 * (now - c.start) / chargeMs(c.L));
            p.sendActionBar(Items.deco("&5Atış gücü &8[&d" + "█".repeat(n) + "&7" + "█".repeat(10 - n) + "&8]"));
        }
        for (Iterator<Map.Entry<org.bukkit.block.Block, Long>> it = webBack.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<org.bukkit.block.Block, Long> en = it.next();
            if (en.getValue() > now) continue;
            org.bukkit.block.Block b = en.getKey();
            boolean near = false;
            for (Player q : b.getWorld().getNearbyPlayers(b.getLocation().add(0.5, 0.5, 0.5), 1.6))
                if (fullSet(q, "orumcek")) { near = true; break; }
            if (near) { en.setValue(now + 1000); continue; }
            if (b.getType() == Material.AIR) b.setType(Material.COBWEB);
            it.remove();
        }
        boolean climb = getConfig().getBoolean("orumcek.wall-climb", true), webImm = getConfig().getBoolean("orumcek.web-immunity", true);
        if (!climb && !webImm) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead() || !fullSet(p, "orumcek") || off(p.getLocation())) continue;
            if (webImm) {
                for (org.bukkit.block.Block b : List.of(p.getLocation().getBlock(), p.getEyeLocation().getBlock())) {
                    if (b.getType() != Material.COBWEB) continue;
                    b.setType(Material.AIR);
                    webBack.put(b, now + 4000);
                }
            }
            if (climb && !p.isGliding() && !p.isInsideVehicle() && !p.isFlying() && !p.isSneaking()) {
                Location l = p.getLocation();
                Vector d = l.getDirection().setY(0);
                if (d.lengthSquared() < 0.01 || l.getPitch() > 35) continue;
                d.normalize().multiply(0.65);
                org.bukkit.block.Block f1 = l.clone().add(d).getBlock(), f2 = l.clone().add(d).add(0, 1, 0).getBlock();
                if (!f1.isPassable() || !f2.isPassable()) {
                    Vector v = p.getVelocity();
                    p.setVelocity(new Vector(v.getX(), 0.24, v.getZ()));
                    p.setFallDistance(0f);
                }
            }
        }
    }


    private void dash(Player p, String theme, int L) {
        Vector dir = p.getEyeLocation().getDirection().setY(0.15).normalize().multiply(1.3 + L * 0.05);
        p.setVelocity(dir);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PHANTOM_SWOOP, 1f, 1.1f);
        Set<UUID> hit = new HashSet<>();
        Bukkit.getScheduler().runTaskTimer(this, new java.util.function.Consumer<org.bukkit.scheduler.BukkitTask>() {
            int n = 0;
            @Override public void accept(org.bukkit.scheduler.BukkitTask t) {
                if (++n > 8 || !p.isOnline()) { t.cancel(); return; }
                Particle part = partOf(theme);
                sp(part, p.getLocation().add(0, 1, 0), 10, 0.3, 0.4, 0.3, 0.02);
                for (Entity en : p.getNearbyEntities(2, 1.5, 2)) {
                    if (!(en instanceof LivingEntity le) || !hit.add(en.getUniqueId())) continue;
                    damage(le, 3 + L * 0.5, p);
                    switch (theme) {
                        case "venom" -> le.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 80 + L * 10, 1));
                        case "buzul" -> le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 2));
                        case "legendary" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0)); le.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 0)); }
                        case "king" -> le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 2));
                        default -> le.setFireTicks(80 + L * 10);
                    }
                }
            }
        }, 2L, 2L);
    }

    @EventHandler
    public void onProjectile(ProjectileHitEvent e) {
        String tag = e.getEntity().getPersistentDataContainer().get(projKey, PersistentDataType.STRING);
        if (tag == null) return;
        String[] sp = tag.split(":");
        String theme = sp[0];
        if (theme.equals("cadi_potion") || e.getEntity() instanceof org.bukkit.entity.AbstractArrow) return;
        int L = Integer.parseInt(sp[1]);
        boolean fb = e.getEntity() instanceof Fireball;
        if (fb) e.setCancelled(true); // vanilla patlama / yangin / lav bulutu olmasin
        try {
            projHit(e, theme, L);
        } finally {
            if (fb) e.getEntity().remove();
        }
    }

    private void projHit(ProjectileHitEvent e, String theme, int L) {
        Location at = e.getHitEntity() != null ? e.getHitEntity().getLocation() : e.getEntity().getLocation();
        if (off(at)) return;
        Player shooter = e.getEntity().getShooter() instanceof Player p ? p : null;
        double dmg = 3 + L * 0.6, r = 2.5 + 0.1 * L;
        for (Entity n : at.getWorld().getNearbyEntities(at, r, r, r)) {
            if (!(n instanceof LivingEntity le) || n == shooter) continue;
            if (n instanceof Player np && (off(np.getLocation()) || prot(np) || fullSet(np, theme))) continue;
            damage(le, dmg, shooter);
            switch (theme) {
                case "alev" -> le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 2));
                case "buzul" -> {
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60 + L * 6, 3));
                    if (L >= 5) freeze(le, 40 + L * 4, shooter);
                }
                case "venom" -> {
                    le.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 80 + L * 10, 1));
                    le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60, 0));
                }
                case "amethyst" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0)); le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0)); }
                case "zombie" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 120, 1)); le.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60, 0)); }
                case "orumcek" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 3)); le.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60, 0)); }
                case "cadi" -> curse(le, L);
                case "warden" -> le.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 100, 0));
                case "shulker" -> le.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 40, 1));
                case "ejderha" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 2)); le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 40, 0)); }
                case "creeper" -> knock(le, at, 1.0);
                case "devil" -> le.setFireTicks(100);
                case "golem" -> { knock(le, at, 0.8); le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1)); }
                case "ocean" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1)); le.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 80, 0)); }
                case "wither" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60, 1)); le.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0)); }
                case "ghast" -> knock(le, at, 0.9);
                case "legendary" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0)); le.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 0)); }
                case "king" -> { le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1)); le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 80, 0)); }
                default -> { }
            }
        }
        if (theme.equals("creeper") || theme.equals("ghast")) {
            at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
            sp(Particle.EXPLOSION, at.clone().add(0, 1, 0), 1);
        } else if (theme.equals("warden") || theme.equals("shulker") || theme.equals("zombie") || theme.equals("orumcek")
                || theme.equals("cadi") || theme.equals("amethyst") || theme.equals("ocean") || theme.equals("wither") || theme.equals("legendary") || theme.equals("king")) {
            at.getWorld().playSound(at, soundOf(theme), 0.8f, 1f);
        }
        sp(partOf(theme), at.clone().add(0, 1, 0), 50, r / 2, 0.6, r / 2, 0.05);
    }

    // ================================================================ trident geri donusu
    @EventHandler
    public void onTridentHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Trident t)) return;
        if (YItem.of(t.getItemStack()) == null) return;
        t.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!t.isValid()) return;
            ItemStack back = t.getItemStack();
            Location at = t.getLocation();
            t.remove();
            if (t.getShooter() instanceof Player p && p.isOnline() && !p.isDead()) {
                p.getInventory().addItem(back).values().forEach(r -> p.getWorld().dropItemNaturally(p.getLocation(), r));
                p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RETURN, 1f, 1f);
            } else {
                at.getWorld().dropItemNaturally(at, back);
            }
        }, 8L);
    }

    // ================================================================ aletler
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (areaBusy) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        YItem y = YItem.of(hand);
        if (y == null) return;
        if (y.kind().equals("pickaxe") || y.kind().equals("silkpick") || y.kind().equals("axe") || y.kind().equals("shovel")) {
            addXp(hand, getConfig().getInt("xp.block-break", 1), p);
            Powers.Def pd = extraOf(hand);
            int mr = pd != null && pd.type().equals("mine-area") ? Math.max(1, (int) pd.amount())
                    : (y.theme().equals("amethyst") && (y.kind().equals("pickaxe") || y.kind().equals("silkpick") || y.kind().equals("axe") || y.kind().equals("shovel")) ? 1 : 0);
            if (mr > 0 && !p.isSneaking()) mineArea(p, e.getBlock(), hand, mr);
            p.getInventory().setItemInMainHand(hand);
        }
    }

    /** Kirilan blogun etrafinda (2r+1)x(2r+1) alan kazar. Koruma eklentileri (WorldGuard block-break) BlockBreakEvent ile kontrol edilir. */
    private void mineArea(Player p, Block origin, ItemStack tool, int r) {
        if (off(origin.getLocation()) || Regions.inAny(origin.getLocation(), mineOff, getLogger())) { deny(p, "mine-disabled"); return; }
        BlockFace face = null;
        RayTraceResult hit = p.rayTraceBlocks(7.0);
        if (hit != null && origin.equals(hit.getHitBlock())) face = hit.getHitBlockFace();
        if (face == null) {
            float pitch = p.getLocation().getPitch();
            face = pitch > 55 ? BlockFace.UP : pitch < -55 ? BlockFace.DOWN : p.getFacing().getOppositeFace();
        }
        boolean vertical = face == BlockFace.UP || face == BlockFace.DOWN;
        boolean ns = face == BlockFace.NORTH || face == BlockFace.SOUTH;
        for (int i = -r; i <= r; i++) {
            for (int j = -r; j <= r; j++) {
                if (i == 0 && j == 0) continue;
                Block b = vertical ? origin.getRelative(i, 0, j) : ns ? origin.getRelative(i, j, 0) : origin.getRelative(0, j, i);
                if (!mineable(b, tool) || Regions.inAny(b.getLocation(), mineOff, getLogger())) continue;
                areaBusy = true;
                try {
                    BlockBreakEvent ev = new BlockBreakEvent(b, p);
                    Bukkit.getPluginManager().callEvent(ev);
                    if (!ev.isCancelled()) b.breakNaturally(tool);
                } finally {
                    areaBusy = false;
                }
            }
        }
    }

    private boolean mineable(Block b, ItemStack tool) {
        Material t = b.getType();
        if (t.isAir() || b.isLiquid() || t == Material.BEDROCK || t == Material.BARRIER || t == Material.SPAWNER) return false;
        if (t.getHardness() < 0) return false;
        if (b.getState() instanceof Container) return false;
        return b.isPreferredTool(tool);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrops(BlockDropItemEvent e) {
        YItem y = YItem.of(e.getPlayer().getInventory().getItemInMainHand());
        if (y == null || !y.kind().equals("pickaxe") || !y.theme().equals("alev")) return;
        if (smelt == null) {
            smelt = new HashMap<>();
            Iterator<Recipe> it = Bukkit.recipeIterator();
            while (it.hasNext()) {
                if (it.next() instanceof FurnaceRecipe fr && fr.getInputChoice() instanceof RecipeChoice.MaterialChoice mc)
                    for (Material m : mc.getChoices()) smelt.putIfAbsent(m, fr.getResult());
            }
        }
        for (Item i : e.getItems()) {
            ItemStack s = i.getItemStack();
            String n = s.getType().name();
            if (!(n.endsWith("_ORE") || n.startsWith("RAW_") || n.equals("SAND") || n.equals("COBBLESTONE") || n.equals("ANCIENT_DEBRIS"))) continue;
            ItemStack r = smelt.get(s.getType());
            if (r == null) continue;
            ItemStack out = r.clone();
            out.setAmount(r.getAmount() * s.getAmount());
            i.setItemStack(out);
        }
    }

    // ------------------------------------------------------------ partikuller
    private record Fx(Particle a, Particle b, int r, int g, int bl) {}
    private final Map<UUID, Location> lastPos = new HashMap<>();
    private int fxN = 0;

    private Fx fxOf(String t) {
        return switch (t) {
            case "venom" -> new Fx(Particle.WITCH, null, 60, 200, 60);
            case "buzul" -> new Fx(Particle.SNOWFLAKE, null, 150, 220, 255);
            case "alev" -> new Fx(Particle.FLAME, Particle.SMOKE, 255, 130, 30);
            case "skeleton" -> new Fx(Particle.SOUL_FIRE_FLAME, Particle.SMOKE, 150, 80, 230);
            case "amethyst" -> new Fx(Particle.END_ROD, null, 200, 110, 255);
            case "zombie" -> new Fx(Particle.HAPPY_VILLAGER, null, 80, 120, 60);
            case "orumcek" -> new Fx(Particle.SMOKE, null, 170, 20, 30);
            case "enderman" -> new Fx(Particle.PORTAL, null, 170, 60, 255);
            case "cadi" -> new Fx(Particle.WITCH, null, 150, 60, 200);
            case "warden" -> new Fx(Particle.SCULK_SOUL, null, 20, 170, 190);
            case "shulker" -> new Fx(Particle.END_ROD, Particle.PORTAL, 190, 130, 220);
            case "ejderha" -> new Fx(Particle.PORTAL, null, 130, 40, 210);
            case "creeper" -> new Fx(Particle.HAPPY_VILLAGER, Particle.SMOKE, 80, 230, 60);
            case "devil" -> new Fx(Particle.FLAME, Particle.DRIPPING_LAVA, 230, 30, 30);
            case "golem" -> new Fx(Particle.ENCHANTED_HIT, null, 170, 70, 255);
            case "ocean" -> new Fx(Particle.BUBBLE_POP, Particle.DRIPPING_WATER, 40, 190, 255);
            case "wither" -> new Fx(Particle.SOUL_FIRE_FLAME, Particle.SMOKE, 120, 60, 210);
            case "ghast" -> new Fx(Particle.SOUL, null, 160, 110, 255);
            case "legendary" -> new Fx(Particle.END_ROD, Particle.WAX_ON, 255, 205, 40);
            case "king" -> new Fx(Particle.WAX_ON, Particle.END_ROD, 255, 225, 110);
            default -> new Fx(Particle.WITCH, null, 200, 200, 200);
        };
    }

    private void fxSpawn(Location l, Fx f, int n, double sp) {
        World w = l.getWorld();
        sp(f.a(), l, n, sp, sp, sp, 0.01);
        if (f.b() != null && n > 1) sp(f.b(), l, Math.max(1, n / 2), sp, sp, sp, 0.01);
        sp(Particle.DUST, l, Math.max(1, n / 2), sp, sp, sp, 0, new Particle.DustOptions(Color.fromRGB(f.r(), f.g(), f.bl()), 1.1f));
    }

    private void fxTick() {
        if (!getConfig().getBoolean("particles.enabled", true)) return;
        fxN++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead() || p.getGameMode() == org.bukkit.GameMode.SPECTATOR || p.isInvisible()) continue;
            Location pl = p.getLocation();
            Location prev = lastPos.put(p.getUniqueId(), pl.clone());
            if (off(pl)) continue;
            boolean moving = prev != null && prev.getWorld() == pl.getWorld() && prev.distanceSquared(pl) > 0.012;
            // elde tutulan silah/alet
            YItem hy = YItem.of(p.getInventory().getItemInMainHand());
            if (hy != null && !hy.armor()) {
                Vector dir = p.getEyeLocation().getDirection().normalize();
                Vector right = dir.clone().crossProduct(new Vector(0, 1, 0));
                if (right.lengthSquared() > 0.0001) right.normalize().multiply(0.4);
                Location hl = p.getEyeLocation().add(dir.clone().multiply(0.8)).add(right).subtract(0, 0.45, 0);
                fxSpawn(hl, fxOf(hy.theme()), 2, 0.12);
            }
            // giyilen parcalar
            ItemStack[] ar = p.getInventory().getArmorContents();   // 0 bot, 1 pantolon, 2 gogusluk/elytra, 3 miğfer
            for (int i = 0; i < ar.length; i++) {
                YItem py = YItem.of(ar[i]);
                if (py == null || !py.armor()) continue;
                Fx f = fxOf(py.theme());
                if (py.kind().equals("elytra")) {
                    Vector back = pl.getDirection().setY(0);
                    if (back.lengthSquared() > 0.0001) back.normalize().multiply(-0.5);
                    Location wl = pl.clone().add(0, 1.0, 0).add(back);
                    if (p.isGliding()) fxSpawn(wl, f, 8, 0.45); else fxSpawn(wl, f, 1, 0.3);
                } else if (i == 3) {
                    if (fxN % 2 == 0) fxSpawn(pl.clone().add(0, 2.15, 0), f, 1, 0.25);
                } else if (i == 2) {
                    fxSpawn(pl.clone().add(0, 1.2, 0), f, 1, 0.35);
                } else if (i == 1) {
                    if (moving) fxSpawn(pl.clone().add(0, 0.6, 0), f, 1, 0.3);
                } else {
                    if (moving) fxSpawn(pl.clone().add(0, 0.1, 0), f, 2, 0.25);
                    else if (fxN % 4 == 0) fxSpawn(pl.clone().add(0, 0.1, 0), f, 1, 0.25);
                }
            }
            // tam set yururken ekstra iz
            SetInfo si = setOf(p);
            if (si != null && si.pieces() >= 4 && moving) fxSpawn(pl.clone().add(0, 0.3, 0), fxOf(si.theme()), 3, 0.35);
            if (si != null && si.pieces() >= 4 && moving && si.theme().equals("amethyst") && fxN % 3 == 0)
                pl.getWorld().playSound(pl, Sound.BLOCK_AMETHYST_BLOCK_STEP, 0.6f, 1.2f + rnd.nextFloat() * 0.6f);
        }
    }

    private void tick() {
        FileConfiguration c = getConfig();
        for (Player p : Bukkit.getOnlinePlayers()) {
            ItemStack hand = p.getInventory().getItemInMainHand();
            YItem y = YItem.of(hand);
            if (y != null) {
                int L = levelOf(hand);
                switch (y.kind()) {
                    case "pickaxe", "silkpick" -> {
                        passive(p, PotionEffectType.HASTE, pickHaste(y, L), 60);
                        switch (y.theme()) {
                            case "venom", "orumcek", "enderman", "warden", "wither" -> passive(p, PotionEffectType.NIGHT_VISION, 0, 260);
                            case "devil" -> passive(p, PotionEffectType.FIRE_RESISTANCE, 0, 100);
                            case "golem" -> passive(p, PotionEffectType.RESISTANCE, 0, 60);
                            case "ocean" -> { passive(p, PotionEffectType.WATER_BREATHING, 0, 100); passive(p, PotionEffectType.CONDUIT_POWER, 0, 100); }
                            case "ghast" -> passive(p, PotionEffectType.SLOW_FALLING, 0, 60);
                            case "legendary", "king" -> { passive(p, PotionEffectType.NIGHT_VISION, 0, 260); passive(p, PotionEffectType.SPEED, 0, 60); }
                            case "zombie" -> passive(p, PotionEffectType.SATURATION, 0, 20);
                            case "cadi" -> passive(p, PotionEffectType.WATER_BREATHING, 0, 100);
                            case "shulker" -> passive(p, PotionEffectType.RESISTANCE, 0, 60);
                            case "amethyst", "creeper" -> passive(p, PotionEffectType.SPEED, 0, 60);
                            case "ejderha" -> passive(p, PotionEffectType.SPEED, 1, 60);
                            default -> { }
                        }
                    }
                    case "axe" -> passive(p, PotionEffectType.HASTE, Math.min(3, L / 3), 60);
                    case "shovel" -> {
                        passive(p, PotionEffectType.HASTE, Math.min(3, L / 3), 60);
                        switch (y.theme()) {
                            case "venom" -> { passive(p, PotionEffectType.JUMP_BOOST, 1, 60); passive(p, PotionEffectType.SPEED, 0, 60); }
                            case "buzul" -> passive(p, PotionEffectType.SPEED, 1, 60);
                            default -> { passive(p, PotionEffectType.FIRE_RESISTANCE, 0, 100); passive(p, PotionEffectType.SPEED, 0, 60); }
                        }
                    }
                    default -> { }
                }
                selfEffect(p, hand);
            }
            for (ItemStack a : p.getInventory().getArmorContents()) selfEffect(p, a);
            SetInfo s = setOf(p);
            if (s != null && s.pieces() >= 4) {
                switch (s.theme()) {
                    case "venom" -> { p.removePotionEffect(PotionEffectType.POISON); p.removePotionEffect(PotionEffectType.WITHER); }
                    case "buzul" -> { p.setFreezeTicks(0); frozen.remove(p.getUniqueId()); }
                    case "alev", "devil", "legendary" -> { if (p.getFireTicks() > 0) p.setFireTicks(0); }
                    case "golem" -> passive(p, PotionEffectType.RESISTANCE, 0, 60);
                    case "ocean" -> { passive(p, PotionEffectType.WATER_BREATHING, 0, 100); passive(p, PotionEffectType.DOLPHINS_GRACE, p.isInWater() ? 3 : 0, 60); if (p.isInWater()) passive(p, PotionEffectType.SPEED, 1, 60); }
                    case "wither" -> p.removePotionEffect(PotionEffectType.WITHER);
                    case "ghast" -> passive(p, PotionEffectType.SLOW_FALLING, 0, 60);
                    case "orumcek" -> { p.removePotionEffect(PotionEffectType.POISON); passive(p, PotionEffectType.JUMP_BOOST, 1, 60); }
                    case "shulker" -> passive(p, PotionEffectType.SLOW_FALLING, 0, 60);
                    case "warden" -> passive(p, PotionEffectType.NIGHT_VISION, 0, 260);
                    case "amethyst" -> { passive(p, PotionEffectType.SPEED, 0, 60); passive(p, PotionEffectType.JUMP_BOOST, 0, 60); }
                    case "zombie" -> p.removePotionEffect(PotionEffectType.HUNGER);
                    case "skeleton" -> passive(p, PotionEffectType.SPEED, 0, 60);
                    default -> { }
                }
            }
        }
    }

    private void selfEffect(Player p, ItemStack it) {
        Powers.Def pd = extraOf(it);
        if (pd == null || !pd.type().equals("self-effect")) return;
        passive(p, eff(pd.effect()), pd.amp(), pd.effect().equalsIgnoreCase("night_vision") ? 260 : 60);
    }

    // ================================================================ kaynak paketi
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        data.get(e.getPlayer().getUniqueId());
        sendPack(e.getPlayer(), 40L);
        Bukkit.getScheduler().runTaskLater(this, () -> refreshItems(e.getPlayer()), 20L);
    }

    /** Eski esyalara yeni gorunum (item_model, giyilen zirh modeli) uygular. */
    private int refreshItems(Player p) {
        int n = 0;
        for (int i = 0; i <= 40; i++) {
            ItemStack it = p.getInventory().getItem(i);
            if (it == null || !it.hasItemMeta()) continue;
            String id = it.getItemMeta().getPersistentDataContainer().get(Items.ID_KEY, PersistentDataType.STRING);
            Items.Def d = id == null ? null : Items.BY_ID.get(id);
            if (d == null) continue;
            ItemMeta m = it.getItemMeta();
            Items.applyLook(m, d);
            it.setItemMeta(m);
            p.getInventory().setItem(i, it);
            n++;
        }
        return n;
    }

    private boolean bedrock(Player p) {
        String pre = getConfig().getString("bedrock-prefix", ".");
        return !pre.isEmpty() && p.getName().startsWith(pre);
    }

    private void sendPack(Player p, long delay) {
        if (bedrock(p)) return; // Bedrock oyuncular Java paketini kullanamaz (Geyser reddeder)
        FileConfiguration c = getConfig();
        String url = c.getString("resource-pack.url", "");
        if (!c.getBoolean("resource-pack.send-on-join", true) || url.isBlank() || packSha1.isEmpty()) return;
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline())
                p.setResourcePack(packId, url, packSha1, Items.deco("&dYediliNETWORK eşya paketi"), c.getBoolean("resource-pack.force", false));
        }, delay);
    }

    @EventHandler
    public void onPackStatus(PlayerResourcePackStatusEvent e) {
        if (!e.getID().equals(packId) || bedrock(e.getPlayer())) return;
        String st = e.getStatus().name();
        getLogger().info("Kaynak paketi durumu [" + e.getPlayer().getName() + "]: " + st);
        if (st.contains("FAILED") || st.equals("DECLINED") || st.equals("INVALID_URL") || st.equals("DISCARDED"))
            msg(e.getPlayer(), "&cEşya paketi yüklenemedi: &e" + st + " &7(Ayarlar > Sunucu Paketleri; sorun sürerse yetkiliye yaz)");
        else if (st.equals("SUCCESSFULLY_LOADED"))
            e.getPlayer().sendActionBar(Items.deco("&aEşya paketi yüklendi!"));
    }

    // ================================================================ buyuler (market/depo)
    private static final Map<String, String> ENCH_TR = new HashMap<>();
    static {
        String[] p = {"protection:Koruma", "fire_protection:Ateşten Koruma", "feather_falling:Hafif Düşüş", "blast_protection:Patlamadan Koruma",
                "projectile_protection:Okçuluktan Koruma", "respiration:Solunum", "aqua_affinity:Su Afinitesi", "thorns:Dikenler",
                "depth_strider:Derinlik Gezgini", "frost_walker:Buz Yürüyüşü", "binding_curse:Bağlanma Laneti", "soul_speed:Ruh Hızı",
                "swift_sneak:Hızlı Sinsilik", "sharpness:Keskinlik", "smite:Kutsal Darbe", "bane_of_arthropods:Eklembacaklı Belası",
                "knockback:Geri Tepme", "fire_aspect:Ateş Yönü", "looting:Yağma", "sweeping_edge:Süpürme Kenarı", "efficiency:Verimlilik",
                "silk_touch:İpek Dokunuş", "unbreaking:Sağlamlık", "fortune:Servet", "power:Güç", "punch:Yumruk", "flame:Alev",
                "infinity:Sonsuzluk", "luck_of_the_sea:Denizin Şansı", "lure:Cazibe", "loyalty:Sadakat", "impaling:Delme",
                "riptide:Akıntı", "channeling:Yıldırım Çağırma", "multishot:Çoklu Atış", "quick_charge:Hızlı Dolum", "piercing:Delici",
                "density:Yoğunluk", "breach:Gedik", "wind_burst:Rüzgar Patlaması", "mending:Onarım", "vanishing_curse:Yok Olma Laneti",
                "lunge:Atılma"};
        for (String x : p) { int i = x.indexOf(':'); ENCH_TR.put(x.substring(0, i), x.substring(i + 1)); }
    }

    private List<Enchantment> enchants() {
        if (enchList == null) {
            enchList = new ArrayList<>();
            for (Enchantment e : Registry.ENCHANTMENT) enchList.add(e);
            enchList.sort((a, b) -> enchName(a).compareToIgnoreCase(enchName(b)));
        }
        return enchList;
    }

    private Enchantment enchantOf(String id) {
        if (id == null || !id.startsWith("e:")) return null;
        return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(id.substring(2)));
    }

    private String enchName(Enchantment e) {
        String k = e.getKey().getKey();
        String tr = ENCH_TR.get(k);
        if (tr != null) return tr;
        StringBuilder sb = new StringBuilder();
        for (String w : k.split("_")) sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
        return sb.toString().trim();
    }

    private long enchPrice(Enchantment e) {
        String k = e.getKey().getKey();
        FileConfiguration c = getConfig();
        if (c.contains("enchants.price-overrides." + k)) return c.getLong("enchants.price-overrides." + k);
        return c.getLong("enchants.price-per-level", 600) * Math.max(1, e.getMaxLevel());
    }

    private record Entry(String id, String name, String desc, long price, int owned) {}

    /** Marketteki satirlar: 0 = ek gucler, 1 = buyuler. */
    private List<Entry> marketEntries(int cat, Data.PD d) {
        List<Entry> out = new ArrayList<>();
        if (cat == 0) {
            for (Powers.Def pd : powers.all.values())
                out.add(new Entry(pd.id(), pd.name(), pd.desc() + " &8(uygun: " + String.join(", ", pd.applies()) + ")", pd.price(), d.depot.getOrDefault(pd.id(), 0)));
        } else {
            for (Enchantment e : enchants())
                out.add(new Entry("e:" + e.getKey().getKey(), enchName(e), "Uygun eşyaya en yüksek seviyede (" + Math.max(1, e.getMaxLevel()) + ") eklenir.", enchPrice(e),
                        d.depot.getOrDefault("e:" + e.getKey().getKey(), 0)));
        }
        return out;
    }

    // ================================================================ GUI
    private ItemStack icon(Material m, String name, String... lines) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Items.deco(name));
        List<Component> l = new ArrayList<>();
        for (String s : lines) l.add(Items.deco(s));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    private String bar(double f) {
        int n = 20, on = (int) Math.round(f * n);
        return "&a" + "▌".repeat(Math.max(0, on)) + "&7" + "▌".repeat(Math.max(0, n - on));
    }

    void openMain(Player p) {
        Gui g = new Gui(Gui.T.MAIN, 27, "&8YediliNETWORK &5Seviye", -1);
        Data.PD d = data.get(p.getUniqueId());
        int L = playerLevel(d.xp);
        long cur = xpForLevel(L), nxt = xpForLevel(L + 1);
        boolean max = L >= getConfig().getInt("player.max-level", 100);
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        sm.setOwningPlayer(p);
        sm.displayName(Items.deco("&e" + p.getName()));
        sm.lore(List.of(
                Items.deco("&7Seviye: &e" + L + (max ? " &8(MAX)" : "")),
                Items.deco(max ? "&7XP: &b" + Data.fmt(d.xp) : bar((double) (d.xp - cur) / Math.max(1, nxt - cur)) + " &8" + Data.fmt(d.xp - cur) + "/" + Data.fmt(nxt - cur)),
                Items.deco("&7Kill: &a" + Data.fmt(d.kills) + " &8| &7Ölüm: &c" + Data.fmt(d.deaths)),
                Items.deco("&7Oynama süresi: &e" + (d.playMin / 60) + " sa " + (d.playMin % 60) + " dk"),
                Items.deco("&7Para: &6" + Data.fmt(d.coins))));
        head.setItemMeta(sm);
        g.getInventory().setItem(11, head);
        g.getInventory().setItem(13, icon(Material.NETHERITE_SWORD, "&d✦ Eşyalarım & Ek Güçler", "&7Üzerindeki özel eşyaların", "&7seviyelerini gör, ek güç tak.", "", "&eTıkla"));
        g.getInventory().setItem(15, icon(Material.EMERALD, "&a⛃ Güç Marketi", "&7Paranla yeni ek güçler satın al.", "&7Paran: &6" + Data.fmt(d.coins), "", "&eTıkla"));
        g.getInventory().setItem(22, icon(Material.GOLD_INGOT, "&6Para: " + Data.fmt(d.coins), "&7Tam: &e" + d.coins));
        p.openInventory(g.getInventory());
    }

    void openItems(Player p) {
        Gui g = new Gui(Gui.T.ITEMS, 54, "&8Eşyalarım &7(tıkla: ek güç)", -1);
        int gs = 0;
        for (int i = 0; i <= 40 && gs < 45; i++) {
            ItemStack it = p.getInventory().getItem(i);
            YItem y = YItem.of(it);
            if (y == null) continue;
            ItemStack show = it.clone();
            ItemMeta m = show.getItemMeta();
            List<Component> lore = m.lore() == null ? new ArrayList<>() : new ArrayList<>(m.lore());
            lore.add(Items.deco(""));
            lore.add(Items.deco("&e▶ Tıkla: ek güç ayarla"));
            m.lore(lore);
            show.setItemMeta(m);
            g.getInventory().setItem(gs, show);
            g.map[gs++] = i;
        }
        if (gs == 0) g.getInventory().setItem(22, icon(Material.BARRIER, "&cÜzerinde özel eşya yok", "&7Envanterinde YediliBox eşyası olmalı."));
        g.getInventory().setItem(49, icon(Material.ARROW, "&7Geri"));
        p.openInventory(g.getInventory());
    }

    void openPick(Player p, int slot, int page) {
        ItemStack it = p.getInventory().getItem(slot);
        YItem y = YItem.of(it);
        if (y == null) { openItems(p); return; }
        Gui g = new Gui(Gui.T.PICK, 54, "&8Ek Güç & Büyü Seç", slot);
        g.page = page;
        g.getInventory().setItem(4, it.clone());
        Data.PD d = data.get(p.getUniqueId());
        Powers.Def cur = extraOf(it);
        g.getInventory().setItem(45, icon(Material.RED_STAINED_GLASS_PANE, "&cEk gücü çıkar", cur == null ? "&7Takılı ek güç yok." : "&7Çıkarınca &f" + cur.name() + " &7depoya döner."));
        g.getInventory().setItem(46, icon(Material.BARRIER, "&cBüyüleri sıfırla", "&7Eşyadaki büyüleri kaldırır,", "&7tomarlar depoya geri döner."));
        List<Entry> owned = new ArrayList<>();
        for (Powers.Def pd : powers.forKind(y.kind())) {
            int have = d.depot.getOrDefault(pd.id(), 0);
            if (have > 0) owned.add(new Entry(pd.id(), pd.name(), pd.desc(), pd.price(), have));
        }
        for (Enchantment e : enchants()) {
            String id = "e:" + e.getKey().getKey();
            int have = d.depot.getOrDefault(id, 0);
            if (have > 0 && e.canEnchantItem(it)) owned.add(new Entry(id, enchName(e) + " (büyü)", "Eşyaya en yüksek seviyede (" + e.getMaxLevel() + ") eklenir.", 0, have));
        }
        int per = 36, pages = Math.max(1, (owned.size() + per - 1) / per);
        g.page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < per; i++) {
            int idx = g.page * per + i;
            if (idx >= owned.size()) break;
            Entry en = owned.get(idx);
            boolean ench = en.id().startsWith("e:");
            g.getInventory().setItem(9 + i, icon(ench ? Material.ENCHANTED_BOOK : Material.BOOK, "&d" + en.name() + " &8x" + en.owned(), "&7" + en.desc(), "", "&eTıkla: bu eşyaya uygula",
                    !ench && cur != null ? "&8(Takılı olan &f" + cur.name() + " &8depoya düşer)" : ""));
            g.ids[9 + i] = en.id();
        }
        if (owned.isEmpty()) g.getInventory().setItem(22, icon(Material.BARRIER, "&cDepoda uygun ek güç/büyü yok", "&7Güç Marketi'nden satın alabilirsin."));
        if (g.page > 0) g.getInventory().setItem(47, icon(Material.ARROW, "&7Önceki sayfa"));
        if (g.page < pages - 1) g.getInventory().setItem(51, icon(Material.ARROW, "&7Sonraki sayfa"));
        g.getInventory().setItem(49, icon(Material.ARROW, "&7Geri"));
        p.openInventory(g.getInventory());
    }

    void openMarket(Player p, int cat, int page) {
        Gui g = new Gui(Gui.T.MARKET, 54, cat == 0 ? "&8Güç Marketi &7(ek güçler)" : "&8Güç Marketi &7(büyüler)", -1);
        Data.PD d = data.get(p.getUniqueId());
        List<Entry> list = marketEntries(cat, d);
        int per = 45, pages = Math.max(1, (list.size() + per - 1) / per);
        g.cat = cat;
        g.page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < per; i++) {
            int idx = g.page * per + i;
            if (idx >= list.size()) break;
            Entry en = list.get(idx);
            g.getInventory().setItem(i, icon(cat == 0 ? Material.BOOK : Material.ENCHANTED_BOOK, "&d" + en.name(), "&7" + en.desc(),
                    "&7Fiyat: &6" + Data.fmt(en.price()), "&7Depoda: &e" + en.owned(), "", "&eTıkla: satın al"));
            g.ids[i] = en.id();
        }
        if (g.page > 0) g.getInventory().setItem(45, icon(Material.ARROW, "&7Önceki sayfa"));
        if (g.page < pages - 1) g.getInventory().setItem(53, icon(Material.ARROW, "&7Sonraki sayfa"));
        g.getInventory().setItem(47, icon(cat == 0 ? Material.ENCHANTED_BOOK : Material.BOOK, cat == 0 ? "&dBüyülere geç" : "&dEk güçlere geç", "&7Sayfa " + (g.page + 1) + "/" + pages));
        g.getInventory().setItem(48, icon(Material.GOLD_INGOT, "&6Paran: " + Data.fmt(d.coins)));
        g.getInventory().setItem(49, icon(Material.ARROW, "&7Geri"));
        p.openInventory(g.getInventory());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Gui) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Gui g)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getInventory()) return;
        int s = e.getRawSlot();
        if (s < 0 || s >= 54) return;
        switch (g.type) {
            case MAIN -> { if (s == 13) openItems(p); else if (s == 15) openMarket(p, 0, 0); }
            case ITEMS -> {
                if (s == 49) openMain(p);
                else if (g.map[s] >= 0) openPick(p, g.map[s], 0);
            }
            case PICK -> clickPick(p, g, s);
            case MARKET -> clickMarket(p, g, s);
            case BANK -> clickBank(p, g, s);
            case AH, AH_CONFIRM, AH_CANCEL, AH_OWN -> clickAh(p, g, s);
            case KEYS -> clickKeys(p, g, s);
            case KIT_MAIN -> {
                String k = g.ids[s];
                if (k == null) return;
                if (k.equals("__rutbe")) openKitRutbe(p); else kitClaim(p, k);
            }
            case KIT_RUTBE -> {
                String k = g.ids[s];
                if (k == null) return;
                if (k.equals("__back")) openKit(p); else kitClaim(p, k);
            }
            case WARPS -> { if (g.ids[s] != null) { p.closeInventory(); warpGo(p, g.ids[s]); } }
            case FFA -> { if (s >= 0 && s < 54 && g.ids[s] != null) { p.closeInventory(); openFfaConfirm(p, g.ids[s]); } }
            case FFA_CONFIRM -> {
                if (s == 11) { p.closeInventory(); startFfaTeleport(p, g.arg); }
                else if (s == 15) { p.closeInventory(); msg(p, "&cIşınlanma işlemi iptal edildi."); }
            }
        }
    }

    private void clickPick(Player p, Gui g, int s) {
        if (s == 49) { openItems(p); return; }
        if (s == 47) { openPick(p, g.invSlot, g.page - 1); return; }
        if (s == 51) { openPick(p, g.invSlot, g.page + 1); return; }
        ItemStack it = p.getInventory().getItem(g.invSlot);
        YItem y = YItem.of(it);
        if (y == null) { openItems(p); return; }
        Data.PD d = data.get(p.getUniqueId());
        Powers.Def cur = extraOf(it);
        if (s == 45) {
            if (cur == null) return;
            d.depot.merge(cur.id(), 1, Integer::sum);
            setPower(it, null);
            p.getInventory().setItem(g.invSlot, it);
            msg(p, "&7Ek güç çıkarıldı: &f" + cur.name());
            openPick(p, g.invSlot, g.page);
        } else if (s == 46) {
            ItemMeta m = it.getItemMeta();
            int n = 0;
            for (Enchantment en : new ArrayList<>(m.getEnchants().keySet())) {
                d.depot.merge("e:" + en.getKey().getKey(), 1, Integer::sum);
                m.removeEnchant(en);
                n++;
            }
            it.setItemMeta(m);
            p.getInventory().setItem(g.invSlot, it);
            msg(p, n == 0 ? "&7Eşyada büyü yok." : "&a" + n + " büyü kaldırıldı, tomarlar depoya döndü.");
            openPick(p, g.invSlot, g.page);
        } else if (g.ids[s] != null) {
            String id = g.ids[s];
            if (id.startsWith("e:")) { applyEnchant(p, g, it, id, d); return; }
            Powers.Def pd = powers.all.get(id);
            if (pd == null || !pd.fits(y.kind()) || d.depot.getOrDefault(pd.id(), 0) <= 0) return;
            if (cur != null) d.depot.merge(cur.id(), 1, Integer::sum);
            d.depot.merge(pd.id(), -1, Integer::sum);
            setPower(it, pd.id());
            p.getInventory().setItem(g.invSlot, it);
            msg(p, "&aEk güç takıldı: &d" + pd.name() + (cur != null ? " &7(eski güç depoya döndü: &f" + cur.name() + "&7)" : ""));
            p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1.2f);
            openPick(p, g.invSlot, g.page);
        }
    }

    private void applyEnchant(Player p, Gui g, ItemStack it, String id, Data.PD d) {
        Enchantment en = enchantOf(id);
        if (en == null || d.depot.getOrDefault(id, 0) <= 0) return;
        if (!en.canEnchantItem(it)) { msg(p, "&cBu büyü bu eşyayla uyumlu değil."); return; }
        ItemMeta m = it.getItemMeta();
        int cur = m.getEnchantLevel(en), max = Math.max(1, en.getMaxLevel());
        if (cur >= max) { msg(p, "&cBu büyü zaten en yüksek seviyede."); return; }
        if (cur == 0 && m.hasConflictingEnchant(en)) { msg(p, "&cBu büyü, eşyadaki başka bir büyüyle çakışıyor."); return; }
        m.addEnchant(en, max, true);
        it.setItemMeta(m);
        d.depot.merge(id, -1, Integer::sum);
        p.getInventory().setItem(g.invSlot, it);
        msg(p, "&aBüyü eklendi: &d" + enchName(en) + " &7" + max);
        p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1.2f);
        openPick(p, g.invSlot, g.page);
    }

    private void clickMarket(Player p, Gui g, int s) {
        if (s == 49) { openMain(p); return; }
        if (s == 47) { openMarket(p, 1 - g.cat, 0); return; }
        if (s == 45) { openMarket(p, g.cat, g.page - 1); return; }
        if (s == 53) { openMarket(p, g.cat, g.page + 1); return; }
        if (s >= 45 || g.ids[s] == null) return;
        String id = g.ids[s];
        Data.PD d = data.get(p.getUniqueId());
        long price;
        String name;
        Enchantment en = enchantOf(id);
        if (en != null) { price = enchPrice(en); name = enchName(en) + " (büyü)"; }
        else {
            Powers.Def pd = powers.all.get(id);
            if (pd == null) return;
            price = pd.price();
            name = pd.name();
        }
        if (d.coins < price) { msg(p, "&cYeterli paran yok. &7Gerekli: &6" + Data.fmt(price)); return; }
        d.coins -= price;
        d.depot.merge(id, 1, Integer::sum);
        msg(p, "&aSatın alındı: &d" + name + " &8| &6-" + Data.fmt(price));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        openMarket(p, g.cat, g.page);
    }

    private void setPower(ItemStack it, String id) {
        ItemMeta m = it.getItemMeta();
        if (id == null) m.getPersistentDataContainer().remove(powKey);
        else m.getPersistentDataContainer().set(powKey, PersistentDataType.STRING, id);
        it.setItemMeta(m);
        rebuildLore(it);
    }

    // ================================================================ komutlar
    private long parseAmount(String s) {
        s = s.toLowerCase(Locale.ROOT).replace(",", ".");
        double mul = 1;
        if (s.endsWith("k")) { mul = 1e3; s = s.substring(0, s.length() - 1); }
        else if (s.endsWith("m")) { mul = 1e6; s = s.substring(0, s.length() - 1); }
        else if (s.endsWith("b")) { mul = 1e9; s = s.substring(0, s.length() - 1); }
        else if (s.endsWith("t")) { mul = 1e12; s = s.substring(0, s.length() - 1); }
        return (long) (Double.parseDouble(s) * mul);
    }

    private OfflinePlayer findPlayer(String name) {
        Player on = Bukkit.getPlayerExact(name);
        if (on != null) return on;
        OfflinePlayer off = Bukkit.getOfflinePlayer(name);
        return off.hasPlayedBefore() ? off : null;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "seviye" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                openMain(p);
            }
            case "partikul" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                Data.PD d = data.get(p.getUniqueId());
                d.noFx = !d.noFx;
                msg(p, d.noFx ? "&7Eşya parçacıkları &cKAPATILDI &7(sadece sen göremezsin). Açmak için tekrar &e/partikul" : "&7Eşya parçacıkları &aAÇILDI&7.");
            }
            case "kit" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                openKit(p);
            }
            case "boxpvp" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                openWarps(p);
            }
            case "rutbe" -> rutbeAdmin(s, a);
            case "rutbecheck" -> rutbeCheck(s, a);
            case "rutbetop" -> rutbeTop(s);
            case "2para" -> giveMoneyPaper(s, a);
            case "pay" -> {
                String[] b = new String[a.length + 1];
                b[0] = "gonder";
                System.arraycopy(a, 0, b, 1, a.length);
                para(s, b);
            }
            case "baltop" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                openBaltop(p);
            }
            case "bounty" -> {
                if (a.length == 0) {
                    if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                    openBounty(p);
                } else if (a[0].equalsIgnoreCase("add")) {
                    if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                    if (a.length < 3) { msg(p, "&cKullanım: &e/bounty add <oyuncu> <miktar>"); return true; }
                    OfflinePlayer t = findPlayer(a[1]);
                    if (t == null) { msg(p, "&cBu oyuncu daha önce sunucuya katılmamış!"); return true; }
                    if (t.getUniqueId().equals(p.getUniqueId())) { msg(p, "&cKendi başına ödül koyamazsın!"); return true; }
                    long amt;
                    try { amt = parseAmount(a[2]); } catch (NumberFormatException ex) { amt = -1; }
                    if (amt == -1 && !a[2].matches("-?[0-9.,]+[kKmMbB]?")) { msg(p, "&cGeçersiz miktar! Örnek: &e5000&c, &e100k&c, &e1M"); return true; }
                    if (amt <= 0) { msg(p, "&cMiktar 0'dan büyük olmalıdır!"); return true; }
                    Data.PD me = data.get(p.getUniqueId());
                    if (me.coins < amt) { msg(p, "&cYetersiz bakiye!"); return true; }
                    me.coins -= amt;
                    Data.PD td = data.get(t.getUniqueId());
                    td.bounty += amt;
                    Bukkit.broadcast(Items.deco(prefix + "&e" + p.getName() + "&7, &c" + t.getName() + " &7oyuncusunun başına &a$" + Data.fmt(amt)
                            + " &7ödül koydu! &8(&7Toplam: &a$" + Data.fmt(td.bounty) + "&8)"));
                } else if (a[0].equalsIgnoreCase("clear")) {
                    if (!s.hasPermission("yedilibox.admin")) { msg(s, "&cYetkin yok!"); return true; }
                    if (a.length < 2) { msg(s, "&cKullanım: &e/bounty clear <oyuncu>"); return true; }
                    OfflinePlayer t = findPlayer(a[1]);
                    if (t == null || data.get(t.getUniqueId()).bounty <= 0) { msg(s, "&cBu oyuncunun başında aktif bir ödül yok."); return true; }
                    data.get(t.getUniqueId()).bounty = 0;
                    msg(s, "&a" + t.getName() + " oyuncusunun başındaki ödül temizlendi.");
                } else {
                    msg(s, "&cKullanım: &e/bounty &7| &e/bounty add <oyuncu> <miktar>");
                }
            }
            case "korumaac" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                Data.PD d = data.get(p.getUniqueId());
                long now = System.currentTimeMillis();
                if (d.protDone) { msg(p, "&c" + protHours() + " saatlik koruma hakkınızı tamamladınız, tekrar koruma açamazsınız!"); return true; }
                if (prot(p)) { msg(p, "&eKorumalarınız zaten şu anda aktif!"); return true; }
                if (d.protEnd == 0) d.protEnd = now + (long) (protHours() * 3600000L);
                if (now >= d.protEnd) { d.protDone = true; d.protActive = false; msg(p, "&c" + protHours() + " saatlik koruma süreniz dolmuştur, artık koruma açamazsınız!"); return true; }
                d.protActive = true;
                msg(p, "&aBaşlangıç koruması &eAKTİF &aedildi!");
                msg(p, "&7Kalan toplam koruma süreniz: &b" + durText(d.protEnd - now));
                msg(p, "&7İstediğiniz zaman &b/korumakapat &7yazarak korumayı kapatabilirsiniz.");
            }
            case "korumakapat" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                Data.PD d = data.get(p.getUniqueId());
                if (!prot(p)) { msg(p, "&cKorumalarınız zaten şu anda kapalı!"); return true; }
                d.protActive = false;
                msg(p, "&cBaşlangıç koruması &eKAPATILDI&c!");
                long left = d.protEnd - System.currentTimeMillis();
                if (left > 0) msg(p, "&7Kalan süreniz (&b" + durText(left) + "&7) bitene kadar &b/korumaac &7yazarak tekrar açabilirsiniz.");
                else { d.protDone = true; msg(p, "&cKoruma süreniz tamamen dolduğu için tekrar açamayacaksınız."); }
            }
            case "korumasifirla" -> {
                if (!s.hasPermission("yedilibox.admin")) { msg(s, "&cBu komutu sadece yetkililer kullanabilir!"); return true; }
                if (a.length < 1) { msg(s, "&cKullanım: &e/korumasifirla <oyuncu-adı> &7ya da &e/korumasifirla hepsi"); return true; }
                if (a[0].equalsIgnoreCase("hepsi")) {
                    for (Data.PD d : data.map.values()) { d.protActive = false; d.protDone = false; d.protEnd = 0; }
                    msg(s, "&aTüm oyuncuların koruma verileri ve süreleri başarıyla sıfırlandı!");
                    return true;
                }
                OfflinePlayer t = findPlayer(a[0]);
                if (t == null) { msg(s, "&cOyuncu bulunamadı!"); return true; }
                Data.PD d = data.get(t.getUniqueId());
                d.protActive = false; d.protDone = false; d.protEnd = 0;
                msg(s, "&e" + t.getName() + " &aisimli oyuncunun koruma hakkı ve süresi tamamen sıfırlandı!");
                if (t.isOnline()) msg(t.getPlayer(), "&aKoruma hakkınız bir yetkili tarafından sıfırlandı. Tekrar &b/korumaac &akullanabilirsiniz!");
            }
            case "ah" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                String sb = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "";
                if (sb.equals("sell") || sb.equals("sat")) {
                    if (a.length < 2) { msg(p, "&cKullanım: &e/ah sell <fiyat>"); return true; }
                    long price;
                    try { price = parseAmount(a[1]); } catch (NumberFormatException ex) { price = -1; }
                    if (price <= 0) { msg(p, "&cFiyat 0'dan büyük olmalıdır! &7(Örn: /ah sell 50k)"); return true; }
                    ItemStack h = p.getInventory().getItemInMainHand();
                    if (h.getType() == Material.AIR) { msg(p, "&cElinizde satılacak bir eşya bulunmuyor!"); return true; }
                    ahSell(p, h, price);
                } else if (sb.equals("ara") || sb.equals("search")) {
                    ahSearching.add(p.getUniqueId());
                    p.closeInventory();
                    msg(p, "&eLütfen aramak istediğiniz eşyanın adını chate yazın &7(İptal için 'iptal' yazın):");
                } else openAh(p, 1);
            }
            case "far" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                openFfa(p);
            }
            case "key" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                openKeys(p);
            }
            case "satinal" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                openBank(p, null, 1);
            }
            case "paratektikla" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                int n = 0;
                ItemStack[] inv = p.getInventory().getStorageContents();
                for (int i = 0; i < inv.length; i++) if (isCashPaper(inv[i])) { n += inv[i].getAmount(); inv[i] = null; }
                if (n <= 0) {
                    msg(p, "&cEnvanterinde bozdurulacak herhangi bir para kağıdı bulunamadı!");
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                } else {
                    p.getInventory().setStorageContents(inv);
                    long total = n * paperValue();
                    data.get(p.getUniqueId()).coins += total;
                    msg(p, "&aBaşarıyla envanterindeki &e" + n + " &aadet kağıdı tek seferde bozdurdun!");
                    msg(p, "&aGüvenli hesabına toplam &e" + total + "$ &aeklendi.");
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                }
            }
            case "eparatektikla" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return true; }
                int n = 0;
                ItemStack[] inv = p.getInventory().getStorageContents();
                for (int i = 0; i < inv.length; i++) if (isMoneyPaper(inv[i])) { n += inv[i].getAmount(); inv[i] = null; }
                if (n <= 0) {
                    msg(p, "&cEnvanterinizde bozdurulacak özel para zümrüdü bulunamadı!");
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                } else {
                    p.getInventory().setStorageContents(inv);
                    long total = n * getConfig().getLong("money.emerald-value", 750);
                    data.get(p.getUniqueId()).coins += total;
                    msg(p, "&aEnvanterinizdeki &e" + n + " &aadet para zümrüdü bozduruldu!");
                    msg(p, "&aHesabınıza toplam &e" + total + "$ &aeklendi.");
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
                }
            }
            case "para" -> para(s, a);
            default -> admin(s, a);
        }
        return true;
    }

    // ---- para zumrudu (eski Skript'in yerine)
    private static final NamespacedKey MONEY_KEY = new NamespacedKey("yedilibox", "paraid");

    private ItemStack moneyPaper(int amount) {
        ItemStack it = new ItemStack(Material.EMERALD, amount);
        ItemMeta m = it.getItemMeta();
        m.displayName(Items.deco("&e&lPARA ALMAK İÇİN SAĞ TIKLA!"));
        m.lore(List.of(Items.deco("&7Değer: &a" + getConfig().getLong("money.emerald-value", 750) + "$")));
        m.addEnchant(Enchantment.UNBREAKING, 3, true);
        m.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
        m.getPersistentDataContainer().set(MONEY_KEY, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    private boolean isMoneyPaper(ItemStack it) {
        if (it == null || it.getType() != Material.EMERALD || !it.hasItemMeta()) return false;
        ItemMeta m = it.getItemMeta();
        if (m.getPersistentDataContainer().has(MONEY_KEY, PersistentDataType.BYTE)) return true;
        return m.hasDisplayName() && PlainTextComponentSerializer.plainText().serialize(m.displayName()).equals("PARA ALMAK İÇİN SAĞ TIKLA!");
    }

    // ---- AFK bolgesi: her dakika para kazandirir (WorldGuard bolge adinda "afk" gecmeli)
    private final Map<UUID, Integer> afk = new HashMap<>();

    @EventHandler
    public void onAfkQuit(PlayerQuitEvent e) { afk.remove(e.getPlayer().getUniqueId()); }

    private void afkTick() {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("afk.enabled", true)) return;
        String needle = c.getString("afk.region-contains", "afk").toLowerCase(Locale.ROOT);
        int interval = Math.max(5, c.getInt("afk.interval-seconds", 60));
        long reward = c.getLong("afk.reward", 5);
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            boolean in = !p.isDead() && Regions.anyContains(p.getLocation(), needle, getLogger());
            Integer left = afk.get(id);
            if (in && left == null) {
                afk.put(id, interval);
                msg(p, "&aAFK Alanına giriş yaptın!");
                msg(p, "&7AFK ödülleri ve anti-kick koruması &aAKTİF&7.");
            } else if (!in && left != null) {
                afk.remove(id);
                msg(p, "&cAFK Alanından çıktın!");
            } else if (in) {
                left--;
                if (left <= 0) {
                    left = interval;
                    data.get(id).coins += reward;
                    msg(p, "&7AFK Alanında kaldığın için &e" + reward + "$ &7kazandın!");
                    if (c.getBoolean("afk.anti-kick", true)) p.teleport(p.getLocation());
                }
                afk.put(id, left);
                p.sendActionBar(Items.deco("&5AFK &8» &7Sıradaki &a" + reward + "$ &7ödülüne: &e" + left + " saniye &7kaldı."));
            }
        }
    }

    // ---- kafa dusurme + para odulu (config "headdrop:")
    private final Map<UUID, Integer> headStreak = new HashMap<>();
    private final Map<String, Long> headCool = new HashMap<>();

    @EventHandler
    public void onHeadDrop(PlayerDeathEvent e) {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("headdrop.enabled", true)) return;
        Player v = e.getEntity(), k = v.getKiller();
        headStreak.put(v.getUniqueId(), 0);
        if (k == null || k.equals(v)) return;
        int streak = headStreak.merge(k.getUniqueId(), 1, Integer::sum);
        String ck = k.getUniqueId() + ":" + v.getUniqueId();
        long now = System.currentTimeMillis();
        Long last = headCool.get(ck);
        if (last != null && now - last < c.getLong("headdrop.cooldown-minutes", 30) * 60000L) return;
        double chance = streak >= c.getInt("headdrop.streak-needed", 10) ? c.getDouble("headdrop.streak-chance", 0.10) : c.getDouble("headdrop.chance", 0.05);
        if (rnd.nextDouble() >= chance) return;
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        sm.setOwningPlayer(v);
        sm.displayName(Items.deco("&c" + v.getName() + " &7adlı oyuncunun kafası"));
        head.setItemMeta(sm);
        v.getWorld().dropItemNaturally(v.getLocation(), head);
        long reward = c.getLong("headdrop.reward", 500000);
        data.get(k.getUniqueId()).coins += reward;
        msg(k, "&aKafa düşürdüğün için hesabına &e$" + String.format(Locale.US, "%,d", reward) + " &aeklendi!");
        Bukkit.broadcast(Items.deco(c.getString("headdrop.broadcast", "&b&lYEDILIBOX &8» &e{killer}&7, &c{victim} &7adlı oyuncunun kafasını &a%{chance} &7şansla kopardı ve &e${reward} &7kazandı! &8(&6Seri: {streak}&8)")
                .replace("{killer}", k.getName()).replace("{victim}", v.getName())
                .replace("{chance}", String.valueOf(Math.round(chance * 100))).replace("{reward}", Data.fmt(reward)).replace("{streak}", String.valueOf(streak))));
        headCool.put(ck, now);
        headStreak.put(k.getUniqueId(), 0);
    }

    // ================================================================ BASLANGIC KORUMASI (/korumaac, /korumakapat, /korumasifirla)
    private double protHours() { return getConfig().getDouble("koruma-time", 6); }

    private String durText(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 3600) + "sa " + (s % 3600 / 60) + "dk " + (s % 60) + "sn";
    }

    /** Oyuncunun korumasi su an acik mi (suresi dolduysa kapatir). */
    boolean prot(Player p) {
        Data.PD d = data.map.get(p.getUniqueId());
        if (d == null || !d.protActive) return false;
        if (System.currentTimeMillis() >= d.protEnd) { d.protActive = false; d.protDone = true; return false; }
        return true;
    }

    private Player playerOf(Entity en) {
        if (en instanceof Player p) return p;
        if (en instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onProtDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player v) || !prot(v)) return;
        e.setCancelled(true);
        if (e instanceof EntityDamageByEntityEvent be) {
            Player a = playerOf(be.getDamager());
            if (a != null && !a.equals(v) && cool(a, "protmsg", 2000)) msg(a, "&cBu oyuncunun koruması açık olduğu için ona saldıramazsınız!");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onProtAttack(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player a = playerOf(e.getDamager());
        if (a == null || a.equals(v) || !prot(a)) return;
        e.setCancelled(true);
        if (cool(a, "protmsg", 2000)) msg(a, "&cKorumadayken başkalarına saldıramazsınız! Kapatmak için: &b/korumakapat");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onProtEffect(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p) || !prot(p) || e.getNewEffect() == null) return;
        PotionEffectType t = e.getNewEffect().getType();
        if (t.equals(PotionEffectType.POISON) || t.equals(PotionEffectType.WEAKNESS) || t.equals(PotionEffectType.SLOWNESS)
                || t.equals(PotionEffectType.BLINDNESS) || t.equals(PotionEffectType.WITHER) || t.equals(PotionEffectType.HUNGER)
                || t.equals(PotionEffectType.NAUSEA) || t.equals(PotionEffectType.DARKNESS) || t.equals(PotionEffectType.MINING_FATIGUE)
                || t.equals(PotionEffectType.LEVITATION) || t.equals(PotionEffectType.INSTANT_DAMAGE) || t.equals(PotionEffectType.GLOWING))
            e.setCancelled(true);
    }

    // ================================================================ IHALE PAZARI (/ah, /ihale)
    private static final class Listing {
        int id; ItemStack item; UUID seller; String sellerName; long price, date; String status = "active";
    }
    private final Map<Integer, Listing> ah = new java.util.LinkedHashMap<>();
    private int ahCounter;
    private final Map<UUID, Integer> ahSort = new HashMap<>();
    private final Map<UUID, String> ahQuery = new HashMap<>();
    private final Set<UUID> ahSearching = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private java.io.File ahFile() { return new java.io.File(getDataFolder(), "auction.yml"); }

    private void ahLoad() {
        ah.clear();
        org.bukkit.configuration.file.YamlConfiguration y = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(ahFile());
        ahCounter = y.getInt("counter", 0);
        org.bukkit.configuration.ConfigurationSection s = y.getConfigurationSection("items");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                org.bukkit.configuration.ConfigurationSection c = s.getConfigurationSection(k);
                Listing l = new Listing();
                l.id = Integer.parseInt(k);
                l.item = ItemStack.deserializeBytes(java.util.Base64.getDecoder().decode(c.getString("item", "")));
                l.seller = UUID.fromString(c.getString("seller", ""));
                l.sellerName = c.getString("name", "?");
                l.price = c.getLong("price");
                l.date = c.getLong("date");
                l.status = c.getString("status", "active");
                ah.put(l.id, l);
                ahCounter = Math.max(ahCounter, l.id);
            } catch (Exception ex) {
                getLogger().warning("Ihale kaydi okunamadi (" + k + "): " + ex);
            }
        }
    }

    private void ahSave() {
        org.bukkit.configuration.file.YamlConfiguration y = new org.bukkit.configuration.file.YamlConfiguration();
        y.set("counter", ahCounter);
        for (Listing l : ah.values()) {
            String b = "items." + l.id;
            y.set(b + ".item", java.util.Base64.getEncoder().encodeToString(l.item.serializeAsBytes()));
            y.set(b + ".seller", l.seller.toString());
            y.set(b + ".name", l.sellerName);
            y.set(b + ".price", l.price);
            y.set(b + ".date", l.date);
            y.set(b + ".status", l.status);
        }
        try { y.save(ahFile()); } catch (java.io.IOException ex) { getLogger().warning("Ihale kaydedilemedi: " + ex); }
    }

    private void ahExpire() {
        long now = System.currentTimeMillis();
        long dur = getConfig().getLong("auction.duration-hours", 36) * 3600000L;
        boolean ch = false;
        for (Iterator<Listing> it = ah.values().iterator(); it.hasNext(); ) {
            Listing l = it.next();
            if (l.status.equals("active") && now - l.date > dur) { l.status = "expired"; ch = true; }
            else if (l.status.equals("sold") && now - l.date > dur + 48 * 3600000L) { it.remove(); ch = true; }
        }
        if (ch) ahSave();
    }

    private String itemName(ItemStack it) {
        ItemMeta m = it.getItemMeta();
        if (m != null && m.hasDisplayName()) return PlainTextComponentSerializer.plainText().serialize(m.displayName());
        return it.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private ItemStack ahDisplay(Listing l, String... extra) {
        ItemStack d = l.item.clone();
        ItemMeta m = d.getItemMeta();
        List<Component> lore = m.hasLore() && m.lore() != null ? new ArrayList<>(m.lore()) : new ArrayList<>();
        for (String s : extra) lore.add(Items.deco(s));
        m.lore(lore);
        d.setItemMeta(m);
        return d;
    }

    private void ahSell(Player p, ItemStack hand, long price) {
        int max = getConfig().getInt("auction.max-listings", 20);
        int mine = 0;
        for (Listing l : ah.values()) if (l.seller.equals(p.getUniqueId()) && l.status.equals("active")) mine++;
        if (mine >= max) { msg(p, "&cEn fazla &e" + max + " &ceşya satışa koyabilirsin."); return; }
        Listing l = new Listing();
        l.id = ++ahCounter;
        l.item = hand.clone();
        l.seller = p.getUniqueId();
        l.sellerName = p.getName();
        l.price = price;
        l.date = System.currentTimeMillis();
        ah.put(l.id, l);
        p.getInventory().setItemInMainHand(null);
        ahSave();
        msg(p, "&aEşyanız &e" + Data.fmt(price) + "$ &afiyatla ihaleye eklendi!");
    }

    void openAh(Player p, int page) {
        ahExpire();
        UUID id = p.getUniqueId();
        String q = ahQuery.get(id);
        List<Listing> act = new ArrayList<>();
        for (Listing l : ah.values()) {
            if (!l.status.equals("active")) continue;
            if (q != null && !itemName(l.item).toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT))) continue;
            act.add(l);
        }
        int mode = ahSort.getOrDefault(id, 3);
        switch (mode) {
            case 1 -> act.sort((x, y) -> Long.compare(x.price, y.price));
            case 2 -> act.sort((x, y) -> Long.compare(y.price, x.price));
            case 4 -> act.sort((x, y) -> Integer.compare(x.id, y.id));
            default -> act.sort((x, y) -> Integer.compare(y.id, x.id));
        }
        int maxPage = Math.max(1, (act.size() + 44) / 45);
        page = Math.max(1, Math.min(maxPage, page));
        Gui g = new Gui(Gui.T.AH, 54, "&8İhale Pazarı - Sayfa " + page, -1);
        g.page = page;
        for (int i = 45; i < 54; i++) g.getInventory().setItem(i, icon(Material.GRAY_STAINED_GLASS_PANE, "&f"));
        for (int i = 0; i < 45; i++) {
            int idx = (page - 1) * 45 + i;
            if (idx >= act.size()) break;
            Listing l = act.get(idx);
            boolean own = l.seller.equals(id);
            g.getInventory().setItem(i, ahDisplay(l, "&7&m-------------------", "&7Satıcı: &e" + l.sellerName,
                    "&7Fiyat: &a" + Data.fmt(l.price) + "$", "&7&m-------------------",
                    own ? "&c[Kendi Eşyanız - İptal etmek için tıklayın]" : "&e[Sol Tık] &aSatın Al / İncele"));
            g.ids[i] = String.valueOf(l.id);
        }
        g.getInventory().setItem(45, page > 1 ? icon(Material.ARROW, "&aÖnceki Sayfa", "&7Sayfa " + (page - 1) + "'e git")
                : icon(Material.RED_STAINED_GLASS_PANE, "&cÖnceki Sayfa Yok"));
        g.getInventory().setItem(53, page < maxPage ? icon(Material.ARROW, "&aSonraki Sayfa", "&7Sayfa " + (page + 1) + "'e git")
                : icon(Material.RED_STAINED_GLASS_PANE, "&cSonraki Sayfa Yok"));
        String[] sn = {"", "Ucuzdan Pahalıya", "Pahalıdan Ucuza", "Yeniden Eskiye", "Eskiden Yeniye"};
        g.getInventory().setItem(47, icon(Material.HOPPER, "&eSıralama: &f" + sn[Math.max(1, Math.min(4, mode))], "&7Tıklayarak sıralamayı değiştirin."));
        g.getInventory().setItem(46, q != null ? icon(Material.PAPER, "&aArama: &e" + q, "&7Tıklayarak aramayı temizleyin.")
                : icon(Material.OAK_SIGN, "&eEşya Ara", "&7Tıklayarak chate kelime yazıp arayın."));
        g.getInventory().setItem(49, icon(Material.CHEST, "&6Eşyalarım & Süresi Dolanlar", "&7Satıştaki, satılan ve süresi dolan eşyalarınızı görün."));
        p.openInventory(g.getInventory());
    }

    void openAhConfirm(Player p, Listing l, int page) {
        Gui g = new Gui(Gui.T.AH_CONFIRM, 27, "&8Satın Alma Onayı", -1);
        g.arg = String.valueOf(l.id); g.page = page;
        for (int i = 0; i < 27; i++) g.getInventory().setItem(i, icon(Material.GRAY_STAINED_GLASS_PANE, "&f"));
        g.getInventory().setItem(13, l.item.clone());
        g.getInventory().setItem(11, icon(Material.LIME_WOOL, "&a&lSATIN AL", "&7Fiyat: &a" + Data.fmt(l.price) + "$", "&7Satıcı: &e" + l.sellerName));
        g.getInventory().setItem(15, icon(Material.RED_WOOL, "&c&lİPTAL ET", "&7Satın almadan vazgeç."));
        p.openInventory(g.getInventory());
    }

    void openAhCancel(Player p, Listing l) {
        Gui g = new Gui(Gui.T.AH_CANCEL, 27, "&8Satış İptal Onayı", -1);
        g.arg = String.valueOf(l.id);
        for (int i = 0; i < 27; i++) g.getInventory().setItem(i, icon(Material.GRAY_STAINED_GLASS_PANE, "&f"));
        g.getInventory().setItem(13, l.item.clone());
        g.getInventory().setItem(11, icon(Material.LIME_WOOL, "&a&lSATIŞTAN KALDIR", "&7Bu eşyayı ihaleden çekip", "&7envanterinize almak istiyor musunuz?"));
        g.getInventory().setItem(15, icon(Material.RED_WOOL, "&c&lVAZGEÇ", "&7Eşya ihalede kalmaya devam etsin."));
        p.openInventory(g.getInventory());
    }

    void openAhOwn(Player p) {
        ahExpire();
        Gui g = new Gui(Gui.T.AH_OWN, 54, "&8Eşyalarım & Süresi Dolanlar", -1);
        int slot = 0;
        for (Listing l : ah.values()) {
            if (!l.seller.equals(p.getUniqueId()) || slot >= 45) continue;
            String[] st = switch (l.status) {
                case "active" -> new String[]{"&7Durum: &aAktif Satışta", "&e[Tıkla] Satıştan Kaldır"};
                case "expired" -> new String[]{"&7Durum: &cSüresi Doldu", "&e[Tıkla] Envanterine Geri Al"};
                default -> new String[]{"&7Durum: &bSatıldı (Tamamlandı)", "&7Bakiyenize para aktarıldı."};
            };
            g.getInventory().setItem(slot, ahDisplay(l, "&7&m-------------------", "&7Fiyat: &a" + Data.fmt(l.price) + "$", st[0], st[1]));
            g.ids[slot++] = String.valueOf(l.id);
        }
        g.getInventory().setItem(49, icon(Material.BARRIER, "&cGeri Dön"));
        p.openInventory(g.getInventory());
    }

    private void giveBack(Player p, ItemStack it) {
        p.getInventory().addItem(it).values().forEach(r -> p.getWorld().dropItemNaturally(p.getLocation(), r));
    }

    private void clickAh(Player p, Gui g, int s) {
        UUID id = p.getUniqueId();
        switch (g.type) {
            case AH -> {
                if (s == 45) { if (g.page > 1) openAh(p, g.page - 1); }
                else if (s == 53) openAh(p, g.page + 1);
                else if (s == 47) {
                    int m = ahSort.getOrDefault(id, 1) + 1;
                    ahSort.put(id, m > 4 ? 1 : m);
                    openAh(p, g.page);
                } else if (s == 46) {
                    if (ahQuery.remove(id) != null) openAh(p, 1);
                    else { ahSearching.add(id); p.closeInventory(); msg(p, "&eLütfen aramak istediğiniz kelimeyi chate yazın &7(İptal için 'iptal' yazın):"); }
                } else if (s == 49) openAhOwn(p);
                else if (s < 45 && g.ids[s] != null) {
                    Listing l = ah.get(Integer.parseInt(g.ids[s]));
                    if (l == null || !l.status.equals("active")) { openAh(p, g.page); return; }
                    if (l.seller.equals(id)) openAhCancel(p, l); else openAhConfirm(p, l, g.page);
                }
            }
            case AH_CONFIRM -> {
                if (s == 15) { openAh(p, g.page); return; }
                if (s != 11) return;
                p.closeInventory();
                Listing l = ah.get(Integer.parseInt(g.arg));
                if (l == null || !l.status.equals("active")) { msg(p, "&cBu eşya artık satışta değil veya başkası tarafından alındı!"); return; }
                if (l.seller.equals(id)) { msg(p, "&cKendi sattığınız eşyayı satın alamazsınız!"); return; }
                Data.PD me = data.get(id);
                if (me.coins < l.price) { msg(p, "&cYetersiz bakiye! Bu eşyayı almak için &e" + Data.fmt(l.price) + "$ &cgerekli."); return; }
                long tax = l.price * Math.max(0, getConfig().getLong("auction.tax-percent", 0)) / 100;
                me.coins -= l.price;
                data.get(l.seller).coins += l.price - tax;
                l.status = "sold";
                l.date = System.currentTimeMillis();
                ahSave();
                giveBack(p, l.item.clone());
                msg(p, "&aBaşarıyla eşyayı &e" + Data.fmt(l.price) + "$ &afiyata satın aldınız!");
                Player sp = Bukkit.getPlayer(l.seller);
                if (sp != null) msg(sp, "&aBir eşyanız ihaleyle &e" + p.getName() + " &atarafından &e" + Data.fmt(l.price) + "$ &afiyata satın alındı!");
            }
            case AH_CANCEL -> {
                if (s == 15) { openAhOwn(p); return; }
                if (s != 11) return;
                p.closeInventory();
                Listing l = ah.get(Integer.parseInt(g.arg));
                if (l == null || !l.status.equals("active") || !l.seller.equals(id)) { msg(p, "&cBu eşya zaten satışta değil!"); return; }
                ah.remove(l.id); ahSave();
                giveBack(p, l.item.clone());
                msg(p, "&aEşyanız satıştan kaldırıldı ve envanterinize teslim edildi!");
            }
            case AH_OWN -> {
                if (s == 49) { openAh(p, 1); return; }
                if (s >= 45 || g.ids[s] == null) return;
                Listing l = ah.get(Integer.parseInt(g.ids[s]));
                if (l == null || !l.seller.equals(id)) return;
                switch (l.status) {
                    case "active" -> openAhCancel(p, l);
                    case "expired" -> {
                        ah.remove(l.id); ahSave();
                        giveBack(p, l.item.clone());
                        msg(p, "&aSüresi dolan eşyanız envanterinize geri eklendi!");
                        openAhOwn(p);
                    }
                    default -> msg(p, "&eBu eşya başarıyla satılmıştır, envantere geri alınamaz.");
                }
            }
            default -> { }
        }
    }

    @EventHandler
    public void onAhChat(io.papermc.paper.event.player.AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (!ahSearching.remove(p.getUniqueId())) return;
        e.setCancelled(true);
        String m = PlainTextComponentSerializer.plainText().serialize(e.message());
        Bukkit.getScheduler().runTask(this, () -> {
            if (!m.equalsIgnoreCase("iptal")) { ahQuery.put(p.getUniqueId(), m); msg(p, "&a'" + m + "' arama filtresi uygulandı."); }
            else msg(p, "&cArama iptal edildi.");
            openAh(p, 1);
        });
    }

    // ---- bounty (basa odul): /bounty, /bounty add <oyuncu> <miktar>, /bounty clear <oyuncu>
    void openBounty(Player p) {
        Gui g = new Gui(Gui.T.BOUNTY, 54, "&8➢ &cArananlar Listesi &8(&4Bounty&8)", -1);
        int[] border = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 17, 18, 26, 27, 35, 36, 44, 45, 46, 47, 48, 50, 51, 52, 53};
        for (int b : border) g.getInventory().setItem(b, blackGlass());
        for (int b : new int[]{1, 2, 3, 5, 6, 7, 46, 47, 51, 52}) g.getInventory().setItem(b, icon(Material.GRAY_STAINED_GLASS_PANE, "&f"));
        g.getInventory().setItem(4, icon(Material.NETHER_STAR, "&e&lBOUNTY SİSTEMİ", "&7Aktif olarak başına ödül konmuş", "&7oyuncuların listesi aşağıdadır.", "", "&eÖdül koymak için:", "&f/bounty add <oyuncu> <miktar>"));
        g.getInventory().setItem(49, icon(Material.BOOK, "&b&lBilgilendirme", "&7Bir oyuncuyu öldürerek", "&7başındaki ödülü kazanabilirsin!", "", "&cÖdüller anında bakiyene eklenir."));
        List<Map.Entry<UUID, Data.PD>> all = new ArrayList<>(data.map.entrySet());
        all.removeIf(en -> en.getValue().bounty <= 0);
        all.sort((x, y) -> Long.compare(y.getValue().bounty, x.getValue().bounty));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
        for (int i = 0; i < slots.length && i < all.size(); i++) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(all.get(i).getKey());
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            sm.setOwningPlayer(op);
            sm.displayName(Items.deco("&c&l" + (op.getName() == null ? "Bilinmeyen Oyuncu" : op.getName())));
            sm.lore(List.of(Items.deco("&8&m------------------------"), Items.deco("&7Konulan Ödül: &a$" + Data.fmt(all.get(i).getValue().bounty)),
                    Items.deco(""), Items.deco("&eÖdülü kapmak için bu oyuncuyu avla!"), Items.deco("&8&m------------------------")));
            head.setItemMeta(sm);
            g.getInventory().setItem(slots[i], head);
        }
        p.openInventory(g.getInventory());
    }

    @EventHandler
    public void onBountyKill(PlayerDeathEvent e) {
        Player v = e.getEntity(), k = v.getKiller();
        if (k == null || k.equals(v)) return;
        Data.PD vd = data.get(v.getUniqueId());
        if (vd.bounty <= 0) return;
        long reward = vd.bounty;
        vd.bounty = 0;
        data.get(k.getUniqueId()).coins += reward;
        Bukkit.broadcast(Items.deco(prefix + "&e" + k.getName() + "&7, &c" + v.getName() + " &7oyuncusunu avladı ve &a$" + Data.fmt(reward) + " &7ödülü kazandı!"));
    }

    // ---- /baltop: en cok parasi olan oyuncular
    void openBaltop(Player p) {
        List<Map.Entry<UUID, Data.PD>> all = new ArrayList<>(data.map.entrySet());
        all.removeIf(en -> en.getValue().coins <= 0);
        all.sort((x, y) -> Long.compare(y.getValue().coins, x.getValue().coins));
        Gui g = new Gui(Gui.T.BALTOP, 45, "&8En Zengin Oyuncular", -1);
        for (int i = 0; i < 45; i++) g.getInventory().setItem(i, blackGlass());
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
        String[] col = {"&6", "&f", "&c"};
        for (int i = 0; i < slots.length && i < all.size(); i++) {
            Map.Entry<UUID, Data.PD> en = all.get(i);
            OfflinePlayer op = Bukkit.getOfflinePlayer(en.getKey());
            String name = op.getName() == null ? "?" : op.getName();
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            sm.setOwningPlayer(op);
            sm.displayName(Items.deco((i < 3 ? col[i] : "&e") + "&l#" + (i + 1) + " &f" + name));
            sm.lore(List.of(Items.deco("&7Para: &6" + Data.fmt(en.getValue().coins)), Items.deco("&8Tam: " + String.format(Locale.US, "%,d", en.getValue().coins))));
            head.setItemMeta(sm);
            g.getInventory().setItem(slots[i], head);
        }
        int rank = 0;
        for (int i = 0; i < all.size(); i++) if (all.get(i).getKey().equals(p.getUniqueId())) { rank = i + 1; break; }
        g.getInventory().setItem(40, icon(Material.NETHER_STAR, "&bSenin sıran: &e" + (rank == 0 ? "-" : "#" + rank),
                "&7Paran: &6" + Data.fmt(data.get(p.getUniqueId()).coins)));
        p.openInventory(g.getInventory());
    }

    // ---- FFA (/far, /ffa): menu, 10 sn geri sayimli isinlanma, oldurme odulu. Ayarlar: config "ffa:"
    private final Map<UUID, Integer> ffaTok = new HashMap<>();
    private int ffaCounter;

    private org.bukkit.configuration.ConfigurationSection arena(String key) {
        return getConfig().getConfigurationSection("ffa.arenas." + key);
    }

    private ItemStack blackGlass() { return icon(Material.BLACK_STAINED_GLASS_PANE, "&f"); }

    void openFfa(Player p) {
        FileConfiguration c = getConfig();
        Gui g = new Gui(Gui.T.FFA, 27, c.getString("ffa.menu-title", "&8[&bVenoFFA&8] &0FFA Seçim Menüsü"), -1);
        for (int i = 0; i < 27; i++) g.getInventory().setItem(i, blackGlass());
        org.bukkit.configuration.ConfigurationSection as = c.getConfigurationSection("ffa.arenas");
        if (as != null) for (String key : as.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection a = as.getConfigurationSection(key);
            int slot = a.getInt("slot", -1);
            if (slot < 0 || slot >= 27) continue;
            Material m = Material.matchMaterial(a.getString("material", "RED_WOOL"));
            List<String> lore = a.getStringList("lore");
            g.getInventory().setItem(slot, icon(m == null ? Material.RED_WOOL : m, a.getString("title", key), lore.toArray(new String[0])));
            g.ids[slot] = key;
        }
        p.openInventory(g.getInventory());
    }

    void openFfaConfirm(Player p, String key) {
        org.bukkit.configuration.ConfigurationSection a = arena(key);
        if (a == null) return;
        Gui g = new Gui(Gui.T.FFA_CONFIRM, 27, getConfig().getString("ffa.confirm-title", "&8[&bYediliFFA&8] &0Onay Menüsü"), -1);
        g.arg = key;
        for (int i = 0; i < 27; i++) g.getInventory().setItem(i, blackGlass());
        g.getInventory().setItem(11, icon(Material.LIME_WOOL, "&a&lONAYLA", "&7Tıkla ve &e" + a.getString("name", key) + " &7dünyasına ışınlan!"));
        g.getInventory().setItem(15, icon(Material.RED_WOOL, "&c&lİPTAL ET", "&7Işınlanmayı iptal et ve menüyü kapat."));
        p.openInventory(g.getInventory());
    }

    private void startFfaTeleport(Player p, String key) {
        org.bukkit.configuration.ConfigurationSection a = arena(key);
        if (a == null) return;
        UUID id = p.getUniqueId();
        int total = Math.max(0, getConfig().getInt("ffa.teleport-seconds", 10));
        int token = ++ffaCounter;
        ffaTok.put(id, token);
        String name = a.getString("name", key), world = a.getString("world", key);
        Location start = p.getLocation().clone();
        p.sendActionBar(Items.deco("&e" + name + " &7dünyasına ışınlanılıyor... &c" + total + "s &7(Hareket etmeyin!)"));
        int[] n = {0};
        Bukkit.getScheduler().runTaskTimer(this, (java.util.function.Consumer<org.bukkit.scheduler.BukkitTask>) t -> {
            Integer cur = ffaTok.get(id);
            if (!p.isOnline() || cur == null || cur != token) { t.cancel(); return; }
            if (!p.getWorld().equals(start.getWorld()) || p.getLocation().distance(start) > 0.5) {
                ffaTok.remove(id);
                msg(p, "&cHareket ettiğiniz için ışınlanma iptal edildi!");
                p.sendActionBar(Items.deco("&cIşınlanma İptal Edildi!"));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                t.cancel();
                return;
            }
            n[0]++;
            int left = total - n[0];
            if (left > 0) {
                p.sendActionBar(Items.deco("&e" + name + " &7dünyasına ışınlanılıyor... &c" + left + "s &7(Hareket etmeyin!)"));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
                return;
            }
            ffaTok.remove(id);
            t.cancel();
            World w = Bukkit.getWorld(world);
            if (w != null) p.teleport(w.getSpawnLocation());
            else Bukkit.dispatchCommand(Bukkit.getConsoleSender(), getConfig().getString("ffa.fallback-command", "mvtp {player} {world}")
                    .replace("{player}", p.getName()).replace("{world}", world));
            msg(p, "&a" + name + " dünyasına başarıyla ışınlandınız!");
            p.sendActionBar(Items.deco("&aIşınlanma Başarılı!"));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
        }, 20L, 20L);
    }

    @EventHandler
    public void onFfaDeath(PlayerDeathEvent e) {
        Player v = e.getEntity(), k = v.getKiller();
        if (k == null || k.equals(v)) return;
        org.bukkit.configuration.ConfigurationSection as = getConfig().getConfigurationSection("ffa.arenas");
        if (as == null) return;
        for (String key : as.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection a = as.getConfigurationSection(key);
            if (!v.getWorld().getName().equalsIgnoreCase(a.getString("world", key))) continue;
            if (rnd.nextDouble() >= a.getDouble("reward-chance", 0)) return;
            long prize = 0;
            for (Map<?, ?> t : a.getMapList("tiers")) {
                double ch = t.get("chance") instanceof Number nn ? nn.doubleValue() : 0;
                if (rnd.nextDouble() < ch) { prize = t.get("prize") instanceof Number pn ? pn.longValue() : 0; break; }
            }
            if (prize <= 0) return;
            data.get(k.getUniqueId()).coins += prize;
            String text = a.getString("broadcast", "&e{killer} &7FFA'da &a${prize} &7ödül kazandı!")
                    .replace("{killer}", k.getName()).replace("{prize}", String.format(Locale.US, "%d", prize));
            Bukkit.broadcast(Items.deco(text));
            k.playSound(k.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            return;
        }
    }

    // ---- key market (/key): tum degerler config.yml "keymarket:" bolumunden
    void openKeys(Player p) {
        FileConfiguration c = getConfig();
        int rows = Math.max(1, Math.min(6, c.getInt("keymarket.rows", 3)));
        Gui g = new Gui(Gui.T.KEYS, rows * 9, c.getString("keymarket.title", "&e&lKey Market"), -1);
        Material fill = Material.matchMaterial(c.getString("keymarket.fill", "GRAY_STAINED_GLASS_PANE"));
        for (int i = 0; i < rows * 9; i++) g.getInventory().setItem(i, icon(fill == null ? Material.GRAY_STAINED_GLASS_PANE : fill, " "));
        org.bukkit.configuration.ConfigurationSection ks = c.getConfigurationSection("keymarket.keys");
        if (ks != null) for (String id : ks.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection k = ks.getConfigurationSection(id);
            int slot = k.getInt("slot", -1);
            if (slot < 0 || slot >= rows * 9) continue;
            Material mat = Material.matchMaterial(k.getString("material", "TRIPWIRE_HOOK"));
            g.getInventory().setItem(slot, icon(mat == null ? Material.TRIPWIRE_HOOK : mat, k.getString("name", id),
                    "&8• &7Fiyat: &a" + String.format(Locale.US, "%,d", k.getLong("price", 1000)) + "$", "", "&aSatın almak için tıkla!"));
            g.ids[slot] = id;
        }
        p.openInventory(g.getInventory());
    }

    private void clickKeys(Player p, Gui g, int s) {
        if (s < 0 || s >= 54 || g.ids[s] == null) return;
        FileConfiguration c = getConfig();
        org.bukkit.configuration.ConfigurationSection k = c.getConfigurationSection("keymarket.keys." + g.ids[s]);
        if (k == null) return;
        p.closeInventory();
        long price = k.getLong("price", 1000);
        Data.PD d = data.get(p.getUniqueId());
        String shown = String.format(Locale.US, "%,d", price);
        if (d.coins < price) {
            msg(p, "&cYeterli miktarda paran yok! &8(Gereken: " + shown + "$)");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        d.coins -= price;
        String keyId = k.getString("id", g.ids[s]);
        String cmd = c.getString("keymarket.command", "crate givekey {id} {player} 1")
                .replace("{id}", keyId).replace("{player}", p.getName());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        msg(p, k.getString("name", keyId) + " &aanahtarı başarıyla satın alındı!");
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    // ---- kagit para + banka menusu (/satinal)
    private static final NamespacedKey CASH_KEY = new NamespacedKey("yedilibox", "nakit");
    private long paperValue() { return getConfig().getLong("money.paper-value", 100); }

    private ItemStack cashPaper(int amount, boolean bought) {
        ItemStack it = new ItemStack(Material.PAPER, amount);
        ItemMeta m = it.getItemMeta();
        m.displayName(Items.deco(bought ? "&a&lNAKİT" : "&e&lPARAYI ALMAK İÇİN SAĞ TIKLA!"));
        m.lore(List.of(Items.deco("&7Değer: &a" + paperValue() + "$")));
        m.addEnchant(Enchantment.UNBREAKING, bought ? 1 : 2, true);
        m.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
        m.getPersistentDataContainer().set(CASH_KEY, PersistentDataType.BYTE, (byte) (bought ? 2 : 1));
        it.setItemMeta(m);
        return it;
    }

    private boolean isCashPaper(ItemStack it) {
        if (it == null || it.getType() != Material.PAPER || !it.hasItemMeta()) return false;
        ItemMeta m = it.getItemMeta();
        String n = m.hasDisplayName() ? PlainTextComponentSerializer.plainText().serialize(m.displayName()) : "";
        if (n.equals("NAKİT")) return false; // banka NAKİT'i sadece takas icindir, bozdurulamaz
        if (m.getPersistentDataContainer().has(CASH_KEY, PersistentDataType.BYTE)) return true;
        return n.equals("PARAYI ALMAK İÇİN SAĞ TIKLA!");
    }

    void openBank(Player p, Gui existing, int amount) {
        int m = Math.max(1, Math.min(64, amount));
        Gui g = existing;
        if (g == null) {
            g = new Gui(Gui.T.BANK, 27, "&8Banka: Nakit Satın Al", -1);
            p.openInventory(g.getInventory());
        }
        g.amount = m;
        long price = m * paperValue();
        org.bukkit.inventory.Inventory inv = g.getInventory();
        for (int i = 0; i < 27; i++) inv.setItem(i, icon(Material.BLACK_STAINED_GLASS_PANE, " "));
        int[] minus = {64, 32, 16, 1}, plus = {2, 16, 32, 64};
        for (int i = 0; i < 4; i++) {
            inv.setItem(9 + i, icon(Material.RED_STAINED_GLASS_PANE, "&c-" + minus[i] + " Adet", "&7Miktarı " + minus[i] + " azaltır."));
            inv.setItem(14 + i, icon(Material.LIME_STAINED_GLASS_PANE, "&a+" + plus[i] + " Adet", "&7Miktarı " + plus[i] + " arttırır."));
        }
        ItemStack show = icon(Material.PAPER, "&a&lNAKİT", "&7Birim Değeri: &a" + paperValue() + "$", "&7Seçilen Miktar: &e" + m,
                "&7Toplam Fiyat: &c" + price + "$", " ", "&7Satın almak için sağ alttaki &ayeşil cama &7tıklayın.");
        ItemMeta sm = show.getItemMeta(); sm.setEnchantmentGlintOverride(true); show.setItemMeta(sm);
        inv.setItem(13, show);
        inv.setItem(21, icon(Material.RED_STAINED_GLASS_PANE, "&c&lİPTAL ET", "&7İşlemi iptal edip menüyü kapatır."));
        inv.setItem(23, icon(Material.LIME_STAINED_GLASS_PANE, "&a&lSATIN AL", "&7Satın Alınacak: &e" + m + " Adet", "&7Toplam Ücret: &c" + price + "$", " ", "&eÖdemeyi onaylamak için tıklayın!"));
    }

    private void clickBank(Player p, Gui g, int s) {
        int m = g.amount;
        switch (s) {
            case 9 -> openBank(p, g, m - 64);
            case 10 -> openBank(p, g, m - 32);
            case 11 -> openBank(p, g, m - 16);
            case 12 -> openBank(p, g, m - 1);
            case 14 -> openBank(p, g, m + 2);
            case 15 -> openBank(p, g, m + 16);
            case 16 -> openBank(p, g, m + 32);
            case 17 -> openBank(p, g, m + 64);
            case 21 -> {
                p.closeInventory();
                msg(p, "&cAlışveriş işlemi iptal edildi.");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            }
            case 23 -> {
                long price = m * paperValue();
                Data.PD d = data.get(p.getUniqueId());
                if (d.coins < price) {
                    msg(p, "&cBunun için yeterli paran yok! &8(Hesabında en az " + price + "$ olmalı)");
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                    return;
                }
                d.coins -= price;
                p.getInventory().addItem(cashPaper(m, true)).values().forEach(r -> p.getWorld().dropItemNaturally(p.getLocation(), r));
                msg(p, "&aHesabından &e" + price + "$ &açekip &e" + m + " &aadet nakit kağıdına dönüştürdün!");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 1f, 1f);
            }
            default -> { }
        }
        if (s >= 9 && s <= 17 && s != 13) p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1f);
    }

    private void giveMoneyPaper(CommandSender s, String[] a) {
        if (!s.hasPermission("yedilibox.admin")) { msg(s, "&cBu komutu sadece yetkililer kullanabilir!"); return; }
        if (a.length < 3 || !a[0].equalsIgnoreCase("give")) { msg(s, "&cKullanım: &e/2para give <oyuncu> <miktar>"); return; }
        Player t = Bukkit.getPlayerExact(a[1]);
        if (t == null) { msg(s, "&cOyuncu çevrimiçi değil."); return; }
        int n;
        try { n = Integer.parseInt(a[2]); } catch (NumberFormatException ex) { n = 0; }
        if (n <= 0) { msg(s, "&cMiktar 0'dan büyük olmalı!"); return; }
        n = Math.min(n, 2304);
        int left = n;
        while (left > 0) {
            int k = Math.min(64, left);
            t.getInventory().addItem(moneyPaper(k)).values().forEach(r -> t.getWorld().dropItemNaturally(t.getLocation(), r));
            left -= k;
        }
        msg(s, "&a" + t.getName() + " &7isimli oyuncuya &e" + n + " &7adet para kağıdı verdin!");
    }

    @EventHandler
    public void onMoneyPaper(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        boolean paper = isCashPaper(hand);
        if (!paper && !isMoneyPaper(hand)) return;
        e.setCancelled(true);
        hand.setAmount(hand.getAmount() - 1);
        p.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);
        long v = paper ? paperValue() : getConfig().getLong("money.emerald-value", 750);
        data.get(p.getUniqueId()).coins += v;
        msg(p, "&aKağıdı bozdurdun! Güvenli hesabına &e" + v + "$ &aeklendi.");
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

    private void para(CommandSender s, String[] a) {
        boolean adm = s.hasPermission("yedilibox.admin");
        String sub = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        try {
            switch (sub) {
                case "" -> {
                    if (!(s instanceof Player p)) { msg(s, "&cKullanım: /para <oyuncu>"); return; }
                    long c = data.get(p.getUniqueId()).coins;
                    msg(s, "&7Paran: &6" + Data.fmt(c) + " &8(" + c + ")");
                }
                case "yardim", "help" -> {
                    msg(s, "&e/para &8- &7bakiyen   &e/para <oyuncu> &8- &7başkasının parası");
                    msg(s, "&e/para gonder <oyuncu> <miktar> &8- &7para yolla");
                    msg(s, "&e/seviye &8- &7seviye menüsü ve market");
                    if (adm) {
                        msg(s, "&c[Yetkili] &e/para ver <oyuncu> <miktar>");
                        msg(s, "&c[Yetkili] &e/para al <oyuncu> <miktar>");
                        msg(s, "&c[Yetkili] &e/para ayarla <oyuncu> <miktar>");
                        msg(s, "&c[Yetkili] &e/yedilibox &8- &7eşya ve ayar komutları");
                        msg(s, "&7Miktar örnekleri: &e500 1.5k 2m 1b");
                    }
                }
                case "give" -> {
                    if (!adm) { msg(s, "&cBu komutu sadece yetkililer kullanabilir!"); return; }
                    Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                    int n = 0;
                    try { n = a.length > 2 ? Integer.parseInt(a[2]) : 0; } catch (NumberFormatException ex) { n = 0; }
                    if (a.length < 3 || t == null) { msg(s, "&cKullanım: &e/para give <oyuncu> <miktar>"); return; }
                    if (n <= 0) { msg(s, "&cMiktar 0'dan büyük olmalı!"); return; }
                    n = Math.min(n, 2304);
                    for (int left = n; left > 0; left -= 64)
                        t.getInventory().addItem(cashPaper(Math.min(64, left), false)).values().forEach(r -> t.getWorld().dropItemNaturally(t.getLocation(), r));
                    msg(s, "&a" + t.getName() + " &7isimli oyuncuya &e" + n + " &7adet para kağıdı verdin!");
                }
                case "gonder" -> {
                    if (!(s instanceof Player p) || a.length < 3) { msg(s, "&cKullanım: /para gonder <oyuncu> <miktar>"); return; }
                    OfflinePlayer t = findPlayer(a[1]);
                    long amt = parseAmount(a[2]);
                    if (t == null) { msg(s, "&cOyuncu bulunamadı."); return; }
                    if (t.getUniqueId().equals(p.getUniqueId())) { msg(s, "&cKendine para gönderemezsin."); return; }
                    if (amt <= 0) { msg(s, "&cMiktar pozitif olmalı."); return; }
                    Data.PD d = data.get(p.getUniqueId());
                    if (d.coins < amt) { msg(s, "&cYeterli paran yok."); return; }
                    d.coins -= amt;
                    data.get(t.getUniqueId()).coins += amt;
                    msg(s, "&a" + Data.fmt(amt) + " &7para gönderildi: &e" + t.getName());
                    if (t.isOnline()) msg(t.getPlayer(), "&e" + p.getName() + " &7sana &6" + Data.fmt(amt) + " &7para gönderdi.");
                }
                case "ver", "al", "ayarla" -> {
                    if (!adm) { msg(s, "&cBu komut için yetkin yok."); return; }
                    if (a.length < 3) { msg(s, "&cKullanım: /para " + sub + " <oyuncu> <miktar>"); return; }
                    OfflinePlayer t = findPlayer(a[1]);
                    if (t == null) { msg(s, "&cOyuncu bulunamadı."); return; }
                    long amt = parseAmount(a[2]);
                    if (amt < 0) { msg(s, "&cMiktar negatif olamaz."); return; }
                    Data.PD d = data.get(t.getUniqueId());
                    switch (sub) {
                        case "ver" -> d.coins += amt;
                        case "al" -> d.coins = Math.max(0, d.coins - amt);
                        default -> d.coins = amt;
                    }
                    msg(s, "&a" + t.getName() + " &7yeni bakiye: &6" + Data.fmt(d.coins));
                    if (t.isOnline()) msg(t.getPlayer(), "&7Bakiyen güncellendi: &6" + Data.fmt(d.coins));
                }
                default -> {
                    OfflinePlayer t = findPlayer(a[0]);
                    if (t == null) { msg(s, "&cOyuncu bulunamadı. &7/para yardim"); return; }
                    msg(s, "&e" + t.getName() + " &7parası: &6" + Data.fmt(data.get(t.getUniqueId()).coins));
                }
            }
        } catch (NumberFormatException ex) {
            msg(s, "&cGeçersiz miktar. Örnek: 500, 1.5k, 2m");
        }
    }

    private void admin(CommandSender s, String[] a) {
        if (!s.hasPermission("yedilibox.admin")) { msg(s, "&cBu komut için yetkin yok."); return; }
        String sub = a.length == 0 ? "help" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> { loadAll(); msg(s, "&aYediliBox ayarları yenilendi."); }
            case "list" -> msg(s, "&7Eşyalar: &e" + String.join("&7, &e", Items.BY_ID.keySet()));
            case "powers" -> msg(s, "&7Ek güçler: &e" + String.join("&7, &e", powers.all.keySet()));
            case "refresh" -> {
                if (s instanceof Player p) msg(s, "&a" + refreshItems(p) + " eşya yenilendi.");
            }
            case "pack" -> {
                if (s instanceof Player p) { sendPack(p, 1L); msg(s, "&7Paket yeniden gönderiliyor, durumu sohbette görürsün."); }
                else msg(s, "&7Paket SHA1: &e" + packSha1);
            }
            case "setler", "sets" -> showSets(s);
            case "set" -> {
                if (a.length < 2) { showSets(s); return; }
                String th = a[1].toLowerCase(Locale.ROOT);
                if (!Items.THEMES.containsKey(th)) { msg(s, "&cBilinmeyen set: &e" + a[1] + " &7(/yedilibox setler)"); return; }
                Player t = a.length > 2 ? Bukkit.getPlayerExact(a[2]) : (s instanceof Player pp ? pp : null);
                if (t == null) { msg(s, "&cOyuncu belirt: /yedilibox set " + th + " <oyuncu>"); return; }
                int n = 0;
                for (Items.Def d : Items.ALL) if (d.theme().equals(th)) { give(t, d); n++; }
                msg(s, "&a" + Items.THEMES.get(th)[0] + " seti verildi &7(" + n + " eşya) &a→ &e" + t.getName());
            }
            case "tumu", "all" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player pp ? pp : null);
                if (t == null) { msg(s, "&cKullanım: /yedilibox tumu [oyuncu]"); return; }
                for (Items.Def d : Items.ALL) give(t, d);
                msg(s, "&a" + Items.ALL.size() + " eşyanın hepsi verildi &7(sığmayanlar yere düştü) &a→ &e" + t.getName());
            }
            case "give" -> {
                if (a.length < 3) { msg(s, "&cKullanım: /yedilibox give <oyuncu> <eşya|all>"); return; }
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) { msg(s, "&cOyuncu çevrimiçi değil: " + a[1]); return; }
                if (a[2].equalsIgnoreCase("all")) {
                    for (Items.Def d : Items.ALL) give(t, d);
                    msg(s, "&a" + Items.ALL.size() + " eşya verildi: &e" + t.getName());
                } else {
                    Items.Def d = Items.BY_ID.get(a[2].toLowerCase(Locale.ROOT));
                    if (d == null) { msg(s, "&cBilinmeyen eşya. /yedilibox list yaz."); return; }
                    give(t, d);
                    msg(s, "&aVerildi: &e" + d.id() + " &7→ &e" + t.getName());
                }
            }
            case "givepower" -> {
                if (a.length < 3) { msg(s, "&cKullanım: /yedilibox givepower <oyuncu> <güç> [adet]"); return; }
                OfflinePlayer t = findPlayer(a[1]);
                String pid = a[2].toLowerCase(Locale.ROOT);
                Enchantment gen = enchantOf(pid);
                Powers.Def pd = powers.all.get(pid);
                if (t == null || (pd == null && gen == null)) { msg(s, "&cOyuncu veya güç bulunamadı. /yedilibox powers (büyü: e:sharpness)"); return; }
                int n = a.length > 3 ? Math.max(1, Integer.parseInt(a[3])) : 1;
                data.get(t.getUniqueId()).depot.merge(pid, n, Integer::sum);
                msg(s, "&a" + t.getName() + " deposuna eklendi: &d" + (pd != null ? pd.name() : enchName(gen)) + " &7x" + n);
            }
            case "info" -> {
                if (!(s instanceof Player p)) { msg(s, "&cSadece oyuncular."); return; }
                ItemStack h = p.getInventory().getItemInMainHand();
                YItem y = YItem.of(h);
                if (y == null) { msg(s, "&cElindeki bir YediliBox eşyası değil."); return; }
                msg(s, "&e" + y.theme() + "_" + y.kind() + " &7- Seviye &e" + levelOf(h) + " &7- XP &e" + xpOf(h));
            }
            case "setlevel" -> {
                if (!(s instanceof Player p) || a.length < 2) { msg(s, "&cKullanım: /yedilibox setlevel <1-" + lv.length + ">"); return; }
                ItemStack h = p.getInventory().getItemInMainHand();
                if (YItem.of(h) == null) { msg(s, "&cElindeki bir YediliBox eşyası değil."); return; }
                int n;
                try { n = Integer.parseInt(a[1]); } catch (NumberFormatException ex) { msg(s, "&cSayı yaz."); return; }
                n = Math.max(1, Math.min(lv.length, n));
                writeXp(h, lv[n - 1]);
                p.getInventory().setItemInMainHand(h);
                msg(s, "&aEşya seviyesi &e" + n + " &ayapıldı.");
            }
            case "playerlevel" -> {
                if (a.length < 3) { msg(s, "&cKullanım: /yedilibox playerlevel <oyuncu> <seviye>"); return; }
                OfflinePlayer t = findPlayer(a[1]);
                if (t == null) { msg(s, "&cOyuncu bulunamadı."); return; }
                int n = Math.max(1, Math.min(getConfig().getInt("player.max-level", 100), Integer.parseInt(a[2])));
                data.get(t.getUniqueId()).xp = xpForLevel(n);
                msg(s, "&a" + t.getName() + " oyuncu seviyesi &e" + n + " &ayapıldı.");
            }
            default -> {
                msg(s, "&e/yedilibox setler &8- &7tüm setleri göster (tıklanabilir)");
                msg(s, "&e/yedilibox set <tema> [oyuncu] &8- &7bir setin tüm eşyalarını ver");
                msg(s, "&e/yedilibox tumu [oyuncu] &8- &7tüm setlerin hepsini ver");
                msg(s, "&e/yedilibox give <oyuncu> <eşya|all> &8- &7eşya ver");
                msg(s, "&e/yedilibox list &8| &epowers &8- &7eşya ve ek güç listesi");
                msg(s, "&e/yedilibox givepower <oyuncu> <güç> [adet] &8- &7depoya ek güç ver");
                msg(s, "&e/yedilibox info &8| &esetlevel <n> &8- &7eldeki eşya");
                msg(s, "&e/yedilibox playerlevel <oyuncu> <seviye> &8- &7oyuncu seviyesi");
                msg(s, "&e/yedilibox pack &8- &7kaynak paketini yeniden gönder (test)");
                msg(s, "&e/yedilibox refresh &8- &7üzerindeki eski eşyalara yeni görünümü uygula");
                msg(s, "&e/yedilibox reload &8- &7ayarları yenile");
                msg(s, "&e/para yardim &8- &7para komutları");
            }
        }
    }

    /** Tum setleri tiklanabilir komutlarla listeler. */
    private void showSets(CommandSender s) {
        s.sendMessage(Items.deco("&6&l✦ YediliBox Setleri &8- &7tıkla, komut yazılsın"));
        for (Map.Entry<String, String[]> en : Items.THEMES.entrySet()) {
            String id = en.getKey();
            long n = Items.ALL.stream().filter(d -> d.theme().equals(id)).count();
            s.sendMessage(Items.deco(" &8• " + en.getValue()[1] + en.getValue()[0] + " &8(" + n + " eşya) &7→ &a/yedilibox set " + id)
                    .clickEvent(ClickEvent.suggestCommand("/yedilibox set " + id))
                    .hoverEvent(HoverEvent.showText(Items.deco("&7Tıkla: &e/yedilibox set " + id + " &7yazılır\n&7Tek eşya: &e/yedilibox give <oyuncu> " + id + "_sword"))));
        }
        s.sendMessage(Items.deco("&6➜ &eHepsini almak için: &a/yedilibox tumu")
                .clickEvent(ClickEvent.suggestCommand("/yedilibox tumu"))
                .hoverEvent(HoverEvent.showText(Items.deco("&7Tüm setleri envanterine verir"))));
        s.sendMessage(Items.deco("&7Tek eşya için: &e/yedilibox give <oyuncu> <eşya> &8(/yedilibox list)"));
    }

    private void give(Player t, Items.Def d) {
        ItemStack it = Items.make(d);
        rebuildLore(it);
        t.getInventory().addItem(it).values().forEach(r -> t.getWorld().dropItemNaturally(t.getLocation(), r));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.equals("pay")) {
            if (a.length == 1) for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
            return out;
        }
        if (name.equals("rutbe")) {
            if (!s.hasPermission("yedilibox.admin")) return out;
            if (a.length == 1) { for (String x : List.of("reset", "ekle")) if (x.startsWith(last)) out.add(x); }
            else if (a.length == 2) {
                if (a[0].equalsIgnoreCase("reset") && "all".startsWith(last)) out.add("all");
                for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
            } else if (a.length == 3 && a[0].equalsIgnoreCase("ekle")) {
                for (String n : Rutbe.names().split(", ")) if (Rutbe.norm(n).startsWith(Rutbe.norm(last))) out.add(n);
            }
            return out;
        }
        if (name.equals("rutbecheck")) {
            if (a.length == 1) for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
            return out;
        }
        if (name.equals("para")) {
            if (a.length == 1) {
                for (String x : List.of("yardim", "gonder")) if (x.startsWith(last)) out.add(x);
                if (s.hasPermission("yedilibox.admin")) for (String x : List.of("ver", "al", "ayarla", "give")) if (x.startsWith(last)) out.add(x);
            } else if (a.length == 2) {
                for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
            }
            return out;
        }
        if (!name.equals("yedilibox") || !s.hasPermission("yedilibox.admin")) return out;
        if (a.length == 1) {
            for (String x : List.of("setler", "set", "tumu", "give", "givepower", "list", "powers", "info", "setlevel", "playerlevel", "pack", "refresh", "reload")) if (x.startsWith(last)) out.add(x);
        } else if (a.length == 2 && List.of("give", "givepower", "playerlevel").contains(a[0].toLowerCase(Locale.ROOT))) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length == 2 && a[0].equalsIgnoreCase("set")) {
            for (String id : Items.THEMES.keySet()) if (id.startsWith(last)) out.add(id);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("tumu")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length == 3 && a[0].equalsIgnoreCase("set")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length == 3 && a[0].equalsIgnoreCase("give")) {
            out.add("all");
            for (String id : Items.BY_ID.keySet()) if (id.startsWith(last)) out.add(id);
        } else if (a.length == 3 && a[0].equalsIgnoreCase("givepower")) {
            for (String id : powers.all.keySet()) if (id.startsWith(last)) out.add(id);
        }
        return out;
    }

    // ================================================================ RUTBE SISTEMI (eski Skript'in yerine; para = YediliBox parasi)
    private final Map<UUID, String> rutbeName = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, String> rutbeDisp = new HashMap<>();
    private final Map<String, Long> rutbeKillCool = new HashMap<>();

    void rmsg(CommandSender s, String text) { s.sendMessage(Items.deco(getConfig().getString("rutbe.prefix", "&8[&b🌟 Rütbe&8] ") + text)); }

    long moneyPts(Data.PD d) {
        long b = getConfig().getLong("rutbe.para-bolen", 150);
        return b <= 0 ? 0 : Math.max(0, d.coins) / b;
    }

    long rutbePuan(Data.PD d) {
        return d.rp + moneyPts(d);
    }

    String rutbePlaceholder(OfflinePlayer p, String id) {
        Data.PD d = data.get(p.getUniqueId());
        long total = rutbePuan(d);
        return switch (id) {
            case "name", "isim" -> Rutbe.of(total).name();
            case "puan" -> String.valueOf(total);
            case "savas_puan" -> String.valueOf(d.rp);
            case "kalan" -> String.valueOf(Rutbe.of(total).left());
            case "sonraki" -> Rutbe.of(total).max() ? "Maksimum" : String.valueOf(Rutbe.of(total).next());
            default -> null;
        };
    }

    void rutbeGuncelle(Player p) {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("rutbe.enabled", true)) return;
        UUID id = p.getUniqueId();
        Data.PD d = data.get(id);
        if (!d.rpSet) { d.rpSet = true; d.rp = 0; }
        long total = rutbePuan(d);
        String yeni = Rutbe.of(total).name();
        if (d.rutbe == null) d.rutbe = yeni;
        if (!d.rutbe.equals(yeni)) {
            if (total > d.sonPuan) {
                rmsg(p, "&aTebrikler! Gücüne güç kattın.");
                rmsg(p, "&7Yeni Rütben: &f" + yeni);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            } else {
                rmsg(p, "&cMaalesef savaş alanında zayıf düştün!");
                rmsg(p, "&7Rütben şuna geriledi: &f" + yeni);
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            }
            d.rutbe = yeni;
        }
        d.sonPuan = total;
        rutbeName.put(id, yeni);
        if (c.getBoolean("rutbe.isim-guncelle", true)) {
            String key = yeni + "|" + p.getName();
            if (!key.equals(rutbeDisp.get(id))) {
                rutbeDisp.put(id, key);
                Component dn = Items.deco(yeni + " &7" + p.getName());
                p.displayName(dn);
                p.playerListName(dn);
            }
        }
    }

    private void rutbeTick() {
        for (Player p : Bukkit.getOnlinePlayers()) rutbeGuncelle(p);
    }

    private void rutbeSure() {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("rutbe.enabled", true)) return;
        long pts = c.getLong("rutbe.sure-puan", 15);
        for (Player p : Bukkit.getOnlinePlayers()) {
            Data.PD d = data.get(p.getUniqueId());
            d.rpSet = true;
            d.rp += pts;
            rutbeGuncelle(p);
        }
    }

    @EventHandler
    public void onRutbeJoin(PlayerJoinEvent e) { rutbeGuncelle(e.getPlayer()); }

    @EventHandler
    public void onRutbeQuit(PlayerQuitEvent e) {
        rutbeDisp.remove(e.getPlayer().getUniqueId());
        rutbeName.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onRutbeDeath(PlayerDeathEvent e) {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("rutbe.enabled", true)) return;
        Player v = e.getEntity(), k = v.getKiller();
        if (k != null && k.equals(v)) return;
        if (k != null) {
            String key = k.getUniqueId() + ">" + v.getUniqueId();
            long now = System.currentTimeMillis();
            Long last = rutbeKillCool.get(key);
            if (last != null && now - last < c.getLong("rutbe.kill-bekleme-saniye", 120) * 1000L) {
                rmsg(k, "&cBu oyuncuyu çok kısa süre önce öldürdüğün için tekrar rütbe puanı kazanamazsın!");
            } else {
                rutbeKillCool.put(key, now);
                long pts = c.getLong("rutbe.kill-puan", 75);
                Data.PD kd = data.get(k.getUniqueId());
                kd.rpSet = true;
                kd.rp += pts;
                rmsg(k, "&aRakibini alt ettin! &e+" + pts + " Savaş Puanı");
                rutbeGuncelle(k);
            }
        }
        Data.PD vd = data.get(v.getUniqueId());
        vd.rpSet = true;
        long ceza = vd.rp < c.getLong("rutbe.olum-ceza-esik", 1000) ? c.getLong("rutbe.olum-ceza-dusuk", 15) : c.getLong("rutbe.olum-ceza", 40);
        vd.rp = Math.max(0, vd.rp - ceza);
        rmsg(v, "&cÖldüğün için savaş puanı kaybettin! &e-" + ceza + " Puan");
        rutbeGuncelle(v);
    }

    /** Sohbet bicimi: [on ek] [rutbe] isim: mesaj. (Filtre/uyari/mute yok - o is Velocity Guard'da.) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRutbeChat(io.papermc.paper.event.player.AsyncChatEvent e) {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("rutbe.enabled", true) || !c.getBoolean("rutbe.chat-format", true)) return;
        Player p = e.getPlayer();
        String pre = c.getString("rutbe.chat-prefix", "");
        if (!pre.isEmpty()) {
            if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
                try {
                    String r = Papi.parse(p, pre);
                    pre = r.equals(pre) && r.contains("%") ? "" : r.replace('§', '&');
                } catch (Throwable t) { pre = ""; }
            } else pre = "";
        }
        String rank = rutbeName.getOrDefault(p.getUniqueId(), "");
        String head = c.getString("rutbe.chat-format-text", "{prefix}{rutbe} &f{oyuncu}&8: &f")
                .replace("{prefix}", pre.isEmpty() ? "" : pre + " ")
                .replace("{rutbe}", rank).replace("{oyuncu}", p.getName());
        Component hc = Items.deco(head);
        e.renderer(io.papermc.paper.chat.ChatRenderer.viewerUnaware((src, dn, msg) -> hc.append(msg)));
    }

    private void rutbeAdmin(CommandSender s, String[] a) {
        if (!s.hasPermission("yedilibox.admin")) { rmsg(s, "&cYetkin yok!"); return; }
        if (a.length >= 1 && a[0].equalsIgnoreCase("reset")) {
            if (a.length < 2) { rmsg(s, "&cKullanım: /rütbe reset <oyuncu> &7veya &c/rütbe reset all"); return; }
            if (a[1].equalsIgnoreCase("all") || a[1].equalsIgnoreCase("hepsi")) {
                for (Data.PD d : data.map.values()) { d.rp = 0; d.rpSet = true; d.rutbe = null; d.sonPuan = 0; }
                for (Player p : Bukkit.getOnlinePlayers()) rutbeGuncelle(p);
                rmsg(s, "&cHerkesin savaş puanı başarıyla sıfırlandı.");
                return;
            }
            OfflinePlayer t = findPlayer(a[1]);
            if (t == null) { rmsg(s, "&cOyuncu bulunamadı!"); return; }
            Data.PD d = data.get(t.getUniqueId());
            d.rp = 0; d.rpSet = true; d.rutbe = null;
            if (t.isOnline()) rutbeGuncelle(t.getPlayer());
            rmsg(s, "&e" + t.getName() + " &aadlı oyuncunun savaş puanı sıfırlandı.");
        } else if (a.length >= 1 && a[0].equalsIgnoreCase("ekle")) {
            if (a.length < 3) { rmsg(s, "&cKullanım: /rütbe ekle <oyuncuadı> <rütbeadı>"); return; }
            OfflinePlayer t = findPlayer(a[1]);
            if (t == null) { rmsg(s, "&cOyuncu bulunamadı!"); return; }
            int idx = Rutbe.find(a[2]);
            if (idx < 0) { rmsg(s, "&cHatalı Rütbe! Geçerli rütbeler: " + Rutbe.names()); return; }
            Data.PD d = data.get(t.getUniqueId());
            long moneyPts = moneyPts(d);
            d.rp = Math.max(0, Rutbe.START[idx] - moneyPts);
            d.rpSet = true;
            if (t.isOnline()) rutbeGuncelle(t.getPlayer()); else d.rutbe = null;
            rmsg(s, "&e" + t.getName() + " &aadlı oyuncunun rütbesi &a" + Rutbe.NAME[idx].substring(Rutbe.NAME[idx].lastIndexOf(' ') + 1) + " I &aolarak ayarlandı!");
        } else {
            rmsg(s, "&cYetkili Komutları: &f/rütbe reset <oyuncu/all> &7| &f/rütbe ekle <oyuncu> <rütbe>");
        }
    }

    private void rutbeCheck(CommandSender s, String[] a) {
        OfflinePlayer t;
        if (a.length >= 1) {
            t = findPlayer(a[0]);
            if (t == null) { rmsg(s, "&cOyuncu bulunamadı!"); return; }
        } else if (s instanceof Player p) t = p;
        else { rmsg(s, "&cKullanım: /rütbecheck <oyuncu>"); return; }
        Data.PD d = data.get(t.getUniqueId());
        if (!d.rpSet) { rmsg(s, "&cBu oyuncu sunucuya daha önce hiç giriş yapmamış veya savaşmamış!"); return; }
        long moneyPts = moneyPts(d);
        long total = d.rp + moneyPts;
        Rutbe.Info in = Rutbe.of(total);
        s.sendMessage(Items.deco("&8&m----------------------------------"));
        s.sendMessage(Items.deco(" &e👤 Oyuncu: &f" + t.getName()));
        s.sendMessage(Items.deco(" &b🌟 Mevcut Rütbe: &f" + in.name()));
        s.sendMessage(Items.deco(" &a📊 Toplam Rütbe Puanı: &f" + total));
        s.sendMessage(Items.deco(" &8> &7(Savaş Puanı: &c" + d.rp + " &7| Ekonomi Bonusu: &a+" + moneyPts + "&7)"));
        s.sendMessage(Items.deco(" &c🚀 Sıradaki Rütbeye Kalan Puan: &f" + (in.max() ? "Maksimum" : String.valueOf(in.left()))));
        s.sendMessage(Items.deco("&8&m----------------------------------"));
    }

    private void rutbeTop(CommandSender s) {
        List<Map.Entry<UUID, Long>> all = new ArrayList<>();
        for (Map.Entry<UUID, Data.PD> en : data.map.entrySet())
            if (en.getValue().rpSet) all.add(Map.entry(en.getKey(), rutbePuan(en.getValue())));
        all.sort((x, y) -> Long.compare(y.getValue(), x.getValue()));
        s.sendMessage(Items.deco("&8&m-------&8[ &6🏆 Rütbe Sıralaması (İlk 10) &8]&8&m-------"));
        for (int i = 0; i < 10 && i < all.size(); i++) {
            UUID id = all.get(i).getKey();
            String nm = Bukkit.getOfflinePlayer(id).getName();
            if (nm == null) nm = id.toString().substring(0, 8);
            long pts = all.get(i).getValue();
            s.sendMessage(Items.deco("&e" + (i + 1) + ". &f" + nm + " &8- &f" + Rutbe.of(pts).name() + " &7(" + pts + " Puan)"));
        }
        s.sendMessage(Items.deco("&8&m-------------------------------------------"));
    }

    // ================================================================ DUNYA ARENALARI (/boxpvp) - rutbe puanina bagli ışınlanma
    private final Set<UUID> warpTasks = new HashSet<>();
    private final Map<UUID, Long> warpCool = new HashMap<>();
    private final List<Command> warpCmds = new ArrayList<>();

    private String wfill(String s, Player p, org.bukkit.configuration.ConfigurationSection w, long have, String key) {
        long need = w.getLong("puan", 0);
        World wd = Bukkit.getWorld(w.getString("dunya", key));
        FileConfiguration c = getConfig();
        return s.replace("{oyuncu_sayisi}", String.valueOf(wd == null ? 0 : wd.getPlayers().size()))
                .replace("{gerekli_puan}", String.valueOf(need))
                .replace("{gerekli_rutbe}", Rutbe.of(need).name())
                .replace("{puan}", String.valueOf(have))
                .replace("{dunya_adi}", w.getString("dunya-adi", key))
                .replace("{durum}", have >= need ? c.getString("warps.yeterli", "&aPuan: Yetiyor &7(Tıkla ve Işınlan)") : c.getString("warps.yetersiz", "&cPuan: Yetmiyor"));
    }

    void openWarps(Player p) {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("warps.enabled", true)) { msg(p, "&cBu menü kapalı."); return; }
        int rows = Math.max(1, Math.min(6, c.getInt("warps.rows", 3)));
        Gui g = new Gui(Gui.T.WARPS, rows * 9, c.getString("warps.menu-title", "&8Dünya Arenaları"), -1);
        Material bg = Material.matchMaterial(c.getString("warps.arka-plan", "BLACK_STAINED_GLASS_PANE"));
        if (bg != null && !bg.isAir()) for (int i = 0; i < rows * 9; i++) g.getInventory().setItem(i, icon(bg, "&f"));
        long have = rutbePuan(data.get(p.getUniqueId()));
        org.bukkit.configuration.ConfigurationSection ls = c.getConfigurationSection("warps.list");
        if (ls != null) for (String key : ls.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection w = ls.getConfigurationSection(key);
            if (w == null) continue;
            int slot = w.getInt("slot", -1);
            if (slot < 0 || slot >= rows * 9) continue;
            Material m = Material.matchMaterial(w.getString("material", "GRASS_BLOCK"));
            if (m == null) m = Material.GRASS_BLOCK;
            List<String> lore = new ArrayList<>();
            for (String l : w.getStringList("lore")) lore.add(wfill(l, p, w, have, key));
            g.getInventory().setItem(slot, icon(m, wfill(w.getString("name", key), p, w, have, key), lore.toArray(new String[0])));
            g.ids[slot] = key;
        }
        p.openInventory(g.getInventory());
    }

    private void wmsg(Player p, String text) {
        p.sendMessage(Items.deco(getConfig().getString("warps.prefix", "&8[&b&lʏᴇᴅɪʟɪʙᴏx&8] &f") + text));
    }

    void warpGo(Player p, String key) {
        FileConfiguration c = getConfig();
        org.bukkit.configuration.ConfigurationSection w = c.getConfigurationSection("warps.list." + key);
        if (w == null || !c.getBoolean("warps.enabled", true)) return;
        UUID id = p.getUniqueId();
        long need = w.getLong("puan", 0), have = rutbePuan(data.get(id));
        String an = w.getString("dunya-adi", key);
        if (have < need) {
            wmsg(p, "&c" + an + " dünyasına giriş yapabilmek için en az " + Rutbe.of(need).name() + " &crütbesine ulaşmalısın!");
            wmsg(p, "&7Gerekli Puan: &e" + need + " &7| Senin Puanın: &c" + have);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        if (warpTasks.contains(id)) { wmsg(p, "&cZaten ışınlanıyorsun!"); return; }
        long cd = c.getLong("warps.cooldown-saniye", 0) * 1000L;
        Long last = warpCool.get(id);
        if (cd > 0 && last != null && System.currentTimeMillis() - last < cd) {
            wmsg(p, "&cTekrar ışınlanmak için &e" + ((cd - (System.currentTimeMillis() - last) + 999) / 1000) + " saniye &cbeklemelisin!");
            return;
        }
        int wait = Math.max(0, c.getInt("warps.bekleme-saniye", 5));
        if (wait == 0) { warpTeleport(p, w, key); return; }
        Location from = p.getLocation();
        boolean cancelMove = c.getBoolean("warps.hareket-iptal", true);
        int[] left = {wait};
        p.sendActionBar(Items.deco("&e" + an + " &7dünyasına ışınlanılıyor... &c" + wait + "s" + (cancelMove ? " &7(Hareket etmeyin!)" : "")));
        warpTasks.add(id);
        Bukkit.getScheduler().runTaskTimer(this, (java.util.function.Consumer<org.bukkit.scheduler.BukkitTask>) t -> {
            if (!p.isOnline()) { t.cancel(); warpTasks.remove(id); return; }
            Location now = p.getLocation();
            if (cancelMove && (now.getWorld() != from.getWorld() || now.distanceSquared(from) > 0.25)) {
                t.cancel(); warpTasks.remove(id);
                wmsg(p, "&cHareket ettiğiniz için ışınlanma iptal edildi!");
                p.sendActionBar(Items.deco("&cIşınlanma İptal Edildi!"));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
            left[0]--;
            if (left[0] > 0) {
                p.sendActionBar(Items.deco("&e" + an + " &7dünyasına ışınlanılıyor... &c" + left[0] + "s" + (cancelMove ? " &7(Hareket etmeyin!)" : "")));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
            } else {
                t.cancel(); warpTasks.remove(id);
                warpTeleport(p, w, key);
            }
        }, 20L, 20L);
    }

    private void warpTeleport(Player p, org.bukkit.configuration.ConfigurationSection w, String key) {
        String wn = w.getString("dunya", key);
        World world = Bukkit.getWorld(wn);
        Location to = null;
        String pos = w.getString("konum", "");
        if (world != null) {
            to = world.getSpawnLocation();
            if (!pos.isBlank()) { // "x,y,z" veya "x,y,z,yaw,pitch"
                try {
                    String[] q = pos.replace(" ", "").split(",");
                    to = new Location(world, Double.parseDouble(q[0]), Double.parseDouble(q[1]), Double.parseDouble(q[2]),
                            q.length > 3 ? Float.parseFloat(q[3]) : 0f, q.length > 4 ? Float.parseFloat(q[4]) : 0f);
                } catch (Exception ex) { getLogger().warning("warps." + key + ".konum hatali: " + pos); }
            }
            p.teleport(to);
        } else {
            String fb = getConfig().getString("warps.fallback-komut", "mvtp {oyuncu} {dunya}");
            if (fb.isBlank()) { wmsg(p, "&c" + wn + " dünyası bulunamadı!"); return; }
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), fb.replace("{oyuncu}", p.getName()).replace("{dunya}", wn));
        }
        warpCool.put(p.getUniqueId(), System.currentTimeMillis());
        wmsg(p, "&a" + w.getString("dunya-adi", key) + " dünyasına başarıyla ışınlandınız!");
        p.sendActionBar(Items.deco("&aIşınlanma Başarılı!"));
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
    }

    @EventHandler
    public void onWarpQuit(PlayerQuitEvent e) {
        warpTasks.remove(e.getPlayer().getUniqueId());
    }

    /** warps.list altindaki her "komut" icin /komut kaydeder (yeni komut eklersen sunucuyu yeniden baslat). */
    private void registerWarpCommands() {
        org.bukkit.command.CommandMap map = Bukkit.getCommandMap();
        map.getKnownCommands().values().removeIf(warpCmds::contains);
        warpCmds.clear();
        org.bukkit.configuration.ConfigurationSection ls = getConfig().getConfigurationSection("warps.list");
        if (ls == null) return;
        for (String key : ls.getKeys(false)) {
            for (String cn : ls.getStringList(key + ".komut")) {
                final String k = key;
                Command cmd = new Command(cn.toLowerCase(Locale.ROOT)) {
                    @Override
                    public boolean execute(@org.jetbrains.annotations.NotNull CommandSender s, @org.jetbrains.annotations.NotNull String label, @org.jetbrains.annotations.NotNull String[] args) {
                        if (s instanceof Player p) warpGo(p, k); else msg(s, "&cSadece oyuncular.");
                        return true;
                    }
                };
                cmd.setDescription("Dunya arenasina isinlan");
                map.register("yedilibox", cmd);
                warpCmds.add(cmd);
            }
        }
    }

    // ================================================================ KIT SISTEMI (/kit) - rutbe puanina bagli
    private static final String KIT_RUTBE_PATH = "kit.rutbe-kitleri.";
    private static final String KIT_OZEL_PATH = "kit.ozel.";

    private org.bukkit.configuration.ConfigurationSection kitSec(String id) {
        FileConfiguration c = getConfig();
        org.bukkit.configuration.ConfigurationSection s = c.getConfigurationSection(KIT_RUTBE_PATH + id);
        return s != null ? s : c.getConfigurationSection(KIT_OZEL_PATH + id);
    }

    private boolean kitIsRutbe(String id) { return getConfig().isConfigurationSection(KIT_RUTBE_PATH + id); }

    /** Kitin puan sarti: "puan:" yazildiysa o, yoksa "rutbe:" adli rutbenin baslangic puani (rutbe tablosundan). */
    private long kitNeed(org.bukkit.configuration.ConfigurationSection s) {
        if (s.contains("puan")) return Math.max(0, s.getLong("puan"));
        String r = s.getString("rutbe");
        if (r == null) return 0;
        int idx = Rutbe.find(r);
        return idx < 0 ? 0 : Rutbe.START[idx];
    }

    private String kitFmt(long n) { return String.format(Locale.GERMANY, "%,d", n); }

    private String kitCfg(String key, String def) { return getConfig().getString("kit." + key, def); }

    private int freeSlots(Player p) {
        int n = 0;
        for (int i = 0; i < 36; i++) { ItemStack it = p.getInventory().getItem(i); if (it == null || it.getType().isAir()) n++; }
        return n;
    }

    /** "NETHERITE_HELMET 1 PROTECTION=9,UNBREAKING=7"  veya  "yedili:<esya-id> 1". */
    private List<ItemStack> kitParse(String spec) {
        List<ItemStack> out = new ArrayList<>();
        String[] t = spec.trim().split("\\s+");
        if (t.length == 0 || t[0].isEmpty()) return out;
        int amount = 1;
        int ei = 1;
        if (t.length > 1) { try { amount = Math.max(1, Integer.parseInt(t[1])); ei = 2; } catch (NumberFormatException ignored) { } }
        ItemStack base;
        if (t[0].toLowerCase(Locale.ROOT).startsWith("yedili:")) {
            Items.Def df = Items.BY_ID.get(t[0].substring(7));
            if (df == null) { getLogger().warning("kit: bilinmeyen YediliBox esyasi: " + t[0]); return out; }
            base = Items.make(df);
        } else {
            Material m = Material.matchMaterial(t[0]);
            if (m == null || m.isAir()) { getLogger().warning("kit: bilinmeyen esya: " + t[0]); return out; }
            base = new ItemStack(m);
        }
        if (t.length > ei && !t[0].toLowerCase(Locale.ROOT).startsWith("yedili:")) {
            ItemMeta meta = base.getItemMeta();
            for (String en : t[ei].split(",")) {
                String[] kv = en.split("=");
                if (kv.length != 2) continue;
                Enchantment e = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(kv[0].trim().toLowerCase(Locale.ROOT).replace(' ', '_')));
                if (e == null) { getLogger().warning("kit: bilinmeyen buyu: " + kv[0]); continue; }
                try { meta.addEnchant(e, Integer.parseInt(kv[1].trim()), true); } catch (NumberFormatException ignored) { }
            }
            base.setItemMeta(meta);
        }
        int max = Math.max(1, base.getMaxStackSize());
        while (amount > 0) {
            ItemStack c = base.clone();
            c.setAmount(Math.min(amount, max));
            amount -= c.getAmount();
            out.add(c);
        }
        return out;
    }

    private String kitFill(String s, long have, long need, long hours, String sure) {
        return s.replace("{puan}", kitFmt(have)).replace("{puan_gerekli}", kitFmt(need))
                .replace("{saat}", String.valueOf(hours)).replace("{sure}", sure);
    }

    private ItemStack kitBg() {
        Material bg = Material.matchMaterial(kitCfg("arka-plan", "GRAY_STAINED_GLASS_PANE"));
        return bg == null || bg.isAir() ? null : icon(bg, " ");
    }

    void openKit(Player p) {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("kit.enabled", true)) { msg(p, "&cKit sistemi kapalı."); return; }
        Gui g = new Gui(Gui.T.KIT_MAIN, 27, kitCfg("menu-title", "&8Kit Menüsü"), -1);
        ItemStack bg = kitBg();
        if (bg != null) for (int i = 0; i < 27; i++) g.getInventory().setItem(i, bg);
        long have = rutbePuan(data.get(p.getUniqueId()));
        List<String> ids = new ArrayList<>();
        ids.add("__rutbe");
        org.bukkit.configuration.ConfigurationSection oz = c.getConfigurationSection("kit.ozel");
        if (oz != null) ids.addAll(oz.getKeys(false));
        for (String id : ids) {
            org.bukkit.configuration.ConfigurationSection s = id.equals("__rutbe") ? c.getConfigurationSection("kit.rutbe-ikon") : oz.getConfigurationSection(id);
            if (s == null) continue;
            int slot = s.getInt("slot", -1);
            if (slot < 0 || slot >= 27) continue;
            Material m = Material.matchMaterial(s.getString("material", "CHEST"));
            if (m == null) m = Material.CHEST;
            List<String> lore = new ArrayList<>();
            for (String l : s.getStringList("lore")) lore.add(kitFill(l, have, 0, s.getLong("saat", 24), ""));
            g.getInventory().setItem(slot, icon(m, s.getString("name", id), lore.toArray(new String[0])));
            g.ids[slot] = id;
        }
        p.openInventory(g.getInventory());
    }

    void openKitRutbe(Player p) {
        FileConfiguration c = getConfig();
        int rows = Math.max(1, Math.min(6, c.getInt("kit.rutbe-menu-satir", 5)));
        Gui g = new Gui(Gui.T.KIT_RUTBE, rows * 9, kitCfg("rutbe-menu-title", "&8Rütbe Kitleri Menüsü"), -1);
        ItemStack bg = kitBg();
        if (bg != null) for (int i = 0; i < rows * 9; i++) g.getInventory().setItem(i, bg);
        Data.PD d = data.get(p.getUniqueId());
        long have = rutbePuan(d), now = System.currentTimeMillis();
        org.bukkit.configuration.ConfigurationSection ks = c.getConfigurationSection("kit.rutbe-kitleri");
        if (ks != null) for (String id : ks.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection s = ks.getConfigurationSection(id);
            if (s == null) continue;
            int slot = s.getInt("slot", -1);
            if (slot < 0 || slot >= rows * 9) continue;
            long need = kitNeed(s), hours = s.getLong("saat", 25);
            Long until = d.kit.get("rutbe_" + id);
            String durum = have < need ? kitCfg("durum-puan", "&c✖ Yetersiz Puan! (Mevcut: {puan})")
                    : until != null && until > now ? kitCfg("durum-bekleme", "&c✖ Bekleme Süresi: &e{sure}")
                    : kitCfg("durum-hazir", "&a✔ Tıklayarak alabilirsin!");
            String sure = until != null && until > now ? durText(until - now) : "";
            List<String> lore = new ArrayList<>();
            for (String l : c.getStringList("kit.lore")) lore.add(kitFill(l.replace("{durum}", durum), have, need, hours, sure));
            Material m = Material.matchMaterial(s.getString("material", "CHEST"));
            if (m == null) m = Material.CHEST;
            g.getInventory().setItem(slot, icon(m, s.getString("name", id), lore.toArray(new String[0])));
            g.ids[slot] = id;
        }
        int back = c.getInt("kit.geri-slot", 40);
        if (back >= 0 && back < rows * 9) {
            g.getInventory().setItem(back, icon(Material.ARROW, "&c&l← Geri Dön", "&7Ana kit menüsüne dönmek için tıkla."));
            g.ids[back] = "__back";
        }
        p.openInventory(g.getInventory());
    }

    void kitClaim(Player p, String id) {
        FileConfiguration c = getConfig();
        org.bukkit.configuration.ConfigurationSection s = kitSec(id);
        if (s == null) return;
        boolean rutbeKit = kitIsRutbe(id);
        String key = rutbeKit ? "rutbe_" + id : id;
        p.closeInventory();
        int minFree = c.getInt("kit.min-bos-slot", 15);
        if (freeSlots(p) < minFree) {
            p.sendMessage(Items.deco(kitCfg("mesaj-yer", "&cEnvanterinde yeterli yer yok! En az {adet} boş yer açmalısın.").replace("{adet}", String.valueOf(minFree))));
            return;
        }
        Data.PD d = data.get(p.getUniqueId());
        long have = rutbePuan(d);
        if (rutbeKit) {
            long need = kitNeed(s);
            if (have < need) {
                p.sendMessage(Items.deco(kitCfg("mesaj-puan", "&cBu kiti alabilmek için en az &f{puan_gerekli} Puan &csahip olmalısın!").replace("{puan_gerekli}", kitFmt(need))));
                return;
            }
        } else {
            String perm = s.getString("yetki", "");
            if (!perm.isEmpty() && !p.hasPermission(perm)) {
                p.sendMessage(Items.deco(s.getString("yetki-mesaj", "&cBu kiti alabilmek için gerekli yetkiye sahip değilsin!")));
                return;
            }
        }
        long now = System.currentTimeMillis();
        Long until = d.kit.get(key);
        if (until != null && until > now) {
            p.sendMessage(Items.deco(kitCfg("mesaj-bekleme", "&cKitin yenilenmesine &e{sure} &ckaldı").replace("{sure}", durText(until - now))));
            return;
        }
        for (String spec : s.getStringList("esyalar"))
            for (ItemStack it : kitParse(spec))
                for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
        d.kit.put(key, now + (long) (s.getDouble("saat", 24) * 3600_000L));
        p.sendMessage(Items.deco(s.getString("mesaj-alindi", "&aKitini başarıyla aldın!")));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }
}
