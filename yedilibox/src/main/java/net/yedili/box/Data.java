package net.yedili.box;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Oyuncu verisi: seviye XP'si, para, kill/olum, oynama suresi, ek guc deposu. */
final class Data {
    static final class PD {
        long xp, coins, kills, deaths, playMin;
        boolean noFx;
        long bounty, protEnd;
        long rp, sonPuan;
        boolean rpSet;
        String rutbe;
        final Map<String, Long> kit = new HashMap<>(); // kit id -> yeniden alinabilecegi zaman (ms)
        boolean protActive, protDone;
        final Map<String, Integer> depot = new HashMap<>();
        final Map<UUID, List<Long>> recent = new HashMap<>(); // kilitli kill farm takibi (kaydedilmez)
    }

    private final File file;
    final Map<UUID, PD> map = new HashMap<>();

    Data(File dir) {
        this.file = new File(dir, "playerdata.yml");
    }

    PD get(UUID u) { return map.computeIfAbsent(u, k -> new PD()); }

    void load() {
        map.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("players");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                PD d = new PD();
                ConfigurationSection p = s.getConfigurationSection(k);
                d.xp = p.getLong("xp"); d.coins = p.getLong("coins"); d.kills = p.getLong("kills");
                d.deaths = p.getLong("deaths"); d.playMin = p.getLong("play"); d.noFx = p.getBoolean("nofx"); d.bounty = p.getLong("bounty"); d.protEnd = p.getLong("protend"); d.protActive = p.getBoolean("protactive"); d.protDone = p.getBoolean("protdone");
                d.rpSet = p.contains("rp"); d.rp = p.getLong("rp"); d.sonPuan = p.getLong("sonpuan"); d.rutbe = p.getString("rutbe");
                ConfigurationSection kc = p.getConfigurationSection("kit");
                if (kc != null) for (String id : kc.getKeys(false)) d.kit.put(id, kc.getLong(id));
                ConfigurationSection dep = p.getConfigurationSection("depot");
                if (dep != null) for (String id : dep.getKeys(false)) d.depot.put(id, dep.getInt(id));
                map.put(UUID.fromString(k), d);
            } catch (Exception ignored) { }
        }
    }

    synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, PD> e : new ArrayList<>(map.entrySet())) {
            String b = "players." + e.getKey();
            PD d = e.getValue();
            y.set(b + ".xp", d.xp); y.set(b + ".coins", d.coins); y.set(b + ".kills", d.kills);
            y.set(b + ".deaths", d.deaths); y.set(b + ".play", d.playMin);
            if (d.noFx) y.set(b + ".nofx", true);
            if (d.rpSet) { y.set(b + ".rp", d.rp); y.set(b + ".sonpuan", d.sonPuan); if (d.rutbe != null) y.set(b + ".rutbe", d.rutbe); }
            if (d.bounty > 0) y.set(b + ".bounty", d.bounty);
            if (d.protEnd > 0) { y.set(b + ".protend", d.protEnd); y.set(b + ".protactive", d.protActive); y.set(b + ".protdone", d.protDone); }
            for (Map.Entry<String, Long> k : d.kit.entrySet())
                if (k.getValue() > System.currentTimeMillis()) y.set(b + ".kit." + k.getKey(), k.getValue());
            for (Map.Entry<String, Integer> p : d.depot.entrySet())
                if (p.getValue() > 0) y.set(b + ".depot." + p.getKey(), p.getValue());
        }
        try {
            File tmp = new File(file.getParentFile(), "playerdata.tmp");
            y.save(tmp);
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            ex.printStackTrace();
        }
    }

    /** 1500 -> 1.5K, 2300000 -> 2.3M, 1e9 -> 1B */
    static String fmt(long n) {
        boolean neg = n < 0;
        double v = Math.abs((double) n);
        String[] suf = {"", "K", "M", "B", "T"};
        int i = 0;
        while (v >= 1000 && i < suf.length - 1) { v /= 1000; i++; }
        String s = i == 0 ? String.valueOf((long) v) : trim(Math.floor(v * 10) / 10.0) + suf[i];
        return neg ? "-" + s : s;
    }

    private static String trim(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(d);
    }
}
