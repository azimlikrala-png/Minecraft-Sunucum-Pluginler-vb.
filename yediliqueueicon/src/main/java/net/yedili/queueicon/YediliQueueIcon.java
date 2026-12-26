package net.yedili.queueicon;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;

/**
 * Neptune / NeptuneFFA yardimcisi:
 *  - sirada olan oyuncunun kafasinin ustunde kit ikonu doner (gorunmez zirh askisi),
 *  - biri duel sirasina / FFA'ya girince sohbette tiklanabilir [Katıl] duyurusu cikar.
 * Neptune'a bagimlilik yansima (reflection) ile okunur; Neptune dosyalarina dokunulmaz.
 */
public final class YediliQueueIcon extends JavaPlugin implements Listener, CommandExecutor {
    private static final class Icon {
        ArmorStand stand;
        Material mat;
        float yaw;
    }

    private static final class KitInfo {
        String name;
        String display;
        Material mat;
    }

    private final Map<UUID, Icon> icons = new HashMap<>();
    private final Map<UUID, String> lastQueue = new HashMap<>();
    private final Map<UUID, String> lastFfa = new HashMap<>();
    private final Map<String, Long> announced = new HashMap<>();
    private final java.util.Set<UUID> ours = new java.util.HashSet<>();
    private int dbgLogs;
    private boolean seeded;
    private BukkitTask task;
    private boolean warned;
    private boolean warned2;

