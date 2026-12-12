package net.yedili.sosyal;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * YediliSosyalMedya - Velocity.
 * /dc /discord /site /website gibi komutlar tiklanabilir link mesaji gonderir.
 * Komutlar proxy uzerinde calistigi icin TUM alt sunucularda (Paper vb.) yazilabilir.
 * Ayarlar: plugins/yedilisosyalmedya/config.properties
 */
@Plugin(id = "yedilisosyalmedya", name = "YediliSosyalMedya", version = "1.0.0", authors = {"YediliNETWORK"})
public final class YediliSosyalMedya {

    private static final String ADMIN = "yedilisosyalmedya.admin";
    private static final LegacyComponentSerializer LEG = LegacyComponentSerializer.legacyAmpersand();

    private static final String DEFAULTS = String.join("\n",
            "# ===========================================================",
            "#  YediliSosyalMedya ayarlari",
            "#  Degistirdikten sonra oyunda veya konsolda /yedilisosyal reload yaz.",
            "#  Renk kodlari: &a &c &e &f ...  (UTF-8 Turkce harf kullanabilirsin)",
            "# ===========================================================",
            "",
            "# Tum mesajlarin basina gelen on ek. Bos birakirsan on ek eklenmez.",
            "prefix=&8[&dYediliNETWORK&8] &7",
            "",
            "# Link komutlari. Yeni link eklemek icin buraya bir isim yaz (virgulle),",
            "# sonra asagida link.<isim>.* ayarlarini ekle.",
            "linkler=discord,site",
            "",
            "# --- Discord ---",
            "# komutlar: ilk isim asil komut, digerleri takma ad (aliases). Slash (/) yazma.",
            "link.discord.komutlar=dc,discord",
            "link.discord.url=https://discord.gg/nKKnQVTZ5",
            "link.discord.mesaj=&7Discord sunucumuza katılmak için tıkla: ",
            "link.discord.gorunen=&d&ndiscord.gg/nKKnQVTZ5",
            "link.discord.hover=&7Discord sunucusuna katılmak için tıkla!",
            "# Bos birakirsan herkes kullanir. Dolu yazarsan sadece bu yetkiye sahipler kullanir.",
            "link.discord.yetki=",
            "",
            "# --- Web sitesi ---",
            "link.site.komutlar=site,website,web",
            "link.site.url=https://yedili-network.vercel.app/#/",
            "link.site.mesaj=&7Web sitemize girmek için tıkla: ",
            "link.site.gorunen=&b&nyedili-network.vercel.app",
            "link.site.hover=&7Web sitesini aç!",
            "link.site.yetki=",
            "",
            "# --- URL gonderme komutu ---",
            "# Kullanim: /linkgonder <oyuncu|herkes> <url> [mesaj...]",
            "urlgonder.aktif=true",
            "urlgonder.komutlar=linkgonder,urlgonder,linkat",
            "urlgonder.yetki=yedilisosyalmedya.admin",
            "urlgonder.varsayilan-mesaj=&7Bir bağlantı gönderildi: ",
            "urlgonder.gorunen=&e&n{url}",
            "urlgonder.hover=&7Bağlantıyı açmak için tıkla!",
            "",
            "# --- Sistem mesajlari ---",
            "mesaj.yetki-yok=&cBu komutu kullanma yetkin yok.",
            "mesaj.kullanim=&cKullanım: &f/linkgonder <oyuncu|herkes> <url> [mesaj]",
            "mesaj.gecersiz-url=&cGeçersiz bağlantı! http:// veya https:// ile başlamalı.",
            "mesaj.oyuncu-yok=&cOyuncu bulunamadı: &f{oyuncu}",
            "mesaj.gonderildi=&aBağlantı &f{sayi} &aoyuncuya gönderildi.",
            "mesaj.yenilendi=&aAyarlar yenilendi. &7({komut} komut kayıtlı)",
            "");

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDir;
    private volatile Properties cfg = new Properties();
    private final List<CommandMeta> registered = new ArrayList<>();

    @Inject
    public YediliSosyalMedya(ProxyServer server, Logger logger, @DataDirectory Path dataDir) {
        this.server = server;
        this.logger = logger;
        this.dataDir = dataDir;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent e) {
        reload();
    }

