package net.yedili.minigames;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** XOX yapay zekasi (alfa-beta + yinelemeli derinlesme). Bukkit'e dokunmaz, thread guvenli kullanilabilir. */
final class XoxAI {

    enum Diff {
        KOLAY("&aKolay"), ORTA("&eOrta"), ZOR("&cZor"), IMKANSIZ("&4&lİmkansız");
        final String label;
        Diff(String label) { this.label = label; }
        Diff next() { return values()[(ordinal() + 1) % values().length]; }
        Diff prev() { return values()[(ordinal() + values().length - 1) % values().length]; }

        static Diff parse(String s) {
            if (s == null) return null;
            String t = s.toLowerCase().replace('ı', 'i').replace('İ', 'i');
            return switch (t) {
                case "kolay", "easy" -> KOLAY;
                case "orta", "normal" -> ORTA;
                case "zor", "hard" -> ZOR;
                case "imkansiz", "imkansız", "impossible" -> IMKANSIZ;
                default -> null;
            };
        }
    }

    private static final int WIN = 1_000_000;
    private static final int[] POW = {0, 1, 10, 100, 1000, 10000, 100000, 1000000};

    final int n, k;
    final char me, opp;
    private final int[][] wins;
    private final Random rnd = new Random();
    private long deadline;
    private boolean timeout;
    private int nodes;

    XoxAI(int n, int k, char me) {
        this.n = n;
        this.k = k;
        this.me = me;
        this.opp = me == 'X' ? 'O' : 'X';
        this.wins = windows(n, k);
    }

    // ---------------- statik yardimcilar ----------------