    // Neptune yansima onbellegi
    private Object queueService;
    private Method qsGetQueues, qsGet, qsAdd;
    private Class<?> queueEntryClass;
    private Object kitService;
    private Method ksByName;
    private Method apiGetProfile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        var c = getCommand("queueicon");
        if (c != null) c.setExecutor(this);
        var k = getCommand("join");
        if (k != null) k.setExecutor(this);
        start();
    }

    @Override
    public void onDisable() {
        if (task != null) task.cancel();
        clearAll();
    }

    private void start() {
        if (task != null) task.cancel();
        int period = Math.max(1, Math.min(4, getConfig().getInt("ikon.guncelleme-tick", 2)));
        task = Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, period);
    }

    private void clearAll() {
        for (Icon i : icons.values()) if (i.stand != null && i.stand.isValid()) i.stand.remove();
        icons.clear();
    }

    // ------------------------------------------------------------------ Neptune baglantisi (yansima)

    private Class<?> neptuneClass(String n) throws ClassNotFoundException {
        Plugin p = Bukkit.getPluginManager().getPlugin("Neptune");
        if (p == null) throw new ClassNotFoundException("Neptune yok");
        return p.getClass().getClassLoader().loadClass(n);
    }

    /** Sira servisi (ikon ve duyuru icin). */
    private boolean hook() {
        if (queueService != null) return true;
        try {
            Class<?> qs = neptuneClass("dev.lrxh.neptune.feature.queue.QueueService");
            Object svc = qs.getMethod("get").invoke(null);
            qsGetQueues = qs.getMethod("getQueues");
            queueService = svc;
            return svc != null;
        } catch (Throwable t) {
            queueService = null;
            if (!warned) {
                warned = true;
                getLogger().warning("Neptune sira servisine baglanilamadi: " + t);
            }
            return false;
        }
    }

    /** Durum okuma ve /join icin ek baglantilar. */
    private boolean hook2() {
        if (!hook()) return false;
        if (kitService != null && apiGetProfile != null && qsAdd != null && qsGet != null) return true;
        try {
            Class<?> qs = queueService.getClass();
            queueEntryClass = neptuneClass("dev.lrxh.neptune.feature.queue.QueueEntry");
            qsGet = qs.getMethod("get", UUID.class);
            for (Method m : qs.getMethods()) {
                if (m.getName().equals("add") && m.getParameterCount() == 2 && m.getParameterTypes()[0] == queueEntryClass) qsAdd = m;
            }
            Class<?> ks = neptuneClass("dev.lrxh.neptune.game.kit.KitService");
            kitService = ks.getMethod("get").invoke(null);
            ksByName = ks.getMethod("getKitByName", String.class);
            Class<?> api = neptuneClass("dev.lrxh.neptune.API");
            apiGetProfile = api.getMethod("getProfile", Player.class);
            return qsAdd != null && kitService != null;
        } catch (Throwable t) {
            if (!warned2) {
                warned2 = true;
                getLogger().warning("Neptune ek baglantilari kurulamadi: " + t);
            }
            return false;
        }
    }

    /** Oyuncunun Neptune durumu, kucuk harf ve 'neptune:' onekisiz (lobby, game, queue, spectating, kiteditor, party, in_ffa ...). */
    private String state(Player p) {
        try {
            if (!hook2()) return "unknown";
            Object prof = apiGetProfile.invoke(null, p);
            if (prof == null) return "unknown";
            String s = String.valueOf(prof.getClass().getMethod("getProfileState").invoke(prof)).toLowerCase(Locale.ROOT);
            if (s.startsWith("neptune:")) s = s.substring(8);
            if (s.startsWith("in_") && !s.equals("in_ffa")) s = s.substring(3);
            return s;
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static boolean inMatch(String s) {
        return s.equals("game") || s.equals("spectating") || s.equals("spectator") || s.equals("kiteditor") || s.equals("party");
    }

    private static boolean inFfa(String s) {
        return s.contains("ffa");
    }

    private KitInfo kitInfo(Object kit) throws Exception {
        KitInfo k = new KitInfo();
        k.name = String.valueOf(kit.getClass().getMethod("getName").invoke(kit));
        Object d = kit.getClass().getMethod("getDisplayName").invoke(kit);
        k.display = d == null ? k.name : String.valueOf(d);
        Material m = null;
        var over = getConfig().getConfigurationSection("ikon.materyal");
        if (over != null) {
            for (String key : over.getKeys(false)) {
                if (key.equalsIgnoreCase(k.name)) m = Material.matchMaterial(over.getString(key, ""));
            }
        }
        if (m == null) {
            Object icon = kit.getClass().getMethod("getIcon").invoke(kit);
            if (icon instanceof ItemStack is && !is.getType().isAir()) m = is.getType();
        }
        k.mat = m == null ? Material.PAPER : m;
        return k;
    }

    /** Duel sirasindakiler: uuid -> kit. */
    @SuppressWarnings("unchecked")
    private Map<UUID, KitInfo> queued() {
        Map<UUID, KitInfo> out = new HashMap<>();
        if (!hook()) return out;
        try {
            Map<Object, Queue<Object>> q = (Map<Object, Queue<Object>>) qsGetQueues.invoke(queueService);
            for (Map.Entry<Object, Queue<Object>> e : q.entrySet()) {
                KitInfo ki = kitInfo(e.getKey());
                for (Object entry : new ArrayList<>(e.getValue())) {
                    out.put((UUID) entry.getClass().getMethod("getUuid").invoke(entry), ki);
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

    /** FFA'dakiler: uuid -> kit adi/gorunen ad (NeptuneFFA yoksa bos). */
    private Map<UUID, KitInfo> inFfaNow() {
        Map<UUID, KitInfo> out = new HashMap<>();
        try {
            Plugin f = Bukkit.getPluginManager().getPlugin("NeptuneFFA");
            if (f == null || !f.isEnabled()) return out;
            Class<?> svc = f.getClass().getClassLoader().loadClass("dev.yowsef.neptuneffa.session.FfaSessionService");
            Object inst = svc.getMethod("getInstance").invoke(null);
            Collection<?> sessions = (Collection<?>) svc.getMethod("getSessions").invoke(inst);
            for (Object s : new ArrayList<>(sessions)) {
                Object kit = s.getClass().getMethod("getKit").invoke(s);
                KitInfo ki = kitInfo(kit);
                List<?> parts = (List<?>) s.getClass().getMethod("getParticipants").invoke(s);
                for (Object p : new ArrayList<>(parts)) {
                    out.put((UUID) p.getClass().getMethod("getUuid").invoke(p), ki);
                }
            }
        } catch (Throwable t) {
            // NeptuneFFA surumu farkliysa sessizce atla
        }
        return out;
    }

    // ------------------------------------------------------------------ ana dongu

    private void tick() {
        Map<UUID, KitInfo> now = queued();
        Map<UUID, KitInfo> ffa = inFfaNow();
        announce(now, ffa);
        if (getConfig().getBoolean("ikon.aktif", true)) icons(now);
        else clearAll();
    }

    private void icons(Map<UUID, KitInfo> now) {
        double h = getConfig().getDouble("ikon.yukseklik", 1.9);
        float speed = (float) getConfig().getDouble("ikon.donus-hizi", 12);
        boolean hideSelf = !getConfig().getBoolean("ikon.kendini-goster", true);
        final boolean hand = !"kask".equalsIgnoreCase(getConfig().getString("ikon.mod", "el"));
        if (hand) h += getConfig().getDouble("ikon.el-yukseklik-ek", 0.35);
        int period = Math.max(1, Math.min(4, getConfig().getInt("ikon.guncelleme-tick", 2)));

        Iterator<Map.Entry<UUID, Icon>> it = icons.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            Icon ic = en.getValue();
            if (p == null || !p.isOnline() || p.isDead() || !now.containsKey(en.getKey()) || ic.stand == null || !ic.stand.isValid()) {
                if (ic.stand != null && ic.stand.isValid()) ic.stand.remove();
                it.remove();
            }
        }
        for (Map.Entry<UUID, KitInfo> en : now.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !p.isOnline() || p.isDead()) continue;
            Icon ic = icons.get(en.getKey());
            Location base = p.getLocation().add(0, h, 0);
            Material mat = en.getValue().mat;
            if (ic == null) {
                ic = new Icon();
                ic.mat = mat;
                final Material fm = mat;
                ic.stand = p.getWorld().spawn(base, ArmorStand.class, a -> {
                    ours.add(a.getUniqueId());
                    a.setVisible(false);
                    a.setMarker(true);
                    a.setSmall(true);
                    a.setGravity(false);
                    a.setInvulnerable(true);
                    a.setSilent(true);
                    a.setBasePlate(false);
                    a.setArms(hand);
                    a.setPersistent(false);
                    a.setCanPickupItems(false);
                    if (hand) a.getEquipment().setItemInMainHand(new ItemStack(fm));
                    else a.getEquipment().setHelmet(new ItemStack(fm));
                });
                if (hideSelf) p.hideEntity(this, ic.stand);
                icons.put(en.getKey(), ic);
            } else if (ic.mat != mat) {
                ic.mat = mat;
                if (hand) ic.stand.getEquipment().setItemInMainHand(new ItemStack(mat));
                else ic.stand.getEquipment().setHelmet(new ItemStack(mat));
            }
            ic.yaw = (ic.yaw + speed * period) % 360f;
            base.setYaw(ic.yaw);
            base.setPitch(0);
            ic.stand.teleport(base);
        }
    }

    // ------------------------------------------------------------------ duyuru

    private TextColor col(String path, String def) {
        TextColor c = TextColor.fromHexString(getConfig().getString(path, def));
        return c != null ? c : TextColor.fromHexString(def);
    }

    private String hex(String path, String def) {
        return col(path, def).asHexString();
    }

    private void announce(Map<UUID, KitInfo> queue, Map<UUID, KitInfo> ffa) {
        boolean first = !seeded;
        seeded = true;
        long cd = getConfig().getLong("duyuru.bekleme-saniye", 15) * 1000L;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, KitInfo> e : queue.entrySet()) {
            String prev = lastQueue.get(e.getKey());
            if (!first && !e.getValue().name.equals(prev) && getConfig().getBoolean("duyuru.duel", true)) {
                notifyAll(e.getKey(), "duel", e.getValue(), cd, now);
            }
        }
        for (Map.Entry<UUID, KitInfo> e : ffa.entrySet()) {
            String prev = lastFfa.get(e.getKey());
            if (!first && !e.getValue().name.equals(prev) && getConfig().getBoolean("duyuru.ffa", true)) {
                notifyAll(e.getKey(), "ffa", e.getValue(), cd, now);
            }
        }
        lastQueue.clear();
        for (Map.Entry<UUID, KitInfo> e : queue.entrySet()) lastQueue.put(e.getKey(), e.getValue().name);
        lastFfa.clear();
        for (Map.Entry<UUID, KitInfo> e : ffa.entrySet()) lastFfa.put(e.getKey(), e.getValue().name);
    }

    private Component kitComponent(String display) {
        TextColor kc = col("duyuru.renk-kit", "#FFD54F");
        Component c;
        try {
            if (display.contains("<") && display.contains(">")) c = MiniMessage.miniMessage().deserialize(display);
            else c = LegacyComponentSerializer.legacyAmpersand().deserialize(display.replace('\u00a7', '&'));
        } catch (Throwable t) {
            c = Component.text(display);
        }
        return c.colorIfAbsent(kc).decoration(TextDecoration.ITALIC, false);
    }

    private static boolean bedrock(Player p) {
        return p.getUniqueId().getMostSignificantBits() == 0L || p.getName().startsWith(".");
    }

    private void notifyAll(UUID id, String type, KitInfo ki, long cd, long now) {
        Player joiner = Bukkit.getPlayer(id);
        if (joiner == null || !joiner.isOnline()) return;
        String key = id + type;
        Long last = announced.get(key);
        if (last != null && now - last < cd) return;
        announced.put(key, now);

        TextColor yazi = col("duyuru.renk-yazi", "#B0BEC5");
        TextColor isim = col("duyuru.renk-isim", "#FFFFFF");
        TextColor btn = col("duyuru.renk-buton", "#69F0AE");
        boolean duel = type.equals("duel");
        String label = duel ? "SIRA" : "FFA";
        Component head = MiniMessage.miniMessage().deserialize("<gradient:" + hex("duyuru.renk-baslik-1", "#00E5FF") + ":"
                + hex(duel ? "duyuru.renk-baslik-2" : "duyuru.renk-ffa", duel ? "#7C4DFF" : "#FF8A65")
                + "><bold>" + label + "</bold></gradient>");
        String cmd = "/join " + type + " " + ki.name;
        Component button = Component.text("[Katıl]", btn).decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand(cmd))
                .hoverEvent(HoverEvent.showText(Component.text("Tıkla ve katıl: " + ki.name, btn)));
        Component base = Component.empty()
                .append(head)
                .append(Component.text(" » ", yazi))
                .append(Component.text(joiner.getName(), isim).decorate(TextDecoration.BOLD))
                .append(Component.text(duel ? " duel sırasına girdi: " : " FFA'ya girdi: ", yazi))
                .append(kitComponent(ki.display))
                .append(Component.text("  "))
                .append(button);
        for (Player r : Bukkit.getOnlinePlayers()) {
            if (r.getUniqueId().equals(id)) continue;
            if (inMatch(state(r))) continue;
            if (bedrock(r)) r.sendMessage(base.append(Component.text("  veya yaz: " + cmd, yazi)));
            else r.sendMessage(base);
        }
    }

    // ------------------------------------------------------------------ /join

    private void say(Player p, String key, String def) {
        p.sendMessage(Component.text(getConfig().getString("mesaj." + key, def), NamedTextColor.RED));
    }

    private void join(Player p, String[] a) {
        if (a.length < 2) {
            p.sendMessage(Component.text(getConfig().getString("mesaj.kullanim", "Kullanım: /join <duel|ffa> <kit>"), NamedTextColor.GRAY));
            return;
        }
        String type = a[0].toLowerCase(Locale.ROOT);
        String kitName = String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length));
        if (!hook2()) {
            say(p, "yapilamaz", "Şu an bu işlemi yapamazsın. Lobide olmalısın.");
            return;
        }
        String st = state(p);
        try {
            if (type.equals("duel")) {
                if (inMatch(st)) { say(p, "maçta", "Maçtayken bu işlemi yapamazsın."); return; }
                if (inFfa(st)) { say(p, "ffada-sira", "FFA'dayken sıraya girilemez. Önce /ffa leave ile çık."); return; }
                Object kit = ksByName.invoke(kitService, kitName);
                if (kit == null) { say(p, "kit-yok", "Bu sıra/FFA artık bulunamadı."); return; }
                if (st.equals("queue")) {
                    Object ex = qsGet.invoke(queueService, p.getUniqueId());
                    if (ex != null) {
                        Object ek = ex.getClass().getMethod("getKit").invoke(ex);
                        String en = String.valueOf(ek.getClass().getMethod("getName").invoke(ek));
                        if (en.equalsIgnoreCase(kitName)) { say(p, "zaten-sirada", "Zaten bu sıradasın."); return; }
                    }
                } else if (!st.equals("lobby")) {
                    say(p, "yapilamaz", "Şu an bu işlemi yapamazsın. Lobide olmalısın.");
                    return;
                }
                Object entry = null;
                for (var ctor : queueEntryClass.getConstructors()) {
                    var pt = ctor.getParameterTypes();
                    if (pt.length == 2 && pt[0].isAssignableFrom(kit.getClass()) && pt[1] == UUID.class) {
                        entry = ctor.newInstance(kit, p.getUniqueId());
                    }
                }
                if (entry == null) { say(p, "yapilamaz", "Şu an bu işlemi yapamazsın. Lobide olmalısın."); return; }
                qsAdd.invoke(queueService, entry, Boolean.TRUE);
            } else if (type.equals("ffa")) {
                if (inFfa(st)) { say(p, "ffada-ffa", "Zaten bir FFA'dasın."); return; }
                if (inMatch(st)) { say(p, "maçta", "Maçtayken bu işlemi yapamazsın."); return; }
                if (st.equals("queue")) { say(p, "sirada-ffa", "Sıradayken FFA'ya girilemez. Önce sıradan çık."); return; }
                if (!st.equals("lobby")) { say(p, "yapilamaz", "Şu an bu işlemi yapamazsın. Lobide olmalısın."); return; }
                p.performCommand("ffa join " + kitName);
            } else {
                p.sendMessage(Component.text(getConfig().getString("mesaj.kullanim", "Kullanım: /join <duel|ffa> <kit>"), NamedTextColor.GRAY));
            }
        } catch (Throwable t) {
            getLogger().warning("/join hatasi: " + t);
            say(p, "yapilamaz", "Şu an bu işlemi yapamazsın. Lobide olmalısın.");
        }
    }

    /** Baska bir eklenti (ornegin koruma/mob engelleyici) ikonun dogumunu iptal ettiyse, sadece kendi ikonumuz icin geri aciyoruz. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawnAllow(CreatureSpawnEvent e) {
        if (e.isCancelled() && ours.contains(e.getEntity().getUniqueId())) e.setCancelled(false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSpawnDbg(CreatureSpawnEvent e) {
        if (e.isCancelled() && ours.contains(e.getEntity().getUniqueId()) && dbgLogs++ < 8) {
            getLogger().warning("Ikon (zirh askisi) dogumu BASKA BIR EKLENTI tarafindan iptal edildi. Sebep: " + e.getSpawnReason()
                    + " dunya=" + e.getLocation().getWorld().getName());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRemoveDbg(EntityRemoveEvent e) {
        if (ours.contains(e.getEntity().getUniqueId()) && dbgLogs++ < 8) {
            getLogger().warning("Ikon zirh askisi kaldirildi. Neden: " + e.getCause());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        Icon ic = icons.remove(id);
        if (ic != null && ic.stand != null && ic.stand.isValid()) ic.stand.remove();
        lastQueue.remove(id);
        lastFfa.remove(id);
        announced.remove(id + "duel");
        announced.remove(id + "ffa");
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (cmd.getName().equalsIgnoreCase("join")) {
            if (s instanceof Player p) join(p, a);
            return true;
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("debug")) {
            s.sendMessage("sira servisi: " + (hook() ? "BAGLI" : "BAGLANAMADI") + " | ek baglanti: " + (hook2() ? "BAGLI" : "YOK"));
            Map<UUID, KitInfo> q = queued();
            s.sendMessage("siradaki oyuncu sayisi: " + q.size() + " | ikon sayisi: " + icons.size());
            for (Map.Entry<UUID, KitInfo> e : q.entrySet()) {
                Player pl = Bukkit.getPlayer(e.getKey());
                Icon ic = icons.get(e.getKey());
                s.sendMessage(" - " + (pl == null ? e.getKey() : pl.getName()) + " kit=" + e.getValue().name + " materyal=" + e.getValue().mat
                        + " ikon=" + (ic == null ? "YOK" : (ic.stand != null && ic.stand.isValid() ? "var @" + ic.stand.getLocation().toVector() : "gecersiz (olu=" + (ic.stand != null && ic.stand.isDead()) + ")")));
            }
            if (s instanceof Player pp) s.sendMessage("senin durumun: " + state(pp));
            s.sendMessage("NeptuneFFA'dakiler: " + inFfaNow().size());
            StringBuilder sb = new StringBuilder();
            for (var rl : CreatureSpawnEvent.getHandlerList().getRegisteredListeners()) sb.append(rl.getPlugin().getName()).append('(').append(rl.getPriority()).append(") ");
            s.sendMessage("CreatureSpawn dinleyenler: " + sb);
            return true;
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            clearAll();
            start();
            s.sendMessage("YediliQueueIcon yenilendi.");
        } else {
            s.sendMessage("/queueicon <reload|debug>");
        }
        return true;
    }
}
