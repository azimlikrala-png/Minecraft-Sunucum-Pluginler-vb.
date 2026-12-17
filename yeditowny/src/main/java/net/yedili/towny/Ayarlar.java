package net.yedili.towny;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** /ayarlar: kisisel ayarlar (gece gorusu, sohbet, ozel mesaj, tpa, otomatik kabul, para alma). */
final class Ayarlar implements CommandExecutor, Listener {
    private final YediliTowny pl;

    /** anahtar, baslik, malzeme, aciklama, varsayilan */
    private record Opt(String key, String title, Material mat, String desc, boolean def) {}

    private static final List<Opt> OPTS = List.of(
            new Opt("gece", "Gece Görüşü", Material.ENDER_EYE, "Sınırsız gece görüşü efekti.", false),
            new Opt("sohbet", "Sohbet", Material.WRITABLE_BOOK, "Kapalıyken başkalarının sohbet mesajlarını görmezsin.", true),
            new Opt("msg", "Özel Mesajlar", Material.NAME_TAG, "Kapalıyken kimse sana /msg atamaz.", true),
            new Opt("pay", "Para Alma", Material.GOLD_INGOT, "Kapalıyken kimse sana /pay ile para gönderemez.", true),
            new Opt("tpa", "Işınlanma İsteği (/tpa)", Material.ENDER_PEARL, "Kapalıyken sana /tpa atılamaz (bildirim gelmez).", true),
            new Opt("tpahere", "Çekme İsteği (/tpahere)", Material.COMPASS, "Kapalıyken sana /tpahere atılamaz.", true),
            new Opt("otokabul_tpa", "Otomatik /tpa Kabul", Material.CLOCK, "Açıkken sana gelen /tpa istekleri otomatik kabul edilir.", false),
            new Opt("otokabul_tpahere", "Otomatik /tpahere Kabul", Material.REPEATER, "Açıkken sana gelen /tpahere istekleri otomatik kabul edilir.", false));

    private static final int[] SLOTS = {10, 12, 14, 16, 28, 30, 32, 34};

    private static final class Holder implements InventoryHolder {
        Inventory inv;
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    Ayarlar(YediliTowny pl) { this.pl = pl; }

    private Opt opt(String k) { for (Opt o : OPTS) if (o.key.equals(k)) return o; return null; }

    boolean get(UUID id, String key) {
        Opt o = opt(key);
        long v = pl.towns.stat("ay:" + id + ":" + key, o != null && o.def ? 1 : 0);
        return v != 0;
    }

    void set(UUID id, String key, boolean on) { pl.towns.setStat("ay:" + id + ":" + key, on ? 1 : 0); }

    // ------------------------------------------------------------------ menu
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); return true; }
        open(p);
        return true;
    }

    private ItemStack item(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Messages.c(name).decoration(TextDecoration.ITALIC, false));
        List<Component> l = new ArrayList<>();
        for (String x : lore) l.add(Messages.c(x).decoration(TextDecoration.ITALIC, false));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    void open(Player p) {
        Holder h = new Holder();
        h.inv = Bukkit.createInventory(h, 45, Messages.c("&8Ayarlar"));
        ItemStack g = item(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 45; i++) h.inv.setItem(i, g);
        for (int i = 0; i < OPTS.size(); i++) {
            Opt o = OPTS.get(i);
            boolean on = get(p.getUniqueId(), o.key);
            int slot = SLOTS[i];
            h.inv.setItem(slot, item(o.mat, (on ? "&a" : "&c") + "&l" + o.title + "&r " + (on ? "&aAÇIK" : "&cKAPALI"),
                    List.of("&7" + o.desc, "", "&eTıkla: " + (on ? "kapat" : "aç"))));
            h.inv.setItem(slot + 9, item(on ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
                    on ? "&aAÇIK" : "&cKAPALI", List.of()));
        }
        p.openInventory(h.inv);
        p.playSound(p.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.4f, 1.5f);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder) || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        int slot = e.getSlot();
        for (int i = 0; i < SLOTS.length && i < OPTS.size(); i++) {
            if (SLOTS[i] != slot && SLOTS[i] + 9 != slot) continue;
            Opt o = OPTS.get(i);
            boolean now = !get(p.getUniqueId(), o.key);
            set(p.getUniqueId(), o.key, now);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, now ? 1.4f : 0.8f);
            if (o.key.equals("gece")) applyNight(p);
            Bukkit.getScheduler().runTask(pl, () -> open(p));
            return;
        }
    }

    // ------------------------------------------------------------------ gece gorusu
    void applyNight(Player p) {
        boolean on = get(p.getUniqueId(), "gece");
        PotionEffect cur = p.getPotionEffect(PotionEffectType.NIGHT_VISION);
        if (on) {
            if (cur == null || cur.getDuration() != PotionEffect.INFINITE_DURATION)
                p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        } else if (cur != null && cur.getDuration() == PotionEffect.INFINITE_DURATION) {
            p.removePotionEffect(PotionEffectType.NIGHT_VISION);
        }
    }

    void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) if (get(p.getUniqueId(), "gece") && !p.hasPotionEffect(PotionEffectType.NIGHT_VISION)) applyNight(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(pl, () -> applyNight(e.getPlayer()), 20L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Bukkit.getScheduler().runTaskLater(pl, () -> applyNight(e.getPlayer()), 5L);
    }

    // ------------------------------------------------------------------ sohbet / ozel mesaj
    @EventHandler(priority = EventPriority.LOW)
    public void onChat(AsyncChatEvent e) {
        e.viewers().removeIf(a -> a instanceof Player v && !v.equals(e.getPlayer()) && !get(v.getUniqueId(), "sohbet"));
    }

    private static final Set<String> MSG = Set.of("msg", "tell", "w", "m", "whisper", "t", "pm", "dm", "etell", "emsg", "ewhisper");

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCmd(PlayerCommandPreprocessEvent e) {
        String m = e.getMessage();
        String[] parts = m.substring(1).split("\\s+");
        if (parts.length < 2) return;
        String lab = parts[0].toLowerCase(Locale.ROOT);
        int c = lab.indexOf(':');
        if (c >= 0) lab = lab.substring(c + 1);
        if (!MSG.contains(lab)) return;
        Player target = Bukkit.getPlayerExact(parts[1]);
        if (target == null || target.equals(e.getPlayer())) return;
        if (!get(target.getUniqueId(), "msg") && !e.getPlayer().hasPermission("yeditilowny.admin")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(Messages.c(pl.msg.prefix + "&c" + target.getName() + " &7özel mesajlarını kapatmış."));
        }
    }
}
