package net.yedili.minigames;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Oyun modlari menusu. Oyuncu sayilari BungeeCord/Velocity "PlayerCount" kanalindan gelir. */
final class GameMenu implements PluginMessageListener {

    private final YediliMinigames pl;
    private final Map<String, Integer> counts = new ConcurrentHashMap<>();

    GameMenu(YediliMinigames pl) {
        this.pl = pl;
    }

    void start() {
        long period = Math.max(1, pl.getConfig().getInt("oyun-menusu.guncelleme-saniye", 5)) * 20L;
        Bukkit.getScheduler().runTaskTimer(pl, this::poll, 40L, period);
    }

    private Set<String> allServers() {
        Set<String> set = new LinkedHashSet<>();
        ConfigurationSection sec = pl.getConfig().getConfigurationSection("oyun-menusu.sunucular");
        if (sec == null) return set;
        for (String key : sec.getKeys(false)) set.addAll(sec.getStringList(key + ".proxy-sunucular"));
        return set;
    }

    private void poll() {
        Player any = Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
        if (any == null) return;
        for (String s : allServers()) {
            try {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                DataOutputStream o = new DataOutputStream(b);
                o.writeUTF("PlayerCount");
                o.writeUTF(s);
                any.sendPluginMessage(pl, "BungeeCord", b.toByteArray());
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!channel.equals("BungeeCord")) return;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(message));
            String sub = in.readUTF();
            if (sub.equals("PlayerCount")) {
                String server = in.readUTF();
                int n = in.readInt();
                counts.put(server, n);
                refreshViewers();
            }
        } catch (IOException ignored) {
        }
    }

    private void refreshViewers() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof MenuHolder h && h.type.equals("oyun")) {
                fill(h);
            }
        }
    }

    void open(Player p) {
        int rows = Math.max(1, Math.min(6, pl.getConfig().getInt("oyun-menusu.satir", 3)));
        MenuHolder h = new MenuHolder("oyun");
        h.inv = Bukkit.createInventory(h, rows * 9, Util.c(pl.getConfig().getString("oyun-menusu.baslik", "&8&l✦ &b&lOYUN MODLARI &8&l✦")));
        h.click = e -> click(e, h);
        fill(h);
        p.openInventory(h.inv);
        Util.snd(p, "block.chest.open", 0.6f, 1.2f);
    }

    private void fill(MenuHolder h) {
        Inventory inv = h.inv;
        h.data.clear();
        ItemStack pane = Util.item(Material.BLACK_STAINED_GLASS_PANE, "&0 ");
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, pane);
        ConfigurationSection sec = pl.getConfig().getConfigurationSection("oyun-menusu.sunucular");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(key);
            if (s == null) continue;
            int slot = s.getInt("slot", 0);
            if (slot < 0 || slot >= inv.getSize()) continue;
            int total = 0;
            for (String ps : s.getStringList("proxy-sunucular")) total += counts.getOrDefault(ps, 0);
            List<String> lore = new ArrayList<>();
            for (String line : s.getStringList("aciklama")) lore.add(line.replace("{oyuncu}", String.valueOf(total)));
            inv.setItem(slot, Util.item(Util.mat(s.getString("materyal"), Material.STONE), s.getString("isim", key), lore));
            String connect = s.getString("baglan", "");
            if (!connect.isEmpty()) h.data.put(slot, connect);
        }
    }

    private void click(InventoryClickEvent e, MenuHolder h) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Object t = h.data.get(e.getSlot());
        if (t instanceof String server) {
            p.closeInventory();
            Util.snd(p, "ui.button.click", 0.8f, 1f);
            try {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                DataOutputStream o = new DataOutputStream(b);
                o.writeUTF("Connect");
                o.writeUTF(server);
                p.sendPluginMessage(pl, "BungeeCord", b.toByteArray());
            } catch (IOException ignored) {
            }
        }
    }
}
