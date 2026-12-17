package net.yedili.plugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.help.HelpTopic;
import org.bukkit.plugin.java.JavaPlugin;
import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * YediliPlugin: /komutengelle <komut> ile bir komut op olmayan oyunculara kapatilir.
 * Engelli komut: yazilinca "bilinmeyen komut" hatasi verir, tab ve /help listesinde gorunmez.
 * /komutengelleme <komut> engeli kaldirir. Sadece op'lar ve konsol kullanabilir.
 * Paper/Purpur 1.21.11 ve 26.1.x ile calisir (tek jar).
 */
public final class YediliPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final LegacyComponentSerializer LEG = LegacyComponentSerializer.legacyAmpersand();
    private static final String HELP_PERM = "yediliplugin.gorunur";
    private static final Set<String> SELF = Set.of("komutengelle", "komutengelleme");

    private final Set<String> blocked = ConcurrentHashMap.newKeySet();
    private File dataFile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "engellenen.yml");
        load();
        getServer().getPluginManager().registerEvents(this, this);
        for (String c : SELF) {
            var cmd = getCommand(c);
            if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }
        }
        // komut/yardim tablolari sunucu acildiktan sonra hazir olur
        getServer().getScheduler().runTaskLater(this, this::applyHelp, 40L);
        getLogger().info("YediliPlugin hazir. Engelli komut sayisi: " + blocked.size());
    }

    // ------------------------------------------------------------------ kayit
    private void load() {
        blocked.clear();
        if (!dataFile.exists()) return;
        for (String s : YamlConfiguration.loadConfiguration(dataFile).getStringList("engellenen")) {
            if (s != null && !s.isBlank()) blocked.add(s.toLowerCase(Locale.ROOT));
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("engellenen", new ArrayList<>(new TreeSet<>(blocked)));
        try {
            getDataFolder().mkdirs();
            y.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("engellenen.yml kaydedilemedi: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ yardimcilar
    private Component msg(String key) {
        return LEG.deserialize(getConfig().getString("mesaj.on-ek", "") + getConfig().getString("mesaj." + key, ""));
    }

    private Component msg(String key, String komut) {
        return LEG.deserialize(getConfig().getString("mesaj.on-ek", "")
                + getConfig().getString("mesaj." + key, "").replace("{komut}", komut).replace("{liste}", komut));
    }

    /**
     * Vanilla "bilinmeyen komut" hatasi. Metinler cevrilebilir bilesen oldugu icin oyuncunun
     * Minecraft diline gore istemci tarafinda cevrilir (Bedrock/Geyser'da da oyuncu diline gore).
     * Gorunum: kirmizi baslik, altta altı çizili kirmizi komut + italik kirmizi "<--[BURASI]".
     */
    private Component unknown(String typed) {
        if (!getConfig().getString("mesaj.mod", "vanilla").equalsIgnoreCase("vanilla")) {
            return LEG.deserialize(getConfig().getString("mesaj.bilinmeyen", "&cUnknown command. Type \"/help\" for help."));
        }
        String line = typed == null ? "" : typed;
        while (line.startsWith("/")) line = line.substring(1);
        return Component.translatable("command.unknown.command").color(NamedTextColor.RED)
                .append(Component.newline())
                .append(Component.text(line, NamedTextColor.RED, TextDecoration.UNDERLINED))
                .append(Component.translatable("command.context.here").color(NamedTextColor.RED).decorate(TextDecoration.ITALIC));
    }

    private static boolean privileged(CommandSender s) {
        return s.isOp() || !(s instanceof Player);
    }

    /** Yazilan ismi (takma ad / eklenti:komut) asil komut adina cevirir. */
    private String canon(String raw) {
        String n = raw.toLowerCase(Locale.ROOT);
        while (n.startsWith("/")) n = n.substring(1);
        Command c = Bukkit.getCommandMap().getCommand(n);
        if (c != null) return c.getName().toLowerCase(Locale.ROOT);
        int i = n.indexOf(':');
        if (i >= 0 && i < n.length() - 1) {
            String tail = n.substring(i + 1);
            Command c2 = Bukkit.getCommandMap().getCommand(tail);
            return c2 != null ? c2.getName().toLowerCase(Locale.ROOT) : tail;
        }
        return n;
    }

    private boolean hiddenFromPlayers(String label) {
        String c = canon(label);
        return blocked.contains(c) || SELF.contains(c);
    }

    /** Engelli komutlarin /help kaydini sadece op'lara gorunur yapar. */
    private void applyHelp() {
        try {
            for (String name : blocked) setHelpVisible(name, false);
            for (String name : SELF) setHelpVisible(name, false);
        } catch (Throwable t) {
            getLogger().warning("Yardim listesi guncellenemedi: " + t);
        }
    }

    private void setHelpVisible(String name, boolean visible) {
        HelpTopic t = Bukkit.getHelpMap().getHelpTopic("/" + name);
        if (t != null) t.amendCanSee(visible ? null : HELP_PERM);
    }

    private void refreshPlayers() {
        for (Player p : Bukkit.getOnlinePlayers()) p.updateCommands();
    }

    // ------------------------------------------------------------------ olaylar
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (p.isOp()) return;
        String m = e.getMessage();
        if (m.length() < 2) return;
        int sp = m.indexOf(' ');
        String label = m.substring(1, sp < 0 ? m.length() : sp);
        if (label.isEmpty()) return;
        if (hiddenFromPlayers(label)) {
            e.setCancelled(true);
            p.sendMessage(unknown(m));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandList(PlayerCommandSendEvent e) {
        if (e.getPlayer().isOp()) return;
        e.getCommands().removeIf(this::hiddenFromPlayers);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTab(AsyncTabCompleteEvent e) {
        if (!(e.getSender() instanceof Player p) || p.isOp()) return;
        String buf = e.getBuffer();
        if (!buf.startsWith("/") || buf.length() < 2) return;
        int sp = buf.indexOf(' ');
        String label = buf.substring(1, sp < 0 ? buf.length() : sp);
        if (!label.isEmpty() && hiddenFromPlayers(label)) {
            e.setCompletions(Collections.emptyList());
            e.setHandled(true);
        }
    }

    @EventHandler
    public void onServerLoad(ServerLoadEvent e) {
        applyHelp();
    }

    // ------------------------------------------------------------------ komutlar
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!privileged(s)) { s.sendMessage(unknown(label + (a.length > 0 ? " " + String.join(" ", a) : ""))); return true; }
        boolean block = cmd.getName().equalsIgnoreCase("komutengelle");
        if (a.length < 1) {
            s.sendMessage(msg(block ? "kullanim-engelle" : "kullanim-engelleme"));
            if (blocked.isEmpty()) s.sendMessage(msg("liste-bos"));
            else s.sendMessage(msg("liste", String.join(", ", new TreeSet<>(blocked))));
            return true;
        }
        String c = canon(a[0]);
        if (c.isEmpty()) { s.sendMessage(msg("kullanim-engelle")); return true; }
        if (block) {
            if (SELF.contains(c)) { s.sendMessage(msg("kendini-engelleme")); return true; }
            if (!blocked.add(c)) { s.sendMessage(msg("zaten-engelli", c)); return true; }
            save();
            setHelpVisible(c, false);
            refreshPlayers();
            s.sendMessage(msg("engellendi", c));
            if (Bukkit.getCommandMap().getCommand(c) == null) s.sendMessage(msg("bulunamadi-uyari"));
        } else {
            if (!blocked.remove(c)) { s.sendMessage(msg("engelli-degil", c)); return true; }
            save();
            setHelpVisible(c, true);
            refreshPlayers();
            s.sendMessage(msg("engel-kaldirildi", c));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!privileged(s) || a.length != 1) return List.of();
        String pre = a[0].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (cmd.getName().equalsIgnoreCase("komutengelleme")) {
            for (String b : new TreeSet<>(blocked)) if (b.startsWith(pre)) out.add(b);
        } else {
            for (String k : new TreeSet<>(Bukkit.getCommandMap().getKnownCommands().keySet())) {
                if (!k.contains(":") && k.startsWith(pre) && !blocked.contains(k) && !SELF.contains(k)) out.add(k);
            }
        }
        return out;
    }
}