    // ------------------------------------------------------------------ ayarlar
    private synchronized int reload() {
        Properties defaults = new Properties();
        try (Reader r = new StringReader(DEFAULTS)) {
            defaults.load(r);
        } catch (IOException ignored) { }
        Properties p = new Properties(defaults);
        try {
            Files.createDirectories(dataDir);
            Path f = dataDir.resolve("config.properties");
            if (!Files.exists(f)) Files.writeString(f, DEFAULTS, StandardCharsets.UTF_8);
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                p.load(r);
            }
        } catch (IOException ex) {
            logger.warn("Ayar dosyasi okunamadi, varsayilanlar kullaniliyor: {}", ex.getMessage());
        }
        cfg = p;
        for (CommandMeta m : registered) server.getCommandManager().unregister(m);
        registered.clear();
        int count = registerAll();
        logger.info("YediliSosyalMedya yuklendi: {} komut kayitli.", count);
        return count;
    }

    private String s(String key) {
        String v = cfg.getProperty(key);
        return v == null ? "" : v.trim();
    }

    private Component text(String legacy) {
        return LEG.deserialize(legacy);
    }

    private Component withPrefix(Component body) {
        String pre = cfg.getProperty("prefix", "");
        return pre.isEmpty() ? body : text(pre).append(body);
    }

    private static List<String> names(String csv) {
        List<String> out = new ArrayList<>();
        for (String n : csv.split(",")) {
            String t = n.trim().toLowerCase(Locale.ROOT);
            while (t.startsWith("/")) t = t.substring(1);
            if (!t.isEmpty() && !t.contains(" ") && !out.contains(t)) out.add(t);
        }
        return out;
    }

    private static boolean validUrl(String u) {
        try {
            URI uri = URI.create(u);
            String sc = uri.getScheme();
            return uri.getHost() != null && sc != null && (sc.equals("http") || sc.equals("https"));
        } catch (Exception e) {
            return false;
        }
    }

    private int registerAll() {
        int count = 0;
        for (String id : names(s("linkler"))) {
            List<String> cmds = names(s("link." + id + ".komutlar"));
            String url = s("link." + id + ".url");
            if (cmds.isEmpty() || !validUrl(url)) {
                logger.warn("'{}' linki atlandi: komut veya url gecersiz.", id);
                continue;
            }
            register(cmds, new LinkCommand(id, url));
            count += cmds.size();
        }
        if (s("urlgonder.aktif").equalsIgnoreCase("true")) {
            List<String> cmds = names(s("urlgonder.komutlar"));
            if (!cmds.isEmpty()) {
                register(cmds, new SendCommand());
                count += cmds.size();
            }
        }
        register(List.of("yedilisosyal", "ysm"), new AdminCommand());
        return count + 2;
    }

    private void register(List<String> cmds, SimpleCommand cmd) {
        var cm = server.getCommandManager();
        CommandMeta meta = cm.metaBuilder(cmds.get(0))
                .aliases(cmds.subList(1, cmds.size()).toArray(new String[0]))
                .plugin(this)
                .build();
        cm.register(meta, cmd);
        registered.add(meta);
    }

    private Component linkComponent(String url, String shown, String hover) {
        Component c = text(shown.isEmpty() ? "&f&n" + url : shown.replace("{url}", url))
                .clickEvent(ClickEvent.openUrl(url));
        if (!hover.isEmpty()) c = c.hoverEvent(HoverEvent.showText(text(hover)));
        return c;
    }

    // ------------------------------------------------------------------ komutlar
    /** /dc /discord /site /website ... */
    private final class LinkCommand implements SimpleCommand {
        private final String id, url;

        LinkCommand(String id, String url) { this.id = id; this.url = url; }

        @Override
        public void execute(Invocation inv) {
            Component msg = text(s("link." + id + ".mesaj"))
                    .append(linkComponent(url, s("link." + id + ".gorunen"), s("link." + id + ".hover")));
            inv.source().sendMessage(withPrefix(msg));
        }

        @Override
        public boolean hasPermission(Invocation inv) {
            String perm = s("link." + id + ".yetki");
            return perm.isEmpty() || inv.source().hasPermission(perm);
        }
    }

    /** /linkgonder <oyuncu|herkes> <url> [mesaj...] */
    private final class SendCommand implements SimpleCommand {
        @Override
        public void execute(Invocation inv) {
            var src = inv.source();
            String[] a = inv.arguments();
            if (a.length < 2) { src.sendMessage(text(s("mesaj.kullanim"))); return; }
            String url = a[1];
            if (!validUrl(url)) { src.sendMessage(text(s("mesaj.gecersiz-url"))); return; }
            String custom = a.length > 2 ? String.join(" ", java.util.Arrays.copyOfRange(a, 2, a.length)) + " " : null;
            Component msg = text(custom != null ? custom : s("urlgonder.varsayilan-mesaj"))
                    .append(linkComponent(url, s("urlgonder.gorunen"), s("urlgonder.hover")));
            Component out = withPrefix(msg);

            List<Player> targets = new ArrayList<>();
            String who = a[0];
            if (who.equalsIgnoreCase("herkes") || who.equalsIgnoreCase("all") || who.equals("*")) {
                targets.addAll(server.getAllPlayers());
            } else {
                var p = server.getPlayer(who);
                if (p.isEmpty()) {
                    src.sendMessage(text(s("mesaj.oyuncu-yok").replace("{oyuncu}", who)));
                    return;
                }
                targets.add(p.get());
            }
            for (Player p : targets) p.sendMessage(out);
            src.sendMessage(text(s("mesaj.gonderildi").replace("{sayi}", String.valueOf(targets.size()))));
        }

        @Override
        public List<String> suggest(Invocation inv) {
            String[] a = inv.arguments();
            if (a.length <= 1) {
                String pre = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
                List<String> l = new ArrayList<>();
                if ("herkes".startsWith(pre)) l.add("herkes");
                for (Player p : server.getAllPlayers()) if (p.getUsername().toLowerCase(Locale.ROOT).startsWith(pre)) l.add(p.getUsername());
                return l;
            }
            return a.length == 2 ? List.of("https://") : List.of();
        }

        @Override
        public boolean hasPermission(Invocation inv) {
            String perm = s("urlgonder.yetki");
            return perm.isEmpty() || inv.source().hasPermission(perm);
        }
    }

    /** /yedilisosyal reload */
    private final class AdminCommand implements SimpleCommand {
        @Override
        public void execute(Invocation inv) {
            var src = inv.source();
            String[] a = inv.arguments();
            if (a.length >= 1 && a[0].equalsIgnoreCase("reload")) {
                int n = reload();
                src.sendMessage(text(s("mesaj.yenilendi").replace("{komut}", String.valueOf(n))));
            } else {
                src.sendMessage(text("&7Kullanım: &f/yedilisosyal reload"));
            }
        }

        @Override
        public List<String> suggest(Invocation inv) {
            return inv.arguments().length <= 1 ? List.of("reload") : List.of();
        }

        @Override
        public boolean hasPermission(Invocation inv) {
            return inv.source().hasPermission(ADMIN);
        }
    }
}
