package net.yedili.helpblock;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Help komutlarini (vanilla/bukkit /help, /?, EssentialsX /help /helpop ...) tum oyunculara kapatir.
 * Op'lar dahil kimse kullanamaz; yazinca "bilinmeyen komut" hatasi alir, tab ve komut listesinde gorunmez.
 */
public final class YediliHelpEngelleyici extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final LegacyComponentSerializer LEG = LegacyComponentSerializer.legacyAmpersand();
    private final Set<String> blocked = ConcurrentHashMap.newKeySet();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        var c = getCommand("helpengelle");
        if (c != null) {
            c.setExecutor(this);
            c.setTabCompleter(this);
        }
        rebuild();
        getServer().getScheduler().runTaskLater(this, this::refresh, 20L);
        getLogger().info("YediliHelpEngelleyici hazir. Engelli: " + new TreeSet<>(blocked));
    }

    /** Config + EssentialsX takma adlarindan engel listesini kurar. */
    private void rebuild() {
        reloadConfig();
        Set<String> n = ConcurrentHashMap.newKeySet();
        for (String s : getConfig().getStringList("engellenen")) n.add(clean(s));
        Set<String> essNames = new TreeSet<>();
        for (String s : getConfig().getStringList("essentials-engellenen")) essNames.add(clean(s));
        n.addAll(essNames);
        // EssentialsX (veya baska) eklentilerin bu isimlere ait komutlarinin tum takma adlari
        try {
            Map<String, Command> known = Bukkit.getCommandMap().getKnownCommands();
            for (Command cmd : new ArrayList<>(known.values())) {
                boolean hit = n.contains(cmd.getName().toLowerCase(Locale.ROOT));
                if (!hit) continue;
                for (String al : cmd.getAliases()) n.add(clean(al));
                n.add(clean(cmd.getName()));
            }
            Plugin ess = Bukkit.getPluginManager().getPlugin("Essentials");
            if (ess != null) {
                for (Map.Entry<String, Command> e : new ArrayList<>(known.entrySet())) {
                    if (e.getValue() instanceof PluginCommand pc && pc.getPlugin() == ess
                            && essNames.contains(pc.getName().toLowerCase(Locale.ROOT))) {
                        n.add(clean(pc.getName()));
                        for (String al : pc.getAliases()) n.add(clean(al));
                    }
                }
                getLogger().info("EssentialsX bulundu, help/helpop komutlari da engellendi.");
            }
        } catch (Throwable t) {
            getLogger().warning("Komut haritasi okunamadi: " + t);
        }
        n.remove("");
        blocked.clear();
        blocked.addAll(n);
    }

    /** /help konularini (eklenti isimleri dahil) tamamen bosaltir: /help <bosluk> tab onerisi bos kalir. */
    private void clearHelp() {
        try {
            Bukkit.getHelpMap().clear();
        } catch (Throwable t) {
            getLogger().warning("Yardim konulari temizlenemedi: " + t);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSyncTab(org.bukkit.event.server.TabCompleteEvent e) {
        if (!(e.getSender() instanceof Player)) return;
        String buf = e.getBuffer();
        if (!buf.startsWith("/")) return;
        if (buf.contains(" ")) {
            if (isBlocked(firstToken(buf))) e.setCompletions(Collections.emptyList());
        } else {
            List<String> l = new ArrayList<>(e.getCompletions());
            boolean hp = getConfig().getBoolean("eklenti-oneki-gizle", true);
            if (l.removeIf(c -> isBlocked(c) || (hp && c.indexOf(':') > 0))) e.setCompletions(l);
        }
    }

    private void refresh() {
        clearHelp();
        for (Player p : Bukkit.getOnlinePlayers()) p.updateCommands();
    }

    private static String clean(String s) {
        String x = s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
        while (x.startsWith("/")) x = x.substring(1);
        return x;
    }

    /** Yazilan ismi (eklenti:komut dahil) engelli mi diye bakar. */
    private boolean isBlocked(String raw) {
        String n = clean(raw);
        if (n.isEmpty()) return false;
        if (blocked.contains(n)) return true;
        Command c = Bukkit.getCommandMap().getCommand(n);
        if (c != null) {
            if (blocked.contains(c.getName().toLowerCase(Locale.ROOT))) return true;
            for (String al : c.getAliases()) if (blocked.contains(clean(al))) return true;
        }
        int i = n.indexOf(':');
        if (i >= 0 && i < n.length() - 1) return blocked.contains(n.substring(i + 1));
        return false;
    }

    private Component unknown(String typed) {
        if (!getConfig().getString("mesaj.mod", "vanilla").equalsIgnoreCase("vanilla")) {
            return LEG.deserialize(getConfig().getString("mesaj.bilinmeyen", "&cUnknown command."));
        }
        String line = clean(typed);
        return Component.translatable("command.unknown.command").color(NamedTextColor.RED)
                .append(Component.newline())
                .append(Component.text(line, NamedTextColor.RED, TextDecoration.UNDERLINED))
                .append(Component.translatable("command.context.here").color(NamedTextColor.RED).decorate(TextDecoration.ITALIC));
    }

    private static String firstToken(String msg) {
        String m = msg.trim();
        while (m.startsWith("/")) m = m.substring(1);
        int sp = m.indexOf(' ');
        return sp < 0 ? m : m.substring(0, sp);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCmd(PlayerCommandPreprocessEvent e) {
        if (isBlocked(firstToken(e.getMessage()))) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(unknown(e.getMessage().trim().substring(1).isEmpty() ? "" : e.getMessage().trim()));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onConsole(ServerCommandEvent e) {
        if (!getConfig().getBoolean("konsol-engelle", false)) return;
        if (isBlocked(firstToken(e.getCommand()))) {
            e.setCancelled(true);
            e.getSender().sendMessage("Unknown command.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSend(PlayerCommandSendEvent e) {
        boolean hidePrefixed = getConfig().getBoolean("eklenti-oneki-gizle", true);
        e.getCommands().removeIf(c -> isBlocked(c) || (hidePrefixed && c.indexOf(':') > 0));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTab(AsyncTabCompleteEvent e) {
        if (!(e.getSender() instanceof Player)) return;
        String buf = e.getBuffer();
        if (!buf.startsWith("/")) return;
        if (buf.contains(" ")) {
            if (isBlocked(firstToken(buf))) {
                e.setCompletions(Collections.emptyList());
                e.setHandled(true);
            }
        } else {
            List<AsyncTabCompleteEvent.Completion> l = new ArrayList<>(e.completions());
            boolean hp = getConfig().getBoolean("eklenti-oneki-gizle", true);
            if (l.removeIf(c -> isBlocked(c.suggestion()) || (hp && c.suggestion().indexOf(':') > 0))) {
                e.completions(l);
                e.setHandled(true);
            }
        }
    }

    @EventHandler
    public void onLoad(ServerLoadEvent e) {
        rebuild();
        refresh();
    }

    @EventHandler
    public void onPlugin(PluginEnableEvent e) {
        String n = e.getPlugin().getName();
        if (n.equalsIgnoreCase("Essentials") || n.toLowerCase(Locale.ROOT).startsWith("essentials")) {
            getServer().getScheduler().runTask(this, () -> {
                rebuild();
                refresh();
            });
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("yedilihelpengelleyici.admin")) {
            if (s instanceof Player p) p.sendMessage(unknown(label));
            return true;
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("reload")) {
            rebuild();
            refresh();
            s.sendMessage(LEG.deserialize("&aYenilendi. &7Engelli komut sayısı: &f" + blocked.size()));
        } else {
            s.sendMessage(LEG.deserialize("&7Engelli komutlar: &f" + String.join(", ", new TreeSet<>(blocked))));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 ? List.of("reload", "liste") : List.of();
    }
}
