package net.yedili.box;

import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

/** Tum YediliBox menuleri icin tasiyici. */
final class Gui implements InventoryHolder {
    enum T { MAIN, ITEMS, PICK, MARKET, BANK, KEYS, FFA, FFA_CONFIRM, BALTOP, BOUNTY, AH, AH_CONFIRM, AH_CANCEL, AH_OWN, WARPS, KIT_MAIN, KIT_RUTBE }

    final T type;
    final int invSlot;               // PICK: secili esyanin envanter slotu
    int page, cat, amount = 1;
    String arg;                   // sayfa ve (market) kategori: 0 ek guc, 1 buyu
    final int[] map = new int[54];   // ITEMS: gui slotu -> envanter slotu (-1 yok)
    final String[] ids = new String[54]; // PICK/MARKET: gui slotu -> guc id
    private final Inventory inv;

    Gui(T type, int size, String title, int invSlot) {
        this.type = type;
        this.invSlot = invSlot;
        java.util.Arrays.fill(map, -1);
        this.inv = Bukkit.createInventory(this, size, Items.deco(title));
    }

    @Override public @NotNull Inventory getInventory() { return inv; }
}
