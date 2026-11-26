package net.yedili.guard;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.player.PlayerChatEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.slf4j.Logger;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Plugin(id = "yediliguard", name = "YediliNETWORK Guard", version = "1.0.0", authors = {"YediliNETWORK"})
public final class YediliGuard {

    // ---------------- AYARLAR ----------------
    private static final String PREFIX = "&8[&dYediliNETWORK&8] &f";
    private static final int MAX_WARNINGS = 3;
    // Ban plugin süreleri (d=gün h=saat m=dakika s=saniye)
    private static final String WARN_1 = "30s";
    private static final String WARN_2 = "1m";
    private static final String WARN_3 = "3m30s";
    private static final String MUTE_1 = "15m";
    private static final String MUTE_2 = "30m";
    private static final String MUTE_3 = "1h";
    private static final String MUTE_4 = "4h";
    private static final long MIN = 60_000L;
    private static final long WARN_EXPIRE = 30 * MIN;               // uyarı bu kadar süre ceza almazsa sıfırlanır
    private static final long LEVEL_EXPIRE = 7 * 24 * 60 * MIN;     // mute seviyesi bu kadar süre temiz kalırsa sıfırlanır
    private static final long COOLDOWN = 3_000L;                    // sohbet bekleme süresi

    private static final Set<String> TARGETED = Set.of("msg", "tell", "w", "whisper", "m", "t", "pm", "dm",
            "emsg", "etell", "ew", "ewhisper", "epm", "mesaj", "fisilda");
    private static final Set<String> REPLY = Set.of("r", "reply", "er", "ereply");

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private static final class State {
        int warn;
        long warnTime;
        int level;
        long muteUntil;
        long lastChat;
    }

    private final ProxyServer server;
    private final Logger logger;
    private final Map<String, State> states = new ConcurrentHashMap<>();
    private volatile boolean locked = false;

    @Inject
    public YediliGuard(ProxyServer server, Logger logger) {
        this.server = server;
        this.logger = logger;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent e) {
        CommandManager cm = server.getCommandManager();
        cm.register(cm.metaBuilder("ymg").aliases("yedilimasaguard", "sohbet").plugin(this).build(), new AdminCommand());
        cm.register(cm.metaBuilder("ymgtest").plugin(this).build(), new TestCommand());
        logger.info("YediliNETWORK Guard yuklendi.");
    }

