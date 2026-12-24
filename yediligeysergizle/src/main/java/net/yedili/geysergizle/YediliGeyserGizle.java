package net.yedili.geysergizle;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.command.PlayerAvailableCommandsEvent;
import com.velocitypowered.api.event.player.TabCompleteEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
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

/**
 * Velocity'ye kurulur. Geyser (Bedrock) oyunculari icin /help ve eklenti isimlerini gosteren komutlari
 * komut listesinden siler ve calistirmayi engeller. Tum alt sunuculara islenir.
 */
@Plugin(id = "yediligeysergizle", name = "YediliGeyserGizle", version = "1.0.0", authors = {"YediliNETWORK"})
public final class YediliGeyserGizle {
    private static final String DEFAULTS = String.join("\n",
            "# YediliGeyserGizle ayarlari. Degistirince Velocity'yi yeniden baslat.",
            "# Satir basina bir komut. # ile baslayan satirlar yorumdur.",
            "# key=value satirlari ayardir.",
            "",
            "# true: sadece Bedrock (Geyser) oyunculari etkilenir. false: Java oyunculari da etkilenir.",
            "sadece-bedrock=true",
            "# Geyser/Floodgate kullanici adi oneki (Bedrock oyuncusunu tanimak icin)",
            "bedrock-onek=.",
            "# true: 'eklenti:komut' seklindeki tum komutlar listeden gizlenir",
            "onek-gizle=true",
            "",
            "# Engellenen komutlar:",
            "help", "?", "ehelp", "helpop", "ehelpop",
            "plugins", "pl", "version", "ver", "about", "icanhasbukkit", "bukkit", "minecraft", "");

    private final ProxyServer server;
    private final Logger logger;
    private final Path dir;
    private final Set<String> blocked = new TreeSet<>();
    private boolean onlyBedrock = true;
    private boolean hidePrefixed = true;
    private String prefix = ".";

    @Inject
    public YediliGeyserGizle(ProxyServer server, Logger logger, @DataDirectory Path dir) {
        this.server = server;
        this.logger = logger;
        this.dir = dir;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent e) {
        load();
        boolean geyser = server.getPluginManager().isLoaded("geyser");
        logger.info("YediliGeyserGizle hazir. Geyser: {} | Engelli: {}", geyser ? "bulundu" : "BULUNAMADI", blocked);
    }

    private void load() {
        try {
            Files.createDirectories(dir);
            Path f = dir.resolve("ayarlar.txt");
            if (!Files.exists(f)) Files.writeString(f, DEFAULTS);
            blocked.clear();
            for (String raw : Files.readAllLines(f)) {
                String l = raw.trim();
                if (l.isEmpty() || l.startsWith("#")) continue;
                int eq = l.indexOf('=');
                if (eq > 0) {
                    String k = l.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                    String v = l.substring(eq + 1).trim();
                    switch (k) {
                        case "sadece-bedrock" -> onlyBedrock = Boolean.parseBoolean(v);
                        case "onek-gizle" -> hidePrefixed = Boolean.parseBoolean(v);
                        case "bedrock-onek" -> prefix = v;
                        default -> { }
                    }
                } else {
                    blocked.add(clean(l));
                }
            }
        } catch (IOException ex) {
            logger.warn("Ayarlar okunamadi: {}", ex.toString());
        }
    }

    private static String clean(String s) {
        String x = s.trim().toLowerCase(Locale.ROOT);
        while (x.startsWith("/")) x = x.substring(1);
        return x;
    }

    private boolean affected(Player p) {
        if (!onlyBedrock) return true;
        if (p.getUniqueId().getMostSignificantBits() == 0L) return true; // Floodgate UUID
        return !prefix.isEmpty() && p.getUsername().startsWith(prefix);
    }

    private boolean isBlocked(String name) {
        String n = clean(name);
        if (n.isEmpty()) return false;
        if (blocked.contains(n)) return true;
        int i = n.indexOf(':');
        if (i >= 0) {
            if (hidePrefixed && i > 0) return true;
            return i < n.length() - 1 && blocked.contains(n.substring(i + 1));
        }
        return false;
    }

    private static String first(String cmd) {
        String c = cmd.trim();
        while (c.startsWith("/")) c = c.substring(1);
        int sp = c.indexOf(' ');
        return sp < 0 ? c : c.substring(0, sp);
    }

    @Subscribe(order = PostOrder.LAST)
    public void onCommands(PlayerAvailableCommandsEvent e) {
        if (!affected(e.getPlayer())) return;
        e.getRootNode().getChildren().removeIf(n -> isBlocked(n.getName()));
    }

    @Subscribe(order = PostOrder.FIRST)
    public void onExec(CommandExecuteEvent e) {
        CommandSource s = e.getCommandSource();
        if (!(s instanceof Player p) || !affected(p)) return;
        String label = first(e.getCommand());
        if (!isBlocked(label)) return;
        e.setResult(CommandExecuteEvent.CommandResult.denied());
        p.sendMessage(Component.translatable("command.unknown.command").color(NamedTextColor.RED)
                .append(Component.newline())
                .append(Component.text(clean(e.getCommand()), NamedTextColor.RED, TextDecoration.UNDERLINED))
                .append(Component.translatable("command.context.here").color(NamedTextColor.RED)
                        .decorate(TextDecoration.ITALIC)));
    }

    @Subscribe(order = PostOrder.LAST)
    public void onTab(TabCompleteEvent e) {
        Player p = e.getPlayer();
        if (!affected(p)) return;
        String buf = e.getPartialMessage();
        if (!buf.startsWith("/")) return;
        if (buf.contains(" ")) {
            if (isBlocked(first(buf))) e.getSuggestions().clear();
        } else {
            List<String> keep = new ArrayList<>();
            for (String s : e.getSuggestions()) if (!isBlocked(s)) keep.add(s);
            e.getSuggestions().clear();
            e.getSuggestions().addAll(keep);
        }
    }
}
