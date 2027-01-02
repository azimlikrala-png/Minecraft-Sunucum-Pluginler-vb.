package net.yedili.rankpaketi;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.player.ResourcePackInfo;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.slf4j.Logger;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HexFormat;
import java.util.Properties;

/**
 * Velocity'ye kurulur. Java oyunculara YediliNETWORK rutbe/baslik kaynak paketini otomatik indirtir,
 * Bedrock paketini de Geyser'in packs klasorune kopyalar.
 */
@Plugin(id = "yedilirankpaketi", name = "YediliRankPaketi", version = "1.0.6", authors = {"YediliNETWORK"})
public final class YediliRankPaketi {
    private static final String DEFAULT_URL =
            "https://github.com/azimlikrala-png/Minecraft-Sunucum-Pluginler-vb./releases/download/rankpaketi-son-surum/YediliRank-Java.zip";
    private static final String DEFAULT_SHA1 = "ad4f9a2289fc4b8ac7613dc723f1700366ca6197";

    private final ProxyServer proxy;
    private final Logger log;
    private final Path dir;
    private final Properties cfg = new Properties();

    @Inject
    public YediliRankPaketi(ProxyServer proxy, Logger log, @DataDirectory Path dir) {
        this.proxy = proxy;
        this.log = log;
        this.dir = dir;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent e) {
        try {
            Files.createDirectories(dir);
            Path f = dir.resolve("ayarlar.txt");
            if (!Files.exists(f)) {
                Files.writeString(f, String.join("\n",
                        "# YediliRankPaketi ayarlari. Degistirince Velocity'yi yeniden baslat.",
                        "# Java paketinin indirme adresi (herkese acik olmali)",
                        "url=" + DEFAULT_URL,
                        "# Paketin SHA-1 degeri (paketi degistirirsen guncelle)",
                        "sha1=" + DEFAULT_SHA1,
                        "# true: paketi kabul etmeyen oyuncu atilir",
                        "zorunlu=false",
                        "# Oyuncuya gorunen mesaj (& renk kodlari)",
                        "mesaj=&bYediliNETWORK &7ozel rutbe ve baslik paketi",
                        "# Bedrock paketini Geyser'in packs klasorune kopyala",
                        "bedrock-kopyala=true",
                        "geyser-packs=plugins/Geyser-Velocity/packs",
                        "# true: paket teklifi Java oyunculara otomatik gider",
                        "java-gonder=true", ""));
            }
            try (var in = Files.newBufferedReader(f)) { cfg.load(in); }
        } catch (Exception ex) {
            log.warn("Ayar okunamadi: {}", ex.toString());
        }
        if (Boolean.parseBoolean(cfg.getProperty("bedrock-kopyala", "true"))) copyBedrock();
    }

    private void copyBedrock() {
        try (InputStream in = getClass().getResourceAsStream("/YediliRank-Bedrock.mcpack")) {
            if (in == null) { log.warn("Bedrock paketi jar icinde yok."); return; }
            Path packs = Path.of(cfg.getProperty("geyser-packs", "plugins/Geyser-Velocity/packs"));
            Files.createDirectories(packs);
            Files.copy(in, packs.resolve("YediliRank-Bedrock.mcpack"), StandardCopyOption.REPLACE_EXISTING);
            log.info("Bedrock paketi kopyalandi: {} (Geyser'i/Velocity'yi yeniden baslat)", packs.resolve("YediliRank-Bedrock.mcpack"));
        } catch (Exception ex) {
            log.warn("Bedrock paketi kopyalanamadi: {}", ex.toString());
        }
    }

    private static boolean bedrock(Player p) {
        return p.getUniqueId().getMostSignificantBits() == 0L || p.getUsername().startsWith(".");
    }

    @Subscribe
    public void onConnect(ServerPostConnectEvent e) {
        if (e.getPreviousServer() != null) return; // sadece ilk baglanti
        if (!Boolean.parseBoolean(cfg.getProperty("java-gonder", "true"))) return;
        Player p = e.getPlayer();
        if (bedrock(p)) return;
        try {
            String url = cfg.getProperty("url", DEFAULT_URL).trim();
            String sha = cfg.getProperty("sha1", DEFAULT_SHA1).trim();
            var b = proxy.createResourcePackBuilder(url)
                    .setShouldForce(Boolean.parseBoolean(cfg.getProperty("zorunlu", "false")))
                    .setPrompt(LegacyComponentSerializer.legacyAmpersand().deserialize(cfg.getProperty("mesaj", "")));
            if (!sha.isEmpty()) b.setHash(HexFormat.of().parseHex(sha));
            ResourcePackInfo info = b.build();
            p.sendResourcePackOffer(info);
        } catch (Exception ex) {
            log.warn("Paket teklifi gonderilemedi ({}): {}", p.getUsername(), ex.toString());
        }
    }
}
