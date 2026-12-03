package net.yedili.box;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/** Config'ten okunan ek guc tanimlari (market/depo/GUI). */
final class Powers {
    record Def(String id, String name, String desc, String type, long price, Set<String> applies,
               String effect, double seconds, int amp, double amount, double chance) {
        boolean fits(String kind) {
            if (applies.contains("all") || applies.contains(kind)) return true;
            if (applies.contains("weapon") && YItem.WEAPONS.contains(kind)) return true;
            if (applies.contains("armor") && YItem.ARMOR.contains(kind)) return true;
            return applies.contains("tool") && (kind.equals("pickaxe") || kind.equals("silkpick") || kind.equals("axe") || kind.equals("shovel"));
        }
    }

    final Map<String, Def> all = new LinkedHashMap<>();

    void load(FileConfiguration c) {
        all.clear();
        ConfigurationSection s = c.getConfigurationSection("powers");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection p = s.getConfigurationSection(id);
            if (p == null) continue;
            all.put(id, new Def(id, p.getString("name", id), p.getString("desc", ""), p.getString("type", "hit-effect"),
                    p.getLong("price", 1000), new HashSet<>(p.getStringList("applies")), p.getString("effect", "poison"),
                    p.getDouble("seconds", 3), p.getInt("amplifier", 0), p.getDouble("amount", 0), p.getDouble("chance", 1.0)));
        }
    }

    List<Def> forKind(String kind) {
        List<Def> out = new ArrayList<>();
        for (Def d : all.values()) if (d.fits(kind)) out.add(d);
        return out;
    }
}
