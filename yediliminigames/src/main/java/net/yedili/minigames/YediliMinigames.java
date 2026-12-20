package net.yedili.minigames;

import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class YediliMinigames extends JavaPlugin {

    NamespacedKey lobiKey;
    LobbyListener lobby;
    GameMenu gameMenu;
    XoxManager xox;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        lobiKey = new NamespacedKey(this, "lobi");

        lobby = new LobbyListener(this);
        gameMenu = new GameMenu(this);
        xox = new XoxManager(this);

        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        getServer().getPluginManager().registerEvents(lobby, this);
        getServer().getPluginManager().registerEvents(xox, this);

        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        getServer().getMessenger().registerIncomingPluginChannel(this, "BungeeCord", gameMenu);

        lobby.start();
        gameMenu.start();
        xox.start();

        var cmd = getCommand("xox");
        if (cmd != null) { cmd.setExecutor(xox); cmd.setTabCompleter(xox); }
        for (String n : new String[]{"xoxkabul", "xoxreddet"}) {
            var c = getCommand(n);
            if (c != null) { c.setExecutor(xox); c.setTabCompleter(xox); }
        }
    }

    @Override
    public void onDisable() {
        if (xox != null) xox.shutdown();
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName().toLowerCase();
        if (n.equals("yminigames")) {
            if (a.length > 0 && a[0].equalsIgnoreCase("reload")) {
                reloadConfig();
                send(s, "yenilendi");
            } else {
                s.sendMessage(Util.c("&e/yminigames reload"));
            }
            return true;
        }
        if (n.equals("lobiesyasiver")) {
            if (s instanceof Player p) {
                lobby.give(p);
                send(s, "esya-verildi");
            }
            return true;
        }
        return false;
    }

    /** Config'deki mesaji al: {anahtar} yer tutucularini degistirir. */
    String msg(String key, String... kv) {
        String s = getConfig().getString("mesajlar." + key, key);
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", kv[i + 1]);
        return s;
    }

    void send(CommandSender to, String key, String... kv) {
        to.sendMessage(Util.c(getConfig().getString("mesajlar.onek", "") + msg(key, kv)));
    }
}
