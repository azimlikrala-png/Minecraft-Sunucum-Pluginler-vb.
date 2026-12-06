package net.yedili.towny;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /shop (magaza) ve /rtp. */
final class MiscCommands implements CommandExecutor {
    private final YediliTowny pl;

    MiscCommands(YediliTowny pl) { this.pl = pl; }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { pl.msg.send(s, "genel.sadece-oyuncu"); return true; }
        pl.towns.res(p);
        if (cmd.getName().equalsIgnoreCase("spawn")) {
            org.bukkit.World w = org.bukkit.Bukkit.getWorld(pl.getConfig().getString("spawn.dunya", "lobby"));
            if (w == null) { pl.msg.send(p, "lobi.dunya-yok", "dunya", pl.getConfig().getString("spawn.dunya", "lobby")); return true; }
            pl.rtp.lobbyTeleport(p, w.getSpawnLocation().add(0.5, 0, 0.5));
            return true;
        }
        if (cmd.getName().equalsIgnoreCase("rtp")) { pl.rtp.start(p); return true; }
        if (a.length > 0) {
            String k = TownCommand.norm(a[0]);
            ShopManager.Cat c = switch (k) {
                case "yemek", "food" -> ShopManager.Cat.YEMEK;
                case "savas", "war" -> ShopManager.Cat.SAVAS;
                case "depolama", "sandik", "shulker" -> ShopManager.Cat.DEPOLAMA;
                case "yapi" -> ShopManager.Cat.YAPI;
                case "doga" -> ShopManager.Cat.DOGA;
                case "cam" -> ShopManager.Cat.CAM;
                case "sus", "dekor", "dekorasyon" -> ShopManager.Cat.SUS;
                case "redstone" -> ShopManager.Cat.REDSTONE;
                case "blok", "bloklar" -> null;
                default -> null;
            };
            if (c != null) { pl.shopGui.openList(p, c, 0); return true; }
            if (k.equals("blok") || k.equals("bloklar")) { pl.shopGui.openBlocks(p); return true; }
        }
        pl.shopGui.openMain(p);
        return true;
    }
}
