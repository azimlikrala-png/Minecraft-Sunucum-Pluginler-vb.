package net.yedili.towny;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** messages.yml: tum oyun ici yazilar ve rutbe adlari buradan okunur. */
final class Messages {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();

    private final YediliTowny pl;
    private FileConfiguration cfg;
    private final Set<String> warned = new HashSet<>();
    String prefix = "&8[&6&lYediliTOWNY&8] &r";

    Messages(YediliTowny pl) { this.pl = pl; reload(); }

    static Component c(String legacy) { return LEGACY.deserialize(legacy); }

    void reload() {
        File f = new File(pl.getDataFolder(), "messages.yml");
        if (!f.exists()) pl.saveResource("messages.yml", false);
        cfg = YamlConfiguration.loadConfiguration(f);
        try (InputStream in = pl.getResource("messages.yml")) {
            if (in != null) {
                YamlConfiguration def = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
                boolean changed = false;
                for (String k : def.getKeys(true)) {
                    if (def.isConfigurationSection(k) || cfg.contains(k)) continue;
                    cfg.set(k, def.get(k));
                    changed = true;
                }
                if (changed) cfg.save(f);
            }
        } catch (Exception ex) {
            pl.getLogger().warning("messages.yml birlestirilemedi: " + ex);
        }
        prefix = cfg.getString("onek", prefix);
    }

    /** Ham metin (renk kodlu, onek yok). kv: {anahtar} -> deger ciftleri. */
    String raw(String key, String... kv) {
        String s = cfg.getString(key);
        if (s == null) {
            if (warned.add(key)) pl.getLogger().warning("messages.yml'de eksik anahtar: " + key);
            s = key;
        }
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", kv[i + 1]);
        return s;
    }

    List<String> list(String key) { return cfg.getStringList(key); }

    void send(CommandSender to, String key, String... kv) { to.sendMessage(c(prefix + raw(key, kv))); }

    void sendRaw(CommandSender to, String key, String... kv) { to.sendMessage(c(raw(key, kv))); }

    String rank(Model.Rank r) {
        return switch (r) {
            case BASKAN -> raw("rutbe.baskan");
            case YARDIMCI -> raw("rutbe.yardimci");
            case SAKIN -> raw("rutbe.sakin");
        };
    }
}
