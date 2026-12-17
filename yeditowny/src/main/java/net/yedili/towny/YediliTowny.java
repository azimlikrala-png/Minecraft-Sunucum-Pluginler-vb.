package net.yedili.towny;

import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** YediliTowny: Gercek Dunya haritasi icin Towny (Java + Bedrock, dahili ekonomi, Neon/SQLite, Squaremap). */
public final class YediliTowny extends JavaPlugin {
    Messages msg;
    Database db;
    TownManager towns;
    EconomyManager eco;
    WarManager wars;
    FlyManager fly;
    Ayarlar settings;
    TpaManager tpa;
    AfkManager afk;
    ChatPrompt prompt;
    JobAndShopManager jobs;
    MapHookManager map;
    WebMap webMap;
    static final String DEFAULT_MAP_URL = "http://yedilitowny.esteonai.com:25589";

    /** Gecerli harita linki (bozuksa varsayilan). */
    String mapUrl() {
        String site = getConfig().getString("canli-harita.site-url", "");
        if (validUrl(site)) return site.trim();
        String u = getConfig().getString("harita.url", "");
        return validUrl(u) ? u.trim() : DEFAULT_MAP_URL;
    }

    static boolean validUrl(String u) {
        if (u == null) return false;
        try {
            java.net.URI uri = java.net.URI.create(u.trim());
            return uri.getHost() != null && uri.getScheme() != null && (uri.getScheme().equals("http") || uri.getScheme().equals("https"));
        } catch (Exception e) { return false; }
    }

    TownGUI gui;
    ShopManager shop;
    ShopGUI shopGui;
    RtpManager rtp;
    CombatManager combat;
    ProtectionListener prot;

    private int mapCounter;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        mergeConfigDefaults();
        {   // bozuk / eski harita linkini duzelt
            String cur = getConfig().getString("harita.url", "");
            if (!validUrl(cur) || cur.contains("harita.yedilitowny.esteonai.com")) {
                getConfig().set("harita.url", DEFAULT_MAP_URL);
                saveConfig();
            }
        }
        msg = new Messages(this);
        db = new Database(this);
        if (!db.connect()) {
            getLogger().severe("Veritabani acilamadi, eklenti kapatiliyor.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        towns = new TownManager(this);
        eco = new EconomyManager(this);
        wars = new WarManager(this);
        jobs = new JobAndShopManager(this);
        map = new MapHookManager(this);
        gui = new TownGUI(this);
        prot = new ProtectionListener(this);
        shop = new ShopManager(this);
        shopGui = new ShopGUI(this);
        rtp = new RtpManager(this);
        combat = new CombatManager(this);
        shop.load();
        towns.load();
        wars.load();
        map.init();
        webMap = new WebMap(this);
        webMap.init();

        getServer().getPluginManager().registerEvents(jobs, this);
        getServer().getPluginManager().registerEvents(gui, this);
        getServer().getPluginManager().registerEvents(prot, this);
        getServer().getPluginManager().registerEvents(wars, this);
        getServer().getPluginManager().registerEvents(shopGui, this);
        getServer().getPluginManager().registerEvents(rtp, this);
        getServer().getPluginManager().registerEvents(combat, this);
        combat.start();
        rtp.startFiller();

        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            try { new TownyPapi(this).register(); getLogger().info("PlaceholderAPI: %yeditowny_...% hazir."); }
            catch (Throwable t) { getLogger().warning("PlaceholderAPI baglanamadi: " + t); }
        }

        TownCommand tc = new TownCommand(this);
        NationCommand nc = new NationCommand(this);
        EconomyCommands ec = new EconomyCommands(this);
        bind("town", tc, tc);
        bind("yeditilowny", tc, tc);
        bind("nation", nc, nc);
        MiscCommands mc = new MiscCommands(this);
        bind("shop", mc, null);
        bind("rtp", mc, null);
        bind("spawn", mc, null);
        for (String c : new String[]{"bakiye", "paragonder", "ekonomi", "enflasyon", "altinbozdur", "meslek", "sat", "harita"}) bind(c, ec, ec);

        var sch = getServer().getScheduler();
        sch.runTaskTimer(this, () -> towns.flush(), 200L, 200L);
        sch.runTaskTimer(this, () -> towns.dailyCheck(), 1200L, 1200L);
        sch.runTaskTimer(this, () -> wars.tick(), 20L, 20L);
        fly = new FlyManager(this);
        getServer().getPluginManager().registerEvents(fly, this);
        bind("fly", fly, null);
        sch.runTaskTimer(this, () -> fly.tick(), 10L, 10L);
        prompt = new ChatPrompt(this);
        settings = new Ayarlar(this);
        tpa = new TpaManager(this);
        afk = new AfkManager(this);
        var pm = getServer().getPluginManager();
        pm.registerEvents(prompt, this);
        pm.registerEvents(settings, this);
        pm.registerEvents(tpa, this);
        pm.registerEvents(afk, this);
        bind("ayarlar", settings, null);
        for (String c : new String[]{"tpa", "tpahere", "tpaccept", "tpahereaccept", "tpadeny", "tpaheredeny"}) bind(c, tpa, tpa);
        bind("afk", afk, afk);
        sch.runTaskTimer(this, () -> afk.tick(), 20L, 20L);
        sch.runTaskTimer(this, () -> settings.tick(), 100L, 100L);
        sch.runTaskTimer(this, () -> tpa.purge(), 600L, 600L);
        sch.runTaskTimer(this, () -> {
            mapCounter += 5;
            boolean force = mapCounter >= Math.max(10, getConfig().getInt("harita.yenileme-saniye", 60));
            if (force) mapCounter = 0;
            map.tick(force);
        }, 100L, 100L);
        long border = Math.max(4, getConfig().getLong("sinir.parcacik-aralik-tick", 10));
        sch.runTaskTimer(this, () -> prot.borderTick(), 40L, border);
        getLogger().info("YediliTowny hazir. Veritabani: " + (db.postgres ? "PostgreSQL (Neon)" : "SQLite"));
    }

    private void bind(String name, CommandExecutor ex, org.bukkit.command.TabCompleter tab) {
        PluginCommand c = getCommand(name);
        if (c == null) { getLogger().warning("plugin.yml'de komut yok: " + name); return; }
        c.setExecutor(ex);
        if (tab != null) c.setTabCompleter(tab);
    }

    /** config.yml'e sonradan eklenen ayarlari mevcut dosyaya ekler (yorumlar bozulmasin diye sadece eksik varsa yazar). */
    private void mergeConfigDefaults() {
        try (InputStream in = getResource("config.yml")) {
            if (in == null) return;
            YamlConfiguration def = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String k : def.getKeys(true)) {
                if (def.isConfigurationSection(k) || getConfig().contains(k)) continue;
                getConfig().set(k, def.get(k));
                changed = true;
            }
            if (changed) saveConfig();
        } catch (Exception e) {
            getLogger().warning("config.yml birlestirilemedi: " + e);
        }
    }

    void reloadAll() {
        reloadConfig();
        msg.reload();
        jobs.reload();
        shop.load();
        map.markDirty();
    }

    @Override
    public void onDisable() {
        if (towns != null) towns.flush();
        if (map != null) map.shutdown();
        if (webMap != null) webMap.shutdown();
        if (db != null) db.close(true);
    }
}
