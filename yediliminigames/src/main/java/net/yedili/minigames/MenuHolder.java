package net.yedili.minigames;

import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Tum plugin menulerinin ortak sahibi. */
final class MenuHolder implements InventoryHolder {
    Inventory inv;
    final String type;
    int page;
    final Map<Integer, Object> data = new HashMap<>();
    Consumer<InventoryClickEvent> click;
    Consumer<InventoryCloseEvent> close;

    MenuHolder(String type) {
        this.type = type;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