    static int[][] windows(int n, int k) {
        List<int[]> list = new ArrayList<>();
        int[][] dirs = {{0, 1}, {1, 0}, {1, 1}, {1, -1}};
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                for (int[] d : dirs) {
                    int er = r + (k - 1) * d[0], ec = c + (k - 1) * d[1];
                    if (er < 0 || er >= n || ec < 0 || ec >= n) continue;
                    int[] w = new int[k];
                    for (int i = 0; i < k; i++) w[i] = (r + i * d[0]) * n + (c + i * d[1]);
                    list.add(w);
                }
            }
        }
        return list.toArray(new int[0][]);
    }

    /** pos'taki hamle sonrasi c oyuncusu kazandi mi? Kazandiysa kazanan hucreleri dondurur. */
    static int[] lineAt(char[] b, int n, int k, int pos, char c) {
        int r = pos / n, col = pos % n;
        int[][] dirs = {{0, 1}, {1, 0}, {1, 1}, {1, -1}};
        for (int[] d : dirs) {
            List<Integer> cells = new ArrayList<>();
            cells.add(pos);
            for (int s = 1; ; s++) {
                int rr = r + s * d[0], cc = col + s * d[1];
                if (rr < 0 || rr >= n || cc < 0 || cc >= n || b[rr * n + cc] != c) break;
                cells.add(rr * n + cc);
            }
            for (int s = 1; ; s++) {
                int rr = r - s * d[0], cc = col - s * d[1];
                if (rr < 0 || rr >= n || cc < 0 || cc >= n || b[rr * n + cc] != c) break;
                cells.add(rr * n + cc);
            }
            if (cells.size() >= k) {
                int[] out = new int[cells.size()];
                for (int i = 0; i < out.length; i++) out[i] = cells.get(i);
                return out;
            }
        }
        return null;
    }

    static boolean winAt(char[] b, int n, int k, int pos, char c) {
        int r = pos / n, col = pos % n;
        int[][] dirs = {{0, 1}, {1, 0}, {1, 1}, {1, -1}};
        for (int[] d : dirs) {
            int cnt = 1;
            for (int s = 1; ; s++) {
                int rr = r + s * d[0], cc = col + s * d[1];
                if (rr < 0 || rr >= n || cc < 0 || cc >= n || b[rr * n + cc] != c) break;
                cnt++;
            }
            for (int s = 1; ; s++) {
                int rr = r - s * d[0], cc = col - s * d[1];
                if (rr < 0 || rr >= n || cc < 0 || cc >= n || b[rr * n + cc] != c) break;
                cnt++;
            }
            if (cnt >= k) return true;
        }
        return false;
    }

    // ---------------- hamle secimi ----------------

    int pick(char[] board, Diff d) {
        List<Integer> empty = new ArrayList<>();
        for (int i = 0; i < board.length; i++) if (board[i] == 0) empty.add(i);
        if (empty.isEmpty()) return -1;
        if (empty.size() == board.length) return board.length / 2;

        switch (d) {
            case KOLAY -> {
                if (rnd.nextInt(100) < 25) {
                    int w = findWin(board, me);
                    if (w >= 0) return w;
                }
                return empty.get(rnd.nextInt(empty.size()));
            }
            case ORTA -> {
                int w = findWin(board, me);
                if (w >= 0) return w;
                int bl = findWin(board, opp);
                if (bl >= 0 && rnd.nextInt(100) < 80) return bl;
                int center = (n / 2) * n + n / 2;
                if (board[center] == 0 && rnd.nextInt(100) < 50) return center;
                return empty.get(rnd.nextInt(empty.size()));
            }
            case ZOR -> {
                return search(board, n == 3 ? 3 : 2, 1200);
            }
            default -> {
                int w = findWin(board, me);
                if (w >= 0) return w;
                int depth = n == 3 ? 9 : (n == 4 ? 8 : 6);
                return search(board, depth, 3000);
            }
        }
    }

    private int findWin(char[] b, char c) {
        for (int i = 0; i < b.length; i++) {
            if (b[i] != 0) continue;
            b[i] = c;
            boolean w = winAt(b, n, k, i, c);
            b[i] = 0;
            if (w) return i;
        }
        return -1;
    }

    private int search(char[] board, int maxDepth, long millis) {
        deadline = System.nanoTime() + millis * 1_000_000L;
        timeout = false;
        nodes = 0;
        int[] cands = cand(board);
        int chosen = cands[0];
        for (int depth = 1; depth <= maxDepth; depth++) {
            int bestVal = Integer.MIN_VALUE;
            List<Integer> best = new ArrayList<>();
            boolean done = true;
            for (int c : cands) {
                board[c] = me;
                int v = negSearch(board, opp, depth - 1, -2_000_000_000, 2_000_000_000, c);
                board[c] = 0;
                if (timeout) { done = false; break; }
                if (v > bestVal) { bestVal = v; best.clear(); best.add(c); }
                else if (v == bestVal) best.add(c);
            }
            if (!done) break;
            chosen = best.get(rnd.nextInt(best.size()));
            if (bestVal >= WIN) break;
        }
        return chosen;
    }

    private int negSearch(char[] b, char cur, int depth, int alpha, int beta, int last) {
        if ((++nodes & 2047) == 0 && System.nanoTime() > deadline) timeout = true;
        if (timeout) return 0;
        char prev = cur == me ? opp : me;
        if (winAt(b, n, k, last, prev)) return prev == me ? WIN + depth : -(WIN + depth);
        int[] cands = cand(b);
        if (cands.length == 0) return 0;
        if (depth == 0) return eval(b);
        if (cur == me) {
            int best = Integer.MIN_VALUE;
            for (int c : cands) {
                b[c] = cur;
                int v = negSearch(b, opp, depth - 1, alpha, beta, c);
                b[c] = 0;
                if (timeout) return 0;
                if (v > best) best = v;
                if (best > alpha) alpha = best;
                if (alpha >= beta) break;
            }
            return best;
        } else {
            int best = Integer.MAX_VALUE;
            for (int c : cands) {
                b[c] = cur;
                int v = negSearch(b, me, depth - 1, alpha, beta, c);
                b[c] = 0;
                if (timeout) return 0;
                if (v < best) best = v;
                if (best < beta) beta = best;
                if (alpha >= beta) break;
            }
            return best;
        }
    }

    private int eval(char[] b) {
        int s = 0;
        for (int[] w : wins) {
            int m = 0, o = 0;
            for (int i : w) {
                char ch = b[i];
                if (ch == me) m++;
                else if (ch == opp) o++;
            }
            if (m > 0 && o == 0) s += POW[Math.min(m, 7)];
            else if (o > 0 && m == 0) s -= POW[Math.min(o, 7)];
        }
        return s;
    }

    /** Aday hamleler: merkeze yakindan uzaga; buyuk tahtada sadece dolu hucrelerin komsulari. */
    private int[] cand(char[] b) {
        boolean local = n > 3;
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < b.length; i++) {
            if (b[i] != 0) continue;
            if (!local || near(b, i)) list.add(i);
        }
        if (list.isEmpty() && local) {
            for (int i = 0; i < b.length; i++) if (b[i] == 0) list.add(i);
        }
        final double mid = (n - 1) / 2.0;
        list.sort((x, y) -> Double.compare(dist(x, mid), dist(y, mid)));
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i);
        return out;
    }

    private double dist(int pos, double mid) {
        double dr = pos / n - mid, dc = pos % n - mid;
        return dr * dr + dc * dc;
    }

    private boolean near(char[] b, int pos) {
        int r = pos / n, c = pos % n;
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                int rr = r + dr, cc = c + dc;
                if (rr < 0 || rr >= n || cc < 0 || cc >= n) continue;
                if (b[rr * n + cc] != 0) return true;
            }
        }
        return false;
    }
}
