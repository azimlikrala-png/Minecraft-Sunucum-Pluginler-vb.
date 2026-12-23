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

    /** Vanilla patlama algoritmasi: isinlar blok direncine carpinca durur (obsidyen alttaki bloklari korur). */
    private List<Block> vanillaBlocks(Location c, double power) {
        java.util.Random rnd = new java.util.Random();
        Set<Long> seen = new HashSet<>();
        List<Block> out = new ArrayList<>();
        org.bukkit.World w = c.getWorld();
        for (int j = 0; j < 16; j++) {
            for (int k = 0; k < 16; k++) {
                for (int l = 0; l < 16; l++) {
                    if (j != 0 && j != 15 && k != 0 && k != 15 && l != 0 && l != 15) continue;
                    double dx = j / 15.0 * 2.0 - 1.0, dy = k / 15.0 * 2.0 - 1.0, dz = l / 15.0 * 2.0 - 1.0;
                    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx /= len; dy /= len; dz /= len;
                    double f = power * (0.7 + rnd.nextDouble() * 0.6);
                    double x = c.getX(), y = c.getY(), z = c.getZ();
                    while (f > 0.0) {
                        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
                        if (by < w.getMinHeight() || by >= w.getMaxHeight()) break;
                        Block b = w.getBlockAt(bx, by, bz);
                        double res = b.getType().isAir() ? 0.0 : b.getType().getBlastResistance();
                        f -= (res + 0.3) * 0.3;
                        if (f > 0.0 && !b.getType().isAir() && !protectedBlock(b)) {
                            long key = ((long) bx & 0x3FFFFFF) << 38 | ((long) bz & 0x3FFFFFF) << 12 | ((long) by & 0xFFF);
                            if (seen.add(key)) out.add(b);
                        }
                        f -= 0.225;
                        x += dx * 0.3; y += dy * 0.3; z += dz * 0.3;
                    }
                }
            }
        }
        return out;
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
            double power = getConfig().getDouble("guc." + type, type.equals("END_CRYSTAL") ? 6 : (type.equals("CREEPER") ? 3 : 4));
            List<Block> list = vanillaBlocks(e.getLocation(), power);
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
