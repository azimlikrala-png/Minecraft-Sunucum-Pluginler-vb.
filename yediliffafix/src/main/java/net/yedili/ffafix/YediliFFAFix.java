package net.yedili.ffafix;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class YediliFFAFix extends JavaPlugin implements Listener {

    private Set<String> worlds = new HashSet<>();
    private Set<String> types = new HashSet<>();
    private Set<Material> protectedBlocks = new HashSet<>();
    private double maxResistance;
    private boolean debug;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void load() {
        reloadConfig();
        worlds = new HashSet<>(getConfig().getStringList("dunyalar"));
        types = new HashSet<>();
        for (String s : getConfig().getStringList("patlama-turleri")) types.add(s.toUpperCase());
        protectedBlocks = new HashSet<>();
        for (String s : getConfig().getStringList("korunan-bloklar")) {
            Material m = Material.matchMaterial(s);
            if (m != null) protectedBlocks.add(m);
        }
        maxResistance = getConfig().getDouble("maks-patlama-direnci", 600);
        debug = getConfig().getBoolean("debug", false);
    }

    private boolean protectedBlock(Block b) {
        Material m = b.getType();
        return m.isAir() || protectedBlocks.contains(m) || m.getBlastResistance() > maxResistance;
    }

    // En sona yakin calisir: baska eklentiler listeyi bosaltmis/iptal etmis olsa bile duzeltir
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onExplode(EntityExplodeEvent e) {
        Entity en = e.getEntity();
        String type = en.getType().name();
        if (!types.contains(type)) return;
        String w = e.getLocation().getWorld().getName();
        boolean forced = worlds.contains(w);
        if (debug) {
            getLogger().info("[debug] " + type + " dunya=" + w + " iptal=" + e.isCancelled()
                    + " blok=" + e.blockList().size() + " zorla=" + forced);
        }
        if (!forced) return;

        if (e.isCancelled() || e.blockList().isEmpty()) {
            e.setCancelled(false);
            double r = getConfig().getDouble("yaricap." + type, 4);
            Location c = e.getLocation();
            List<Block> list = new ArrayList<>();
            int ir = (int) Math.ceil(r);
            for (int x = -ir; x <= ir; x++) {
                for (int y = -ir; y <= ir; y++) {
                    for (int z = -ir; z <= ir; z++) {
                        if (x * x + y * y + z * z > r * r) continue;
                        Block b = c.getWorld().getBlockAt(c.getBlockX() + x, c.getBlockY() + y, c.getBlockZ() + z);
                        if (!protectedBlock(b)) list.add(b);
                    }
                }
            }
            e.blockList().clear();
            e.blockList().addAll(list);
            if (debug) getLogger().info("[debug] blok listesi yeniden olusturuldu: " + list.size());
        } else {
            e.blockList().removeIf(this::protectedBlock);
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 0) {
            s.sendMessage("§e/ffafix dinleyiciler §7| §e/ffafix dunya §7| §e/ffafix debug §7| §e/ffafix reload");
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "dinleyiciler" -> {
                s.sendMessage("§6Patlamayi (EntityExplodeEvent) dinleyen eklentiler (sirayla):");
                for (RegisteredListener rl : EntityExplodeEvent.getHandlerList().getRegisteredListeners()) {
                    s.sendMessage("§7- §f" + rl.getPlugin().getName() + " §8(" + rl.getPriority() + ", iptalleri yoksayma: " + rl.isIgnoringCancelled() + ")");
                }
            }
            case "dunya" -> {
                if (s instanceof Player p) s.sendMessage("§aBulundugun dunya: §f" + p.getWorld().getName());
            }
            case "debug" -> {
                debug = !debug;
                getConfig().set("debug", debug);
                saveConfig();
                s.sendMessage("§aDebug: " + (debug ? "acik" : "kapali"));
            }
            case "reload" -> {
                load();
                s.sendMessage("§aYenilendi.");
            }
            default -> s.sendMessage("§cBilinmeyen alt komut.");
        }
        return true;
    }
}
