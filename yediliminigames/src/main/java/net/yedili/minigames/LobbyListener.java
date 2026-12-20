package net.yedili.minigames;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Lobi esyalari (gizle / oyun modlari / XOX) ve cift ziplama. */
final class LobbyListener implements Listener {

    private final YediliMinigames pl;
    private final Set<UUID> hidden = new HashSet<>();
    private final Map<UUID, Long> jumpCd = new HashMap<>();
    private final Map<UUID, Long> hideCd = new HashMap<>();

    LobbyListener(YediliMinigames pl) {
        this.pl = pl;
    }

    void start() {
        // Baska eklentiler ucmayi kapatirsa tekrar ac
        Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!pl.getConfig().getBoolean("cift-ziplama.aktif", true)) return;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (inLobby(p) && canJump(p) && !p.getAllowFlight()) p.setAllowFlight(true);
            }
        }, 40L, 40L);
    }

    // ---------------- yardimcilar ----------------

    boolean inLobby(Player p) {
        List<String> l = pl.getConfig().getStringList("lobi-dunyalari");
        return l.isEmpty() || l.contains(p.getWorld().getName());
    }

    private boolean canJump(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE;
    }

    String tag(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(pl.lobiKey, PersistentDataType.STRING);
    }

    private ItemStack make(String id, Player p) {
        var cfg = pl.getConfig();
        ItemStack it;
        switch (id) {
            case "gizle" -> {
                if (hidden.contains(p.getUniqueId())) {
                    it = Util.item(Material.GRAY_DYE, cfg.getString("esyalar.gizle.gizli-isim", "&c&lOyunculari Goster"),
                            cfg.getStringList("esyalar.gizle.gizli-aciklama"));
                } else {
                    it = Util.item(Material.LIME_DYE, cfg.getString("esyalar.gizle.gorunur-isim", "&a&lOyunculari Gizle"),
                            cfg.getStringList("esyalar.gizle.gorunur-aciklama"));
                }
            }
            case "pusula" -> it = Util.item(Util.mat(cfg.getString("esyalar.pusula.materyal"), Material.RECOVERY_COMPASS),
                    cfg.getString("esyalar.pusula.isim", "&b&lOyun Modlari"), cfg.getStringList("esyalar.pusula.aciklama"));
            default -> it = Util.item(Util.mat(cfg.getString("esyalar.xox.materyal"), Material.BARRIER),
                    cfg.getString("esyalar.xox.isim", "&c&lXOX"), cfg.getStringList("esyalar.xox.aciklama"));
        }
        var meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(pl.lobiKey, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    private int slot(String id, int def) {
        return Math.max(0, Math.min(8, pl.getConfig().getInt("esyalar." + id + ".slot", def)));
    }

    void give(Player p) {
        if (!inLobby(p)) return;
        p.getInventory().setItem(slot("gizle", 0), make("gizle", p));
        p.getInventory().setItem(slot("pusula", 4), make("pusula", p));
        p.getInventory().setItem(slot("xox", 8), make("xox", p));
    }

    private void applyHidden(Player viewer, boolean hide) {
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(viewer)) continue;
            if (hide) viewer.hidePlayer(pl, o);
            else viewer.showPlayer(pl, o);
        }
    }

    // ---------------- giris / cikis ----------------

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        for (UUID id : hidden) {
            Player v = Bukkit.getPlayer(id);
            if (v != null) v.hidePlayer(pl, p);
        }
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!p.isOnline()) return;
            give(p);
            if (pl.getConfig().getBoolean("cift-ziplama.aktif", true) && inLobby(p) && canJump(p)) p.setAllowFlight(true);
        }, 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        hidden.remove(id);
        jumpCd.remove(id);
        hideCd.remove(id);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!p.isOnline()) return;
            give(p);
            if (pl.getConfig().getBoolean("cift-ziplama.aktif", true) && inLobby(p) && canJump(p)) p.setAllowFlight(true);
        }, 10L);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!p.isOnline()) return;
            give(p);
            if (pl.getConfig().getBoolean("cift-ziplama.aktif", true) && inLobby(p) && canJump(p)) p.setAllowFlight(true);
        }, 10L);
    }

    @EventHandler
    public void onGm(PlayerGameModeChangeEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (p.isOnline() && pl.getConfig().getBoolean("cift-ziplama.aktif", true) && inLobby(p) && canJump(p)) {
                p.setAllowFlight(true);
            }
        }, 2L);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(it -> tag(it) != null);
    }

    // ---------------- esya koruma (OP dahil) ----------------

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (tag(e.getItemDrop().getItemStack()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (tag(e.getMainHandItem()) != null || tag(e.getOffHandItem()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (tag(e.getCurrentItem()) != null || tag(e.getCursor()) != null) {
            e.setCancelled(true);
            return;
        }
        if (e.getClick() == ClickType.NUMBER_KEY && e.getWhoClicked() instanceof Player p) {
            int b = e.getHotbarButton();
            if (b >= 0 && tag(p.getInventory().getItem(b)) != null) e.setCancelled(true);
        }
        if (e.getClick() == ClickType.SWAP_OFFHAND && e.getWhoClicked() instanceof Player p) {
            if (tag(p.getInventory().getItemInOffHand()) != null) e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (tag(e.getOldCursor()) != null) e.setCancelled(true);
    }

    // ---------------- sag tik ----------------

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        ItemStack item = e.getItem();
        String t = tag(item);
        if (t == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        switch (t) {
            case "pusula" -> pl.gameMenu.open(p);
            case "xox" -> pl.xox.openMain(p);
            case "gizle" -> toggleHide(p);
            default -> { }
        }
    }

    private void toggleHide(Player p) {
        long now = System.currentTimeMillis();
        Long last = hideCd.get(p.getUniqueId());
        if (last != null && now - last < 1000) return;
        hideCd.put(p.getUniqueId(), now);
        if (hidden.remove(p.getUniqueId())) {
            applyHidden(p, false);
            pl.send(p, "oyuncular-gorunur");
            Util.snd(p, "block.note_block.pling", 1f, 1.5f);
        } else {
            hidden.add(p.getUniqueId());
            applyHidden(p, true);
            pl.send(p, "oyuncular-gizli");
            Util.snd(p, "block.note_block.bass", 1f, 1f);
        }
        p.getInventory().setItem(slot("gizle", 0), make("gizle", p));
    }

    // ---------------- cift ziplama ----------------

    @EventHandler
    public void onFlight(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        var cfg = pl.getConfig();
        if (!cfg.getBoolean("cift-ziplama.aktif", true)) return;
        if (!canJump(p) || !inLobby(p) || !e.isFlying()) return;
        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(true);

        long now = System.currentTimeMillis();
        long cd = (long) (cfg.getDouble("cift-ziplama.bekleme-saniye", 5) * 1000);
        Long last = jumpCd.get(p.getUniqueId());
        if (last != null && now - last < cd) {
            Util.snd(p, "entity.villager.no", 0.5f, 1f);
            return;
        }
        jumpCd.put(p.getUniqueId(), now);

        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() > 0) dir.normalize();
        dir.multiply(cfg.getDouble("cift-ziplama.ileri-guc", 1.1));
        dir.setY(cfg.getDouble("cift-ziplama.yukari-guc", 0.9));
        p.setVelocity(dir);
        Util.snd(p, "entity.bat.takeoff", 1f, 1.2f);
        Util.snd(p, "entity.firework_rocket.launch", 0.6f, 1.4f);
        String bar = pl.msg("cift-ziplama");
        if (!bar.isEmpty()) p.sendActionBar(Util.c(bar));
    }
}
