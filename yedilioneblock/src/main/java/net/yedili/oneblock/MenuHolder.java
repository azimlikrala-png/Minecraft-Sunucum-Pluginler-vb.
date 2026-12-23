package net.yedili.oneblock;

import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

final class MenuHolder implements InventoryHolder {
    Inventory inv;
    final String type;
    final Map<Integer, Object> data = new HashMap<>();
    Consumer<InventoryClickEvent> click;
    boolean done;
    Object ref;
    String cat = "";
    int page;
    int amount = 1;

    MenuHolder(String type) {
        this.type = type;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
