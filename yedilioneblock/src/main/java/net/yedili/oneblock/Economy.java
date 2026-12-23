package net.yedili.oneblock;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class Economy {
    private final YediliOneBlock pl;
    private final File file;
    private final Map<UUID, Double> bal = new HashMap<>();
    private boolean dirty;

    Economy(YediliOneBlock pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "bakiyeler.yml");
        load();
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            try {
                bal.put(UUID.fromString(k), y.getDouble(k));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    synchronized void save() {
        if (!dirty) return;
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Double> e : bal.entrySet()) y.set(e.getKey().toString(), e.getValue());
        try {
            y.save(file);
            dirty = false;
        } catch (IOException ex) {
            pl.getLogger().warning("Bakiyeler kaydedilemedi: " + ex.getMessage());
        }
    }

    synchronized double get(UUID id) {
        Double v = bal.get(id);
        if (v == null) {
            v = pl.getConfig().getDouble("baslangic-bakiye", 1000);
            bal.put(id, v);
            dirty = true;
        }
        return v;
    }

    synchronized void set(UUID id, double v) {
        bal.put(id, Money.round(Math.max(0, v)));
        dirty = true;
    }

    synchronized boolean has(UUID id, double v) {
        return get(id) + 0.001 >= v;
    }

    synchronized void add(UUID id, double v) {
        set(id, get(id) + v);
    }

    synchronized boolean take(UUID id, double v) {
        if (!has(id, v)) return false;
        set(id, get(id) - v);
        return true;
    }
}
