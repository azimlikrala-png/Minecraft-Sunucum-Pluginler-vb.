package net.yedili.tier;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class YediliTier extends JavaPlugin implements TabExecutor {

    private ExecutorService db;
    private final List<Object[]> tiers = new ArrayList<>(); // {name, elo, renk, materyal}
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacyAmpersand();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        db = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "YediliTier-DB");
            t.setDaemon(true);
            return t;
        });
        loadTiers();
        var cmd = getCommand("tier");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        // Neptune kitleri hazir olsun diye biraz bekle
        Bukkit.getScheduler().runTaskLater(this, this::syncAll, 100L);
    }

    @Override
    public void onDisable() {
        if (db != null) db.shutdown();
    }

    // ------------------------------------------------------------------ config / baglanti

    private void loadTiers() {
        tiers.clear();
        ConfigurationSection s = getConfig().getConfigurationSection("tierler");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection t = s.getConfigurationSection(k);
            if (t == null) continue;
            tiers.add(new Object[]{k.toUpperCase(Locale.ROOT), t.getInt("elo", 0), t.getString("renk", "#ffffff"), t.getString("materyal", "PAPER")});
        }
        tiers.sort(Comparator.comparingInt(a -> (int) a[1]));
    }

    private Connection connect() throws Exception {
        var c = getConfig();
        String url = "jdbc:postgresql://" + c.getString("veritabani.host") + ":" + c.getInt("veritabani.port", 5432)
                + "/" + c.getString("veritabani.isim", "neondb") + "?sslmode=require";
        Properties p = new Properties();
        p.setProperty("user", c.getString("veritabani.kullanici", ""));
        p.setProperty("password", c.getString("veritabani.sifre", ""));
        p.setProperty("connectTimeout", "10");
        p.setProperty("socketTimeout", "20");
        return new org.postgresql.Driver().connect(url, p);
    }

    private String tierOf(int elo) {
        String r = "-";
        for (Object[] t : tiers) if (elo >= (int) t[1]) r = (String) t[0];
        return r;
    }

    // ------------------------------------------------------------------ Neptune kitleri

    private Class<?> neptuneClass(String n) throws ClassNotFoundException {
        Plugin p = Bukkit.getPluginManager().getPlugin("Neptune");
        if (p == null) throw new ClassNotFoundException("Neptune yok");
        return p.getClass().getClassLoader().loadClass(n);
    }

    private record KitRow(String name, String display, String material) {}

    private List<KitRow> neptuneKits() {
        List<KitRow> out = new ArrayList<>();
        try {
            Class<?> ks = neptuneClass("dev.lrxh.neptune.game.kit.KitService");
            Object svc = ks.getMethod("get").invoke(null);
            Collection<?> kits = (Collection<?>) ks.getMethod("getKits").invoke(svc);
            for (Object k : kits) {
                KitRow r = kitRow(k);
                if (r != null) out.add(r);
            }
        } catch (Throwable t) {
            getLogger().warning("Neptune kitleri okunamadi: " + t);
        }
        return out;
    }

    private KitRow kitRow(Object kit) {
        try {
            String name = String.valueOf(kit.getClass().getMethod("getName").invoke(kit));
            Object d = kit.getClass().getMethod("getDisplayName").invoke(kit);
            String display = d == null ? name : stripColors(String.valueOf(d));
            Material m = null;
            ConfigurationSection over = getConfig().getConfigurationSection("kit-materyal");
            if (over != null) for (String key : over.getKeys(false))
                if (key.equalsIgnoreCase(name)) m = Material.matchMaterial(over.getString(key, ""));
            if (m == null) {
                Object icon = kit.getClass().getMethod("getIcon").invoke(kit);
                if (icon instanceof ItemStack is && !is.getType().isAir()) m = is.getType();
            }
            return new KitRow(name.toLowerCase(Locale.ROOT), display, (m == null ? Material.IRON_SWORD : m).name());
        } catch (Throwable t) {
            return null;
        }
    }

    private static String stripColors(String s) {
        s = s.replaceAll("(?i)[&§][0-9a-fk-or]", "");
        s = s.replaceAll("(?i)&#[0-9a-f]{6}", "");
        s = s.replaceAll("<[^>]*>", "");
        return s.trim();
    }

    private KitRow findKit(String name) {
        for (KitRow k : neptuneKits()) if (k.name.equalsIgnoreCase(name)) return k;
        return null;
    }

    // ------------------------------------------------------------------ senkron

    private void syncAll() {
        List<KitRow> kits = neptuneKits();
        List<Object[]> tl = new ArrayList<>(tiers);
        db.execute(() -> {
            try (Connection c = connect()) {
                createTables(c);
                try (PreparedStatement del = c.prepareStatement("DELETE FROM tier_defs")) { del.executeUpdate(); }
                int i = 0;
                for (Object[] t : tl) {
                    try (PreparedStatement ps = c.prepareStatement("INSERT INTO tier_defs (name, elo, color, material, ord) VALUES (?,?,?,?,?)")) {
                        ps.setString(1, (String) t[0]);
                        ps.setInt(2, (int) t[1]);
                        ps.setString(3, (String) t[2]);
                        ps.setString(4, (String) t[3]);
                        ps.setInt(5, i++);
                        ps.executeUpdate();
                    }
                }
                int o = 0;
                for (KitRow k : kits) upsertKit(c, k, o++);
                bump(c);
                getLogger().info("Veritabani senkronlandi: " + tl.size() + " tier, " + kits.size() + " kit.");
            } catch (Throwable t) {
                getLogger().warning("Veritabani senkron hatasi: " + t.getMessage());
            }
        });
    }

    private void createTables(Connection c) throws Exception {
        try (Statement st = c.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS tier_defs (name TEXT PRIMARY KEY, elo INT NOT NULL, color TEXT NOT NULL, material TEXT NOT NULL, ord INT NOT NULL DEFAULT 0)");
            st.execute("CREATE TABLE IF NOT EXISTS tier_kits (name TEXT PRIMARY KEY, display TEXT NOT NULL, material TEXT NOT NULL, ord INT NOT NULL DEFAULT 0)");
            st.execute("CREATE TABLE IF NOT EXISTS tier_entries (uuid TEXT NOT NULL, name TEXT NOT NULL, kit TEXT NOT NULL, elo INT NOT NULL, platform TEXT NOT NULL DEFAULT 'java', updated_at TIMESTAMPTZ NOT NULL DEFAULT now(), PRIMARY KEY (uuid, kit))");
            st.execute("CREATE INDEX IF NOT EXISTS tier_entries_kit_elo ON tier_entries (kit, elo DESC)");
            st.execute("CREATE TABLE IF NOT EXISTS tier_meta (k TEXT PRIMARY KEY, v BIGINT NOT NULL)");
            st.execute("INSERT INTO tier_meta (k, v) VALUES ('version', 0) ON CONFLICT DO NOTHING");
        }
    }

    private void upsertKit(Connection c, KitRow k, int ord) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO tier_kits (name, display, material, ord) VALUES (?,?,?,?) ON CONFLICT (name) DO UPDATE SET display=EXCLUDED.display, material=EXCLUDED.material, ord=EXCLUDED.ord")) {
            ps.setString(1, k.name);
            ps.setString(2, k.display);
            ps.setString(3, k.material);
            ps.setInt(4, ord);
            ps.executeUpdate();
        }
    }

    private void bump(Connection c) throws Exception {
        try (Statement st = c.createStatement()) {
            st.executeUpdate("UPDATE tier_meta SET v = v + 1 WHERE k = 'version'");
        }
    }

    // ------------------------------------------------------------------ Neptune'dan toplu aktarim

    private volatile boolean importing = false;

    /** Neptune'un kayitli tum oyuncularinin kit ELO'sunu okuyup (oynamis olanlar) veritabanina ekler. ELO degerini ezmez, sadece ismi gunceller. */
    private void importAll(CommandSender s) {
        final Object psvc;
        final java.lang.reflect.Method getProfile;
        try {
            Class<?> pc = neptuneClass("dev.lrxh.neptune.profile.ProfileService");
            psvc = pc.getMethod("get").invoke(null);
            getProfile = pc.getMethod("getProfile", UUID.class);
        } catch (Throwable t) {
            msg(s, "&cNeptune profil servisi bulunamadi: " + t);
            return;
        }
        OfflinePlayer[] all = Bukkit.getOfflinePlayers();
        List<UUID> ids = new ArrayList<>();
        for (OfflinePlayer op : all) if (op.getName() != null) ids.add(op.getUniqueId());
        if (ids.isEmpty()) { msg(s, "&eKayitli oyuncu bulunamadi."); return; }
        importing = true;
        msg(s, "&aAktarim basladi: &f" + ids.size() + " &aoyuncu taraniyor. Bitince haber verecegim.");
        final int[] stat = {0, 0, 0}; // oyuncu, kayit, hata
        final java.util.concurrent.atomic.AtomicInteger idx = new java.util.concurrent.atomic.AtomicInteger();
        new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                // her tick 2 oyuncu
                for (int n = 0; n < 2; n++) {
                    int i = idx.getAndIncrement();
                    if (i >= ids.size()) {
                        cancel();
                        importing = false;
                        db.execute(() -> {
                            try (Connection c = connect()) { bump(c); } catch (Throwable ignored) { }
                            reply(s, "&aAktarim bitti. &f" + stat[0] + " &aoyuncu, &f" + stat[1] + " &akit kaydi eklendi" + (stat[2] > 0 ? " &7(" + stat[2] + " hata)" : "") + ".");
                        });
                        return;
                    }
                    importOne(ids.get(i), psvc, getProfile, stat);
                }
            }
        }.runTaskTimer(YediliTier.this, 20L, 1L);
    }

    @SuppressWarnings("unchecked")
    private void importOne(UUID id, Object psvc, java.lang.reflect.Method getProfile, int[] stat) {
        try {
            Object fut = getProfile.invoke(psvc, id);
            ((java.util.concurrent.CompletableFuture<Object>) fut).orTimeout(8, java.util.concurrent.TimeUnit.SECONDS).whenComplete((prof, err) -> {
                try {
                    if (err != null || prof == null) { stat[2]++; return; }
                    Object gd = prof.getClass().getMethod("getGameData").invoke(prof);
                    OfflinePlayer op = Bukkit.getOfflinePlayer(id);
                    String name = op.getName();
                    if (name == null || name.isBlank()) {
                        try { name = String.valueOf(prof.getClass().getMethod("getUsername").invoke(prof)); } catch (Throwable t) { name = null; }
                    }
                    if (name == null || name.equals("null") || name.equalsIgnoreCase("username")) return;
                    Map<Object, Object> kd = (Map<Object, Object>) gd.getClass().getMethod("getKitDataInternal").invoke(gd);
                    if (name == null) return;
                    List<Object[]> rows = new ArrayList<>(); // kit, elo
                    for (Map.Entry<Object, Object> e : kd.entrySet()) {
                        Object kd1 = e.getValue();
                        int wins = (int) kd1.getClass().getMethod("getWins").invoke(kd1);
                        int losses = (int) kd1.getClass().getMethod("getLosses").invoke(kd1);
                        if (wins + losses <= 0) continue;
                        int elo = (int) kd1.getClass().getMethod("getElo").invoke(kd1);
                        KitRow kr = kitRow(e.getKey());
                        if (kr == null) continue;
                        rows.add(new Object[]{kr, elo});
                    }
                    if (rows.isEmpty()) return;
                    final String fname = name;
                    final String plat = bedrock(id, fname) ? "bedrock" : "java";
                    stat[0]++;
                    db.execute(() -> {
                        try (Connection c = connect()) {
                            for (Object[] r : rows) {
                                KitRow kr = (KitRow) r[0];
                                upsertKit(c, kr, 0);
                                try (PreparedStatement ps = c.prepareStatement(
                                        "INSERT INTO tier_entries (uuid, name, kit, elo, platform, updated_at) VALUES (?,?,?,?,?, now()) ON CONFLICT (uuid, kit) DO UPDATE SET name=EXCLUDED.name, platform=EXCLUDED.platform")) {
                                    ps.setString(1, id.toString());
                                    ps.setString(2, fname);
                                    ps.setString(3, kr.name);
                                    ps.setInt(4, (int) r[1]);
                                    ps.setString(5, plat);
                                    stat[1] += ps.executeUpdate();
                                }
                            }
                        } catch (Throwable t) {
                            stat[2]++;
                        }
                    });
                } catch (Throwable t) {
                    stat[2]++;
                }
            });
        } catch (Throwable t) {
            stat[2]++;
        }
    }

    // ------------------------------------------------------------------ komut

    private void msg(CommandSender s, String text) {
        Component c = legacy.deserialize(text);
        s.sendMessage(c);
    }

    private static boolean bedrock(UUID id, String name) {
        return id.getMostSignificantBits() == 0L || name.startsWith(".");
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("yeditier.admin")) {
            msg(s, getConfig().getString("mesaj.yetki-yok", "&cYetkin yok."));
            return true;
        }
        if (a.length == 0) {
            msg(s, getConfig().getString("mesaj.kullanim", ""));
            return true;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                reloadConfig();
                loadTiers();
                syncAll();
                msg(s, "&aYenilendi, veritabani senkronlaniyor.");
            }
            case "set" -> {
                if (a.length < 4) { msg(s, "&e/tier set <oyuncu> <kit> <elo>"); return true; }
                int elo;
                try { elo = Integer.parseInt(a[3]); } catch (NumberFormatException e) { msg(s, "&cELO sayi olmali."); return true; }
                if (elo < 0 || elo > 100000) { msg(s, "&cELO 0-100000 arasi olmali."); return true; }
                UUID id = resolve(a[1]);
                if (id == null) { msg(s, "&cOyuncu bulunamadi (hic girmemis olabilir): " + a[1]); return true; }
                String pname = nameOf(id, a[1]);
                String kitName = a[2].toLowerCase(Locale.ROOT);
                KitRow kr = findKit(kitName);
                if (kr == null) {
                    List<String> names = new ArrayList<>();
                    for (KitRow k : neptuneKits()) names.add(k.name);
                    if (!names.isEmpty()) { msg(s, "&cBoyle bir kit yok. Kitler: &f" + String.join(", ", names)); return true; }
                    kr = new KitRow(kitName, kitName, "IRON_SWORD");
                }
                final KitRow kit = kr;
                final String plat = bedrock(id, pname) ? "bedrock" : "java";
                final int e = elo;
                db.execute(() -> {
                    try (Connection c = connect()) {
                        createTables(c);
                        upsertKit(c, kit, 0);
                        try (PreparedStatement ps = c.prepareStatement(
                                "INSERT INTO tier_entries (uuid, name, kit, elo, platform, updated_at) VALUES (?,?,?,?,?, now()) "
                                        + "ON CONFLICT (uuid, kit) DO UPDATE SET name=EXCLUDED.name, elo=EXCLUDED.elo, platform=EXCLUDED.platform, updated_at=now()")) {
                            ps.setString(1, id.toString());
                            ps.setString(2, pname);
                            ps.setString(3, kit.name);
                            ps.setInt(4, e);
                            ps.setString(5, plat);
                            ps.executeUpdate();
                        }
                        bump(c);
                        reply(s, "&a" + pname + " &7-> &f" + kit.display + " &7: &e" + tierOf(e) + " &7(" + e + " ELO) &akaydedildi.");
                    } catch (Throwable t) {
                        reply(s, "&cVeritabani hatasi: " + t.getMessage());
                    }
                });
            }
            case "delete", "sil" -> {
                if (a.length < 3) { msg(s, "&e/tier delete <oyuncu> <kit>"); return true; }
                UUID id = resolve(a[1]);
                if (id == null) { msg(s, "&cOyuncu bulunamadi: " + a[1]); return true; }
                String pname = nameOf(id, a[1]);
                String kitName = a[2].toLowerCase(Locale.ROOT);
                db.execute(() -> {
                    try (Connection c = connect()) {
                        int n;
                        try (PreparedStatement ps = c.prepareStatement("DELETE FROM tier_entries WHERE uuid=? AND kit=?")) {
                            ps.setString(1, id.toString());
                            ps.setString(2, kitName);
                            n = ps.executeUpdate();
                        }
                        if (n > 0) bump(c);
                        reply(s, n > 0 ? "&a" + pname + " oyuncusunun &f" + kitName + " &atieri silindi."
                                : "&e" + pname + " oyuncusunun &f" + kitName + " &etieri zaten yok.");
                    } catch (Throwable t) {
                        reply(s, "&cVeritabani hatasi: " + t.getMessage());
                    }
                });
            }
            case "import", "aktar" -> {
                if (importing) { msg(s, "&eAktarim zaten suruyor."); return true; }
                importAll(s);
            }
            case "bilgi", "info" -> {
                if (a.length < 2) { msg(s, "&e/tier bilgi <oyuncu>"); return true; }
                UUID id = resolve(a[1]);
                if (id == null) { msg(s, "&cOyuncu bulunamadi: " + a[1]); return true; }
                String pname = nameOf(id, a[1]);
                db.execute(() -> {
                    try (Connection c = connect();
                         PreparedStatement ps = c.prepareStatement("SELECT kit, elo FROM tier_entries WHERE uuid=? ORDER BY elo DESC")) {
                        ps.setString(1, id.toString());
                        try (ResultSet rs = ps.executeQuery()) {
                            StringBuilder sb = new StringBuilder("&b" + pname + " &7tierleri: ");
                            boolean any = false;
                            while (rs.next()) {
                                any = true;
                                sb.append("&f").append(rs.getString(1)).append(" &e").append(tierOf(rs.getInt(2)))
                                        .append(" &7(").append(rs.getInt(2)).append(")&8, ");
                            }
                            reply(s, any ? sb.toString() : "&e" + pname + " icin kayitli tier yok.");
                        }
                    } catch (Throwable t) {
                        reply(s, "&cVeritabani hatasi: " + t.getMessage());
                    }
                });
            }
            default -> msg(s, getConfig().getString("mesaj.kullanim", ""));
        }
        return true;
    }

    private void reply(CommandSender s, String text) {
        Bukkit.getScheduler().runTask(this, () -> msg(s, text));
    }

    @SuppressWarnings("deprecation")
    private UUID resolve(String name) {
        Player p = Bukkit.getPlayerExact(name);
        if (p != null) return p.getUniqueId();
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(name);
        if (op != null) return op.getUniqueId();
        return null;
    }

    private String nameOf(UUID id, String fallback) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) return p.getName();
        OfflinePlayer op = Bukkit.getOfflinePlayer(id);
        return op.getName() != null ? op.getName() : fallback;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("yeditier.admin")) return List.of();
        List<String> out = new ArrayList<>();
        if (a.length == 1) out.addAll(List.of("set", "delete", "bilgi", "import", "reload"));
        else if (a.length == 2 && !a[0].equalsIgnoreCase("reload")) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        else if (a.length == 3 && (a[0].equalsIgnoreCase("set") || a[0].equalsIgnoreCase("delete"))) for (KitRow k : neptuneKits()) out.add(k.name);
        else if (a.length == 4 && a[0].equalsIgnoreCase("set")) for (Object[] t : tiers) out.add(String.valueOf(t[1]));
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
