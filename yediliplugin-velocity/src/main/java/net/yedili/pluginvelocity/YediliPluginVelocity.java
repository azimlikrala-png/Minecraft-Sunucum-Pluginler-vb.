package net.yedili.pluginvelocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.command.PlayerAvailableCommandsEvent;
import com.velocitypowered.api.event.player.TabCompleteEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ConsoleCommandSource;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Velocity surumu: konsola /komutengelle <komut> yazinca o komut tum oyunculara (tum alt sunucularda)
 * "bilinmeyen komut" olur, komut ve tab listesinde gorunmez. Konsol ve 'yediliplugin.gorunur' yetkisi olanlar etkilenmez.
 */
@Plugin(id = "yedilipluginvelocity", name = "YediliPluginVelocity", version = "1.0.0", authors = {"YediliNETWORK"})
public final class YediliPluginVelocity {
    private static final String ADMIN = "yediliplugin.admin";
    private static final String SEE = "yediliplugin.gorunur";
    private static final Set<String> SELF = Set.of("komutengelle", "komutengelleme");

    private final ProxyServer server;
    private final Logger logger;
    private final Path file;
    private final Set<String> blocked = ConcurrentHashMap.newKeySet();

    @Inject
    public YediliPluginVelocity(ProxyServer server, Logger logger, @DataDirectory Path dir) {
        this.server = server;
        this.logger = logger;
        this.file = dir.resolve("engellenen.txt");
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent e) {
        load();
        reg("komutengelle", true);
        reg("komutengelleme", false);
        logger.info("YediliPluginVelocity hazir. Engelli komut: {}", blocked.size());
    }

    private void reg(String name, boolean add) {
        var meta = server.getCommandManager().metaBuilder(name).plugin(this).build();
        server.getCommandManager().register(meta, new SimpleCommand() {
            @Override
            public void execute(Invocation inv) {
                handle(inv.source(), add, inv.arguments());
            }

            @Override
            public List<String> suggest(Invocation inv) {
                if (add || inv.arguments().length > 1) return List.of();
                String p = inv.arguments().length == 0 ? "" : inv.arguments()[0].toLowerCase(Locale.ROOT);
                List<String> out = new ArrayList<>();
                for (String b : new TreeSet<>(blocked)) if (b.startsWith(p)) out.add(b);
                return out;
            }

            @Override
            public boolean hasPermission(Invocation inv) {
                return isAdmin(inv.source());
            }
        });
    }

    private static boolean isAdmin(CommandSource s) {
        return s instanceof ConsoleCommandSource || s.hasPermission(ADMIN);
    }

    private void handle(CommandSource s, boolean add, String[] a) {
        if (!isAdmin(s)) return;
        if (a.length == 0) {
            s.sendMessage(Component.text("Kullanım: /" + (add ? "komutengelle" : "komutengelleme") + " <komut>", NamedTextColor.GRAY));
            s.sendMessage(Component.text("Engelli komutlar: " + (blocked.isEmpty() ? "yok" : String.join(", ", new TreeSet<>(blocked))), NamedTextColor.GRAY));
            return;
        }
        String c = clean(a[0]);
        int i = c.indexOf(':');
        if (i >= 0 && i < c.length() - 1) c = c.substring(i + 1);
        if (SELF.contains(c)) {
            s.sendMessage(Component.text("Bu komut engellenemez.", NamedTextColor.RED));
            return;
        }
        if (add) {
            if (!blocked.add(c)) {
                s.sendMessage(Component.text("/" + c + " zaten engelli.", NamedTextColor.YELLOW));
                return;
            }
            save();
            s.sendMessage(Component.text("/" + c + " artık tüm oyuncular için engellendi (tüm alt sunucular).", NamedTextColor.GREEN));
        } else {
            if (!blocked.remove(c)) {
                s.sendMessage(Component.text("/" + c + " zaten engelli değil.", NamedTextColor.YELLOW));
                return;
            }
            save();
            s.sendMessage(Component.text("/" + c + " engeli kaldırıldı.", NamedTextColor.GREEN));
        }
        for (Player p : server.getAllPlayers()) {
            try { p.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty()); } catch (Throwable ignored) { }
        }
        s.sendMessage(Component.text("Not: komut listesi oyuncular yeniden girince/sunucu değiştirince güncellenir.", NamedTextColor.DARK_GRAY));
    }

    private void load() {
        blocked.clear();
        try {
            if (!Files.exists(file)) return;
            for (String l : Files.readAllLines(file)) {
                String c = clean(l);
                if (!c.isEmpty() && !c.startsWith("#")) blocked.add(c);
            }
        } catch (IOException ex) {
            logger.warn("engellenen.txt okunamadi: {}", ex.toString());
        }
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, new ArrayList<>(new TreeSet<>(blocked)));
        } catch (IOException ex) {
            logger.warn("engellenen.txt kaydedilemedi: {}", ex.toString());
        }
    }

    private static String clean(String s) {
        String x = s.trim().toLowerCase(Locale.ROOT);
        while (x.startsWith("/")) x = x.substring(1);
        return x;
    }

    private boolean hidden(String name) {
        String n = clean(name);
        if (n.isEmpty()) return false;
        if (blocked.contains(n) || SELF.contains(n)) return true;
        int i = n.indexOf(':');
        if (i >= 0 && i < n.length() - 1) {
            String t = n.substring(i + 1);
            return blocked.contains(t) || SELF.contains(t);
        }
        return false;
    }

    private static String first(String cmd) {
        String c = cmd.trim();
        while (c.startsWith("/")) c = c.substring(1);
        int sp = c.indexOf(' ');
        return sp < 0 ? c : c.substring(0, sp);
    }

    private static boolean exempt(Player p) {
        return p.hasPermission(SEE) || p.hasPermission(ADMIN);
    }

    @Subscribe(order = PostOrder.FIRST)
    public void onExec(CommandExecuteEvent e) {
        if (!(e.getCommandSource() instanceof Player p) || exempt(p)) return;
        if (!hidden(first(e.getCommand()))) return;
        e.setResult(CommandExecuteEvent.CommandResult.denied());
        p.sendMessage(Component.translatable("command.unknown.command").color(NamedTextColor.RED)
                .append(Component.newline())
                .append(Component.text(clean(e.getCommand()), NamedTextColor.RED, TextDecoration.UNDERLINED))
                .append(Component.translatable("command.context.here").color(NamedTextColor.RED)
                        .decorate(TextDecoration.ITALIC)));
    }

    @Subscribe(order = PostOrder.LAST)
    public void onCommands(PlayerAvailableCommandsEvent e) {
        if (exempt(e.getPlayer())) return;
        e.getRootNode().getChildren().removeIf(n -> hidden(n.getName()));
    }

    @Subscribe(order = PostOrder.LAST)
    public void onTab(TabCompleteEvent e) {
        if (exempt(e.getPlayer())) return;
        String buf = e.getPartialMessage();
        if (!buf.startsWith("/")) return;
        if (buf.contains(" ")) {
            if (hidden(first(buf))) e.getSuggestions().clear();
        } else {
            List<String> keep = new ArrayList<>();
            for (String s : e.getSuggestions()) if (!hidden(s)) keep.add(s);
            e.getSuggestions().clear();
            e.getSuggestions().addAll(keep);
        }
    }
}
