package net.yedili.oneblock;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class YediliOneBlock extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {
    private Economy eco;
    private Catalog catalog;
    private ShopMenus shop;
    private SellMenu sell;
    private String cur = "$";

    private final Set<UUID> payOff = ConcurrentHashMap.newKeySet();
    private final Set<UUID> chatOff = ConcurrentHashMap.newKeySet();
    private final Set<UUID> msgOff = ConcurrentHashMap.newKeySet();
    private final Map<UUID, UUID> lastMsg = new ConcurrentHashMap<>();
    private NamespacedKey kPay, kChat, kMsg;

    Economy eco() { return eco; }
    Catalog catalog() { return catalog; }
    SellMenu sell() { return sell; }
    String cur() { return cur; }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        cur = getConfig().getString("para-birimi", "$");
        kPay = new NamespacedKey(this, "para_al");
        kChat = new NamespacedKey(this, "sohbet");
        kMsg = new NamespacedKey(this, "ozel_mesaj");
        eco = new Economy(this);
        catalog = new Catalog(this);
        shop = new ShopMenus(this);
        sell = new SellMenu(this);
        getServer().getPluginManager().registerEvents(new MenuListener(this), this);
        getServer().getPluginManager().registerEvents(this, this);
        for (String c : List.of("market", "sat", "bakiye", "pay", "ayarlar", "msg", "r", "eco", "yoneblock")) {
            var pc = getCommand(c);
            if (pc != null) {
                pc.setExecutor(this);
                pc.setTabCompleter(this);
            }
        }
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new Papi(this).register();
        }
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> eco.save(), 20L * 60, 20L * 60);
        for (Player p : Bukkit.getOnlinePlayers()) loadSettings(p);
        getLogger().info("YediliOneBlock hazir: " + catalog.all.size() + " urun.");
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof MenuHolder) p.closeInventory();
        }
        if (eco != null) eco.save();
    }

    // ---------- ayarlar ----------

    private void loadSettings(Player p) {
        var pdc = p.getPersistentDataContainer();
        UUID id = p.getUniqueId();
        if (pdc.getOrDefault(kPay, PersistentDataType.BYTE, (byte) 1) == 0) payOff.add(id); else payOff.remove(id);
        if (pdc.getOrDefault(kChat, PersistentDataType.BYTE, (byte) 1) == 0) chatOff.add(id); else chatOff.remove(id);
        if (pdc.getOrDefault(kMsg, PersistentDataType.BYTE, (byte) 1) == 0) msgOff.add(id); else msgOff.remove(id);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        loadSettings(e.getPlayer());
        eco.get(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        lastMsg.remove(id);
        payOff.remove(id);
        chatOff.remove(id);
        msgOff.remove(id);
    }

    @EventHandler
    public void onChat(AsyncChatEvent e) {
        if (chatOff.contains(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(Util.c("&cSohbetin kapalı! &7/ayarlar ile açabilirsin."));
            return;
        }
        e.viewers().removeIf(a -> a instanceof Player pl && chatOff.contains(pl.getUniqueId()));
    }

    private void openSettings(Player p) {
        MenuHolder h = new MenuHolder("ayar");
        Inventory inv = Bukkit.createInventory(h, 27, Util.c("&8Ayarlar"));
        h.inv = inv;
        renderSettings(p, h);
        h.click = (InventoryClickEvent ev) -> {
            int s = ev.getRawSlot();
            NamespacedKey key = null;
            Set<UUID> set = null;
            if (s == 11) { key = kPay; set = payOff; }
            else if (s == 13) { key = kChat; set = chatOff; }
            else if (s == 15) { key = kMsg; set = msgOff; }
            if (key == null) return;
            UUID id = p.getUniqueId();
            boolean nowOff = !set.contains(id);
            if (nowOff) set.add(id); else set.remove(id);
            p.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) (nowOff ? 0 : 1));
            Util.snd(p, "block.note_block.pling", 0.8f, nowOff ? 0.7f : 1.5f);
            Util.snd(p, "ui.button.click", 0.6f, 1.2f);
            renderSettings(p, h);
        };
        Util.snd(p, "block.chest.open", 0.6f, 1.3f);
        p.openInventory(inv);
    }

    private void renderSettings(Player p, MenuHolder h) {
        UUID id = p.getUniqueId();
        Inventory inv = h.inv;
        for (int i = 0; i < 27; i++) inv.setItem(i, Util.item(Material.GRAY_STAINED_GLASS_PANE, " "));
        inv.setItem(11, toggle(!payOff.contains(id), Material.GOLD_INGOT, "Para Al", "&7Kapalıyken kimse sana /pay ile para atamaz."));
        inv.setItem(13, toggle(!chatOff.contains(id), Material.PAPER, "Sohbet", "&7Kapalıyken genel sohbeti görmezsin ve yazamazsın."));
        inv.setItem(15, toggle(!msgOff.contains(id), Material.WRITABLE_BOOK, "Özel Mesajlar", "&7Kapalıyken kimse sana /msg atamaz."));
    }

    private org.bukkit.inventory.ItemStack toggle(boolean on, Material icon, String name, String desc) {
        return Util.item(icon, (on ? "&a" : "&c") + name,
                desc, "", "&7Durum: " + (on ? "&aAçık" : "&cKapalı"), "", "&eTıkla: &7değiştir");
    }

    // ---------- komutlar ----------

    private Player need(CommandSender s) {
        if (s instanceof Player p) return p;
        s.sendMessage("Bu komut sadece oyuncular içindir.");
        return null;
    }

    private void fail(Player p, String msg) {
        p.sendMessage(Util.c("&c" + msg));
        Util.snd(p, "entity.villager.no", 1f, 1f);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase(Locale.ROOT);
        switch (n) {
            case "market" -> {
                Player p = need(sender);
                if (p == null) return true;
                if (a.length == 0) {
                    Util.snd(p, "block.chest.open", 0.7f, 1.2f);
                    shop.openMain(p);
                } else {
                    String q = String.join(" ", a).toLowerCase(Locale.ROOT).replace(' ', '_');
                    List<Catalog.Entry> res = new ArrayList<>();
                    for (Catalog.Entry e : catalog.all) if (e.search.contains(q) || e.search.contains(q.replace('_', ' '))) res.add(e);
                    if (res.isEmpty()) {
                        fail(p, "Bu aramayla eşleşen ürün yok.");
                    } else {
                        shop.openList(p, "&8Arama: &7" + String.join(" ", a), res, 0);
                    }
                }
            }
            case "sat" -> {
                Player p = need(sender);
                if (p == null) return true;
                if (a.length > 0 && a[0].equalsIgnoreCase("el")) sell.sellHand(p);
                else if (a.length > 0 && (a[0].equalsIgnoreCase("hepsi") || a[0].equalsIgnoreCase("all"))) sell.sellAll(p);
                else sell.open(p);
            }
            case "bakiye" -> {
                if (a.length > 0 && sender.hasPermission("yedilioneblock.admin")) {
                    OfflinePlayer t = Bukkit.getOfflinePlayer(a[0]);
                    sender.sendMessage(Util.c("&7" + a[0] + " bakiyesi: &a" + cur + Money.full(eco.get(t.getUniqueId()))));
                    return true;
                }
                Player p = need(sender);
                if (p == null) return true;
                p.sendMessage(Util.c("&7Bakiyen: &a" + cur + Money.full(eco.get(p.getUniqueId())) + " &8(" + Money.fmt(eco.get(p.getUniqueId())) + ")"));
                Util.snd(p, "entity.experience_orb.pickup", 0.6f, 1.4f);
            }
            case "pay" -> pay(sender, a);
            case "ayarlar" -> {
                Player p = need(sender);
                if (p != null) openSettings(p);
            }
            case "msg" -> {
                Player p = need(sender);
                if (p == null) return true;
                if (a.length < 2) {
                    fail(p, "Kullanım: /msg <oyuncu> <mesaj>");
                    return true;
                }
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null) {
                    fail(p, "Oyuncu bulunamadı.");
                    return true;
                }
                sendPrivate(p, t, String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length)));
            }
            case "r" -> {
                Player p = need(sender);
                if (p == null) return true;
                UUID last = lastMsg.get(p.getUniqueId());
                Player t = last == null ? null : Bukkit.getPlayer(last);
                if (t == null) {
                    fail(p, "Cevap verecek kimse yok.");
                    return true;
                }
                if (a.length == 0) {
                    fail(p, "Kullanım: /r <mesaj>");
                    return true;
                }
                sendPrivate(p, t, String.join(" ", a));
            }
            case "eco" -> eco(sender, a);
            case "yoneblock" -> {
                reloadConfig();
                cur = getConfig().getString("para-birimi", "$");
                sender.sendMessage(Util.c("&aYapılandırma yenilendi. &7(Fiyat değişiklikleri için sunucuyu yeniden başlat)"));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void sendPrivate(Player from, Player to, String text) {
        if (from.equals(to)) {
            fail(from, "Kendine mesaj gönderemezsin.");
            return;
        }
        if (msgOff.contains(from.getUniqueId())) {
            fail(from, "Özel mesajların kapalı! /ayarlar ile açabilirsin.");
            return;
        }
        if (msgOff.contains(to.getUniqueId()) && !from.hasPermission("yedilioneblock.admin")) {
            fail(from, to.getName() + " özel mesajlarını kapatmış.");
            return;
        }
        Component body = Component.text(text, NamedTextColor.WHITE);
        from.sendMessage(Util.c("&8[&dSen &8» &d" + to.getName() + "&8] ").append(body));
        to.sendMessage(Util.c("&8[&d" + from.getName() + " &8» &dSen&8] ").append(body));
        lastMsg.put(from.getUniqueId(), to.getUniqueId());
        lastMsg.put(to.getUniqueId(), from.getUniqueId());
        Util.snd(from, "entity.experience_orb.pickup", 0.8f, 1.6f);
        Util.snd(from, "block.amethyst_block.chime", 0.8f, 1.4f);
        Util.snd(to, "block.note_block.pling", 1f, 1.5f);
        Util.snd(to, "entity.experience_orb.pickup", 1f, 1.0f);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (to.isOnline()) {
                Util.snd(to, "block.note_block.chime", 1f, 1.8f);
                Util.snd(to, "block.amethyst_block.resonate", 0.7f, 1.6f);
            }
        }, 3L);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (to.isOnline()) Util.snd(to, "entity.player.levelup", 0.4f, 2f);
        }, 6L);
        to.sendActionBar(Util.c("&d✉ &f" + from.getName() + " &dsana mesaj gönderdi &8(/r ile cevapla)"));
        from.sendActionBar(Util.c("&a✔ &7Mesaj gönderildi"));
    }

    private void pay(CommandSender s, String[] a) {
        Player p = need(s);
        if (p == null) return;
        if (a.length < 2) {
            fail(p, "Kullanım: /pay <oyuncu> <miktar>  (örn. 1K, 2.5M, 1B)");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null) {
            fail(p, "Oyuncu bulunamadı.");
            return;
        }
        if (t.equals(p)) {
            fail(p, "Kendine para gönderemezsin.");
            return;
        }
        double amt;
        try {
            amt = Money.parse(a[1]);
        } catch (NumberFormatException ex) {
            fail(p, "Geçersiz miktar. Örnek: 500, 1K, 2.5M, 1B");
            return;
        }
        if (amt < 0.01) {
            fail(p, "Miktar en az 0.01 olmalı.");
            return;
        }
        if (payOff.contains(p.getUniqueId())) {
            fail(p, "Para alma ayarın kapalı, önce /ayarlar ile aç.");
            return;
        }
        if (payOff.contains(t.getUniqueId())) {
            fail(p, t.getName() + " para almayı kapatmış.");
            return;
        }
        if (!eco.take(p.getUniqueId(), amt)) {
            fail(p, "Yetersiz bakiye!");
            return;
        }
        eco.add(t.getUniqueId(), amt);
        p.sendMessage(Util.c("&a" + cur + Money.fmt(amt) + " &7gönderdin: &f" + t.getName()));
        t.sendMessage(Util.c("&f" + p.getName() + " &7sana &a" + cur + Money.fmt(amt) + " &7gönderdi."));
        p.sendActionBar(Util.c("&c-" + cur + Money.fmt(amt)));
        t.sendActionBar(Util.c("&a+" + cur + Money.fmt(amt) + " &7(" + p.getName() + ")"));
        Util.snd(p, "entity.item.pickup", 1f, 1.2f);
        Util.snd(t, "entity.experience_orb.pickup", 1f, 1.3f);
        Util.snd(t, "block.note_block.bell", 0.9f, 1.7f);
    }

    private void eco(CommandSender s, String[] a) {
        if (!s.hasPermission("yedilioneblock.admin")) return;
        if (a.length < 2) {
            s.sendMessage(Util.c("&cKullanım: /eco <give|take|set|bakiye> <oyuncu> [miktar]"));
            return;
        }
        OfflinePlayer t = Bukkit.getOfflinePlayer(a[1]);
        UUID id = t.getUniqueId();
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("bakiye")) {
            s.sendMessage(Util.c("&7" + a[1] + ": &a" + cur + Money.full(eco.get(id))));
            return;
        }
        if (a.length < 3) {
            s.sendMessage(Util.c("&cMiktar gir."));
            return;
        }
        double v;
        try {
            v = Money.parse(a[2]);
        } catch (NumberFormatException ex) {
            s.sendMessage(Util.c("&cGeçersiz miktar."));
            return;
        }
        switch (sub) {
            case "give" -> eco.add(id, v);
            case "take" -> eco.set(id, eco.get(id) - v);
            case "set" -> eco.set(id, v);
            default -> {
                s.sendMessage(Util.c("&cKullanım: /eco <give|take|set|bakiye> <oyuncu> [miktar]"));
                return;
            }
        }
        s.sendMessage(Util.c("&a" + a[1] + " yeni bakiye: " + cur + Money.full(eco.get(id))));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (n.equals("eco") && a.length == 1) {
            out.addAll(List.of("give", "take", "set", "bakiye"));
        } else if (n.equals("sat") && a.length == 1) {
            out.addAll(List.of("el", "hepsi"));
        } else if (((n.equals("eco") && a.length == 2) || ((n.equals("pay") || n.equals("msg")) && a.length == 1))) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else {
            return List.of();
        }
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