    // ---------------- SOHBET ----------------
    @Subscribe(order = PostOrder.EARLY)
    public void onChat(PlayerChatEvent e) {
        if (!e.getResult().isAllowed()) return;
        Player p = e.getPlayer();
        if (p.hasPermission("yedilimasaguard.bypass")) return;
        State s = state(p.getUsername());
        long now = System.currentTimeMillis();
        if (now < s.muteUntil) return; // zaten mute'lu, ban plugin halleder

        if (locked) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            msg(p, PREFIX + "&cSohbet şu an yetkililer tarafından kilitlenmiştir!");
            return;
        }
        if (!p.hasPermission("yedilimasaguard.cooldown.bypass") && now - s.lastChat < COOLDOWN) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            msg(p, PREFIX + "&cÇok hızlı konuşuyorsun! Biraz bekle.");
            return;
        }
        String[] r = Filter.analyze(e.getMessage());
        if (r != null) {
            e.setResult(PlayerChatEvent.ChatResult.denied());
            punish(p, r[0], r[1], e.getMessage(), "chat");
            return;
        }
        s.lastChat = now;
    }

    // ---------------- ÖZEL MESAJ (/msg /tell /w /r /mail send) ----------------
    @Subscribe(order = PostOrder.EARLY)
    public void onCommand(CommandExecuteEvent e) {
        if (!(e.getCommandSource() instanceof Player p)) return;
        if (!e.getResult().isAllowed()) return;
        if (p.hasPermission("yedilimasaguard.bypass")) return;
        State s = state(p.getUsername());
        if (System.currentTimeMillis() < s.muteUntil) return;

        String[] parts = e.getCommand().trim().split("\\s+");
        String label = parts[0].toLowerCase(Locale.ROOT);
        int c = label.indexOf(':');
        if (c >= 0) label = label.substring(c + 1);

        int from;
        if (TARGETED.contains(label)) from = 2;
        else if (REPLY.contains(label)) from = 1;
        else if (label.equals("mail") && parts.length > 1 && parts[1].equalsIgnoreCase("send")) from = 3;
        else return;
        if (parts.length <= from) return;

        String text = String.join(" ", Arrays.copyOfRange(parts, from, parts.length));
        String[] r = Filter.analyze(text);
        if (r != null) {
            e.setResult(CommandExecuteEvent.CommandResult.denied());
            punish(p, r[0], r[1], text, "pm");
        }
    }

    // ---------------- CEZA SİSTEMİ ----------------
    // 1-2. ihlal: warn (30s, 1m) | 3. ihlal: warn (3m30s) + mute
    // Mute sırası: 15m > 30m > 1h > 4h ipmute (+mute). Mute başlayınca uyarılar sıfırlanır.
    // ipmute sonrası tekrar: her uyarıda ipwarn + warn, her mutede ipmute + mute
    private void punish(Player p, String kat, String detay, String mesaj, String kanal) {
        String name = p.getUsername();
        State s = state(name);
        String sebep = "Sohbet Koruması - " + kat + (kanal.equals("pm") ? " (Özel Mesaj)" : "");
        int w;
        String ceza;
        synchronized (s) {
            long now = System.currentTimeMillis();
            if (s.warnTime > 0 && now - s.warnTime > WARN_EXPIRE) s.warn = 0;
            if (s.muteUntil > 0 && now > s.muteUntil && now - s.muteUntil > LEVEL_EXPIRE) s.level = 0;
            s.warn++;
            s.warnTime = now;
            w = s.warn;
            int lvl = s.level;

            String ws = w == 1 ? WARN_1 : w == 2 ? WARN_2 : WARN_3;
            if (lvl >= 4) console("ipwarn " + name + " " + ws + " " + sebep);
            console("warn " + name + " " + ws + " " + sebep);
            ceza = ws + " warn";

            if (w >= MAX_WARNINGS) {
                s.warn = 0;
                s.warnTime = 0;
                String ms;
                long mt;
                if (lvl == 0) { ms = MUTE_1; mt = 15 * MIN; }
                else if (lvl == 1) { ms = MUTE_2; mt = 30 * MIN; }
                else if (lvl == 2) { ms = MUTE_3; mt = 60 * MIN; }
                else { ms = MUTE_4; mt = 240 * MIN; console("ipmute " + name + " " + ms + " " + sebep); }
                console("mute " + name + " " + ms + " " + sebep);
                s.level++;
                s.muteUntil = now + mt;
                ceza += " + " + ms + (lvl >= 3 ? " ipmute" : " mute");
            }
        }
        msg(p, PREFIX + "&cMesajın engellendi! &7Sebep: &e" + kat);
        msg(p, PREFIX + "&7Uyarı: &e" + w + "&7/&e" + MAX_WARNINGS + " &8| &7Ceza: &e" + ceza);

        String log = PREFIX + "&e" + name + " &7engellendi &8(&e" + kat + "&8: &c" + detay + "&8) &7[" + kanal + "] &8> &f" + mesaj;
        for (Player o : server.getAllPlayers()) {
            if (o.hasPermission("yedilimasaguard.notify")) msg(o, log);
        }
        logger.info("{} engellendi ({}: {}) [{}] > {}", name, kat, detay, kanal, mesaj);
    }

    private void console(String cmd) {
        server.getCommandManager().executeAsync(server.getConsoleCommandSource(), cmd);
    }

    private State state(String name) {
        return states.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> new State());
    }

    private static void msg(com.velocitypowered.api.command.CommandSource to, String legacy) {
        to.sendMessage(LEGACY.deserialize(legacy));
    }

    // ---------------- KOMUTLAR ----------------
    private final class AdminCommand implements SimpleCommand {
        @Override
        public boolean hasPermission(Invocation inv) {
            return inv.source().hasPermission("yedilimasaguard.admin");
        }

        @Override
        public void execute(Invocation inv) {
            var src = inv.source();
            String[] a = inv.arguments();
            if (a.length == 0) {
                msg(src, "&d&lYediliNETWORK Guard &7- Komutlar");
                msg(src, "&f/ymg status <oyuncu> &7- Uyarı / mute durumu");
                msg(src, "&f/ymg sifirla <oyuncu> &7- Uyarı ve mute seviyesini sıfırlar");
                msg(src, "&f/ymgtest <mesaj> &7- Mesajın neden engelleneceğini test eder");
                msg(src, "&f/ymg kapat &7- Sohbeti kilitler");
                msg(src, "&f/ymg ac &7- Sohbet kilidini açar");
                msg(src, "&f/ymg temizle &7- Sohbeti siler");
                return;
            }
            String sub = a[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "status", "durum" -> {
                    String n = a.length > 1 ? a[1] : (src instanceof Player pl ? pl.getUsername() : null);
                    if (n == null) { msg(src, PREFIX + "&cKullanım: /ymg status <oyuncu>"); return; }
                    State s = state(n);
                    msg(src, PREFIX + "&e" + n + " &7- Uyarı: &e" + s.warn + "&7/&e" + MAX_WARNINGS
                            + " &8| &7Mute seviyesi: &e" + s.level);
                }
                case "sifirla", "sıfırla" -> {
                    if (a.length < 2) { msg(src, PREFIX + "&cKullanım: /ymg sifirla <oyuncu>"); return; }
                    states.remove(a[1].toLowerCase(Locale.ROOT));
                    msg(src, PREFIX + "&e" + a[1] + " &aadlı oyuncunun uyarı ve mute seviyesi sıfırlandı.");
                }
                case "kapat", "kilit" -> {
                    locked = true;
                    server.sendMessage(LEGACY.deserialize(PREFIX + "&cSohbet yetkililer tarafından kilitlendi."));
                }
                case "ac", "aç", "unkilit" -> {
                    locked = false;
                    server.sendMessage(LEGACY.deserialize(PREFIX + "&aSohbet tekrar açıldı!"));
                }
                case "temizle", "sil" -> {
                    for (int i = 0; i < 100; i++) server.sendMessage(Component.empty());
                    server.sendMessage(LEGACY.deserialize(PREFIX + "&eSohbet temizlendi."));
                }
                default -> msg(src, PREFIX + "&cBilinmeyen komut. /ymg yaz.");
            }
        }
    }

    private final class TestCommand implements SimpleCommand {
        @Override
        public boolean hasPermission(Invocation inv) {
            return inv.source().hasPermission("yedilimasaguard.admin");
        }

        @Override
        public void execute(Invocation inv) {
            String text = String.join(" ", inv.arguments());
            String[] r = Filter.analyze(text);
            if (r == null) msg(inv.source(), PREFIX + "&aTemiz: bu mesaj engellenmezdi.");
            else msg(inv.source(), PREFIX + "&cEngellenir &8(&e" + r[0] + "&8) &7eşleşen: &e" + r[1]);
        }
    }
}
