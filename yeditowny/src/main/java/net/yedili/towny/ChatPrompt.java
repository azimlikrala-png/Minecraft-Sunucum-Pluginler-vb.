package net.yedili.towny;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Menuden sohbete yazilan tek seferlik girdi (ornek: banka miktari). */
final class ChatPrompt implements Listener {
    private final YediliTowny pl;
    private final Map<UUID, Consumer<String>> waiting = new ConcurrentHashMap<>();

    ChatPrompt(YediliTowny pl) { this.pl = pl; }

    void ask(Player p, String prompt, Consumer<String> cb) {
        p.closeInventory();
        waiting.put(p.getUniqueId(), cb);
        p.sendMessage(Messages.c(pl.msg.prefix + prompt));
        p.sendMessage(Messages.c(pl.msg.prefix + "&7İptal etmek için &eiptal &7yaz."));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.4f);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Consumer<String> cb = waiting.remove(e.getPlayer().getUniqueId());
        if (cb == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Bukkit.getScheduler().runTask(pl, () -> {
            if (text.equalsIgnoreCase("iptal") || text.equalsIgnoreCase("cancel")) {
                e.getPlayer().sendMessage(Messages.c(pl.msg.prefix + "&7İptal edildi."));
                return;
            }
            cb.accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { waiting.remove(e.getPlayer().getUniqueId()); }
}
