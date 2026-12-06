package net.yedili.towny;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Veri siniflari. Hepsi UUID tabanlidir (Java + Bedrock/Floodgate ayni sekilde calisir). */
final class Model {
    private Model() { }

    enum Rank { BASKAN, YARDIMCI, SAKIN }

    /** Kasaba izinleri (bit maskesi). */
    static final int P_KIR = 1, P_KOY = 2, P_SANDIK = 4, P_KULLAN = 8, P_VARLIK = 16, P_HEPSI = 31;
    static final String[] PERM_IDS = {"kir", "koy", "sandik", "kullan", "varlik"};

    static final class Resident {
        final UUID id;
        String name;
        String town;              // kasaba anahtari (kucuk harf) ya da null
        Rank rank = Rank.SAKIN;
        String nationRank;        // "VEZIR" ya da null (kral ulusun kayidindan okunur)
        String job;               // MADENCI, CIFTCI, ODUNCU, AVCI ya da null
        long balance;
        long jobChanged;
        int perms = -1;           // -1: rutbe varsayilani; aksi halde bu uyeye ozel izin maskesi
        // calisma zamani (kaydedilmez)
        boolean border;
        Resident(UUID id, String name) { this.id = id; this.name = name; }
    }

    static final class Town {
        final String key;
        String name;
        UUID mayor;
        String nation;            // ulus anahtari ya da null
        long bank, debt, tax;
        boolean ruined, alarm = true;
        int permSakin = P_HEPSI, permYardimci = P_HEPSI;
        Integer spawnX, spawnY, spawnZ;   // /town setspawn (null = merkez chunk)
        long created;
        String homeWorld;
        int homeX, homeZ;         // merkez chunk
        final Set<UUID> members = new LinkedHashSet<>();
        Town(String key, String name) { this.key = key; this.name = name; }
    }

    static final class Nation {
        final String key;
        String name;
        UUID king;
        String capital;           // baskent kasaba anahtari
        final Set<String> towns = new LinkedHashSet<>();
        final Set<UUID> viziers = new HashSet<>();
        Nation(String key, String name) { this.key = key; this.name = name; }
    }

    record ChunkKey(String world, int x, int z) { }

    static final class Claim {
        final ChunkKey key;
        String town;
        UUID owner;               // arsa sahibi (null = kasaba arazisi)
        long price;               // 0 = satilik degil
        Claim(ChunkKey key, String town) { this.key = key; this.town = town; }
    }

    static final class War {
        final String id;
        final String attacker, defender;   // kasaba anahtarlari
        final long start, end;
        int atkKills, defKills;            // savas skoru (bellekte)
        War(String id, String attacker, String defender, long start, long end) {
            this.id = id; this.attacker = attacker; this.defender = defender; this.start = start; this.end = end;
        }
    }

    static String key(String s) {
        return s.toLowerCase(java.util.Locale.ROOT).replace("̇", "");
    }
}
