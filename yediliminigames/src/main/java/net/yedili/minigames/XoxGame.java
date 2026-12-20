package net.yedili.minigames;

import org.bukkit.inventory.Inventory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Tek bir XOX maci. x veya o null ise o taraf yapay zekadir. */
final class XoxGame {
    final int n, k;
    final char[] b;
    final UUID x, o;
    final XoxAI.Diff diff;
    char turn = 'X';
    boolean over;
    boolean thinking;
    int[] winLine;
    char winner;
    int lastMove = -1;
    final Map<UUID, Inventory> views = new HashMap<>();

    XoxGame(int n, int k, UUID x, UUID o, XoxAI.Diff diff) {
        this.n = n;
        this.k = k;
        this.b = new char[n * n];
        this.x = x;
        this.o = o;
        this.diff = diff;
    }

    boolean vsAi() { return x == null || o == null; }

    char symbolOf(UUID u) {
        if (u != null && u.equals(x)) return 'X';
        if (u != null && u.equals(o)) return 'O';
        return 0;
    }

    boolean aiTurn() { return (turn == 'X' && x == null) || (turn == 'O' && o == null); }

    char aiSymbol() { return x == null ? 'X' : 'O'; }

    UUID opponentOf(UUID u) { return u.equals(x) ? o : x; }
}
