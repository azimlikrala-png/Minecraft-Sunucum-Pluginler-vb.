package net.yedili.queueicon;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

/**
 * Neptune sirasindaki oyuncularin kafasinin ustunde, siradaki kitin ikonunu donduren ItemDisplay gosterir.
 * Neptune'a bagimliligi yansima (reflection) ile okunur; Neptune dosyalarina dokunulmaz.
 */
public final class YediliQueueIcon extends JavaPlugin implements Listener, CommandExecutor {
    private static final class Icon {
        ItemDisplay display;
        Material mat;
        float yaw;
    }

    private final Map<UUID, Icon> icons = new HashMap<>();
    private BukkitTask task;
    private Object queueService;
    private Method getQueues;
    private boolean warned;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        var c = getCommand("queueicon");
        if (c != null) c.setExecutor(this);
        start();
    }

    @Override
    public void onDisable() {
        if (task != null) task.cancel();
        clearAll();
    }

    private void start() {
        if (task != null) task.cancel();
        if (!getConfig().getBoolean("aktif", true)) return;
        int period = Math.max(1, Math.min(4, getConfig().getInt("guncelleme-tick", 2)));
        task = Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, period);
    }

    private void clearAll() {
        for (Icon i : icons.values()) if (i.display != null && i.display.isValid()) i.display.remove();
        icons.clear();
    }

    /** Neptune QueueService'ine yansima ile baglanir. */
    private boolean hook() {
        if (queueService != null) return true;
        try {
            Plugin n = Bukkit.getPluginManager().getPlugin("Neptune");
            if (n == null) return false;
            Class<?> qs = n.getClass().getClassLoader().loadClass("dev.lrxh.neptune.feature.queue.QueueService");
            queueService = qs.getMethod("get").invoke(null);
            getQueues = qs.getMethod("getQueues");
            return queueService != null;
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                getLogger().warning("Neptune sira servisine baglanilamadi: " + t);
            }
            return false;
        }
    }

    /** uuid -> kit ikon materyali. */
    @SuppressWarnings("unchecked")
    private Map<UUID, Material> queued() {
        Map<UUID, Material> out = new HashMap<>();
        if (!hook()) return out;
        try {
            Map<Object, Queue<Object>> q = (Map<Object, Queue<Object>>) getQueues.invoke(queueService);
            var over = getConfig().getConfigurationSection("materyal");
            for (Map.Entry<Object, Queue<Object>> e : q.entrySet()) {
                Object kit = e.getKey();
                Material m = null;
                if (over != null) {
                    String name = String.valueOf(kit.getClass().getMethod("getName").invoke(kit));
                    for (String k : over.getKeys(false)) {
                        if (k.equalsIgnoreCase(name)) m = Material.matchMaterial(over.getString(k, ""));
                    }
                }
                if (m == null) {
                    Object icon = kit.getClass().getMethod("getIcon").invoke(kit);
                    if (icon instanceof ItemStack is && !is.getType().isAir()) m = is.getType();
                }
                if (m == null) m = Material.PAPER;
                for (Object entry : new java.util.ArrayList<>(e.getValue())) {
                    UUID id = (UUID) entry.getClass().getMethod("getUuid").invoke(entry);
                    out.put(id, m);
                }
            }
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                getLogger().warning("Sira okunamadi: " + t);
            }
        }
        return out;
    }

    private void tick() {
        Map<UUID, Material> now = queued();
        double h = getConfig().getDouble("yukseklik", 2.45);
        float scale = (float) getConfig().getDouble("olcek", 0.6);
        float speed = (float) getConfig().getDouble("donus-hizi", 12);
        boolean hideSelf = getConfig().getBoolean("kendinden-gizle", true);
        int period = Math.max(1, Math.min(4, getConfig().getInt("guncelleme-tick", 2)));

        // kalkanlar
        Iterator<Map.Entry<UUID, Icon>> it = icons.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !p.isOnline() || p.isDead() || !now.containsKey(en.getKey())
                    || en.getValue().display == null || !en.getValue().display.isValid()) {
                if (en.getValue().display != null && en.getValue().display.isValid()) en.getValue().display.remove();
                it.remove();
            }
        }
        // ekle / guncelle
        for (Map.Entry<UUID, Material> en : now.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !p.isOnline() || p.isDead()) continue;
            Icon ic = icons.get(en.getKey());
            Location base = p.getLocation().add(0, h, 0);
            if (ic == null) {
                ic = new Icon();
                ic.mat = en.getValue();
                final Icon fic = ic;
                ic.display = p.getWorld().spawn(base, ItemDisplay.class, d -> {
                    d.setItemStack(new ItemStack(fic.mat));
                    d.setBillboard(Display.Billboard.FIXED);
                    d.setPersistent(false);
                    d.setGravity(false);
                    d.setInvulnerable(true);
                    d.setSilent(true);
                    d.setTeleportDuration(period);
                    d.setViewRange(0.6f);
                    d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
                });
                if (hideSelf) p.hideEntity(this, ic.display);
                icons.put(en.getKey(), ic);
            } else if (ic.mat != en.getValue()) {
                ic.mat = en.getValue();
                ic.display.setItemStack(new ItemStack(ic.mat));
            }
            ic.yaw = (ic.yaw + speed * period) % 360f;
            base.setYaw(ic.yaw);
            base.setPitch(0);
            ic.display.teleport(base);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Icon ic = icons.remove(e.getPlayer().getUniqueId());
        if (ic != null && ic.display != null && ic.display.isValid()) ic.display.remove();
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length > 0 && a[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            clearAll();
            start();
            s.sendMessage("YediliQueueIcon yenilendi.");
        } else {
            s.sendMessage("/queueicon reload");
        }
        return true;
    }
}
