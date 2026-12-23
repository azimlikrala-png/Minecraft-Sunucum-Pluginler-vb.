package net.yedili.oneblock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

final class MenuListener implements Listener {
    private final YediliOneBlock pl;

    MenuListener(YediliOneBlock pl) {
        this.pl = pl;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof MenuHolder h)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int top = e.getView().getTopInventory().getSize();
        if (h.type.equals("sell")) {
            if (e.getRawSlot() == 53 || (e.getRawSlot() >= 0 && e.getRawSlot() < top && e.getSlot() == 53)) {
                e.setCancelled(true);
                return;
            }
            if (e.getClick() == org.bukkit.event.inventory.ClickType.NUMBER_KEY && e.getRawSlot() == 53) {
                e.setCancelled(true);
                return;
            }
            Bukkit.getScheduler().runTask(pl, () -> {
                if (p.getOpenInventory().getTopInventory().getHolder() == h) pl.sell().refresh(h);
            });
            return;
        }
        e.setCancelled(true);
        if (e.getRawSlot() < 0 || e.getRawSlot() >= top) return;
        if (h.click != null) h.click.accept(e);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof MenuHolder h)) return;
        if (h.type.equals("sell")) {
            if (e.getRawSlots().contains(53)) {
                e.setCancelled(true);
                return;
            }
            if (e.getWhoClicked() instanceof Player p) {
                Bukkit.getScheduler().runTask(pl, () -> {
                    if (p.getOpenInventory().getTopInventory().getHolder() == h) pl.sell().refresh(h);
                });
            }
            return;
        }
        e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof MenuHolder h && h.type.equals("sell") && e.getPlayer() instanceof Player p) {
            pl.sell().finish(p, h);
        }
    }
}
