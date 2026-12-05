package net.yedili.box;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 36 ozel esya: 3 tema x 12 tur. Her biri vanilla bir esyanin uzerine item_model ile oturur. */
final class Items {
    static final LegacyComponentSerializer LEG = LegacyComponentSerializer.legacyAmpersand();
    static final NamespacedKey ID_KEY = new NamespacedKey("yedilibox", "id");
    static final NamespacedKey UID_KEY = new NamespacedKey("yedilibox", "uid");

    record Def(String id, String theme, String kind, String base, String name) {
        NamespacedKey model() { return new NamespacedKey("yedili", id); }
        Material material() {
            Material m = Material.matchMaterial(base);
            return m != null ? m : Material.NETHERITE_SWORD;
        }
    }

    static final Map<String, String[]> THEMES = new LinkedHashMap<>(); // theme -> {Ad, renk}
    static final Map<String, String[]> KINDS = new LinkedHashMap<>();  // kind -> {baseMaterial, TrAd}
    static final List<Def> ALL = new ArrayList<>();
    static final Map<String, Def> BY_ID = new LinkedHashMap<>();

    static {
        THEMES.put("venom", new String[]{"Venom", "&5"});
        THEMES.put("buzul", new String[]{"Buzul", "&b"});
        THEMES.put("alev", new String[]{"Alev", "&6"});
        THEMES.put("amethyst", new String[]{"Ametist", "&d"});
        THEMES.put("zombie", new String[]{"Zombi", "&2"});
        THEMES.put("orumcek", new String[]{"Örümcek", "&4"});
        THEMES.put("enderman", new String[]{"Enderman", "&5"});
        THEMES.put("cadi", new String[]{"Cadı", "&9"});
        THEMES.put("warden", new String[]{"Warden", "&3"});
        THEMES.put("shulker", new String[]{"Shulker", "&d"});
        THEMES.put("ejderha", new String[]{"Ender Ejderhası", "&5"});
        THEMES.put("creeper", new String[]{"Creeper", "&a"});
        THEMES.put("devil", new String[]{"Şeytan", "&c"});
        THEMES.put("golem", new String[]{"Demir Golem", "&7"});
        THEMES.put("ocean", new String[]{"Okyanus", "&b"});
        THEMES.put("wither", new String[]{"Wither", "&8"});
        THEMES.put("ghast", new String[]{"Ghast", "&f"});
        THEMES.put("legendary", new String[]{"Efsanevi", "&6"});
        THEMES.put("skeleton", new String[]{"İskelet", "&7"});
        THEMES.put("king", new String[]{"Kral", "&e"});
        KINDS.put("sword", new String[]{"NETHERITE_SWORD", "Kılıcı"});
        KINDS.put("pickaxe", new String[]{"NETHERITE_PICKAXE", "Kazması"});
        KINDS.put("silkpick", new String[]{"NETHERITE_PICKAXE", "İpek Kazması"});
        KINDS.put("axe", new String[]{"NETHERITE_AXE", "Baltası"});
        KINDS.put("shovel", new String[]{"NETHERITE_SHOVEL", "Küreği"});
        KINDS.put("trident", new String[]{"TRIDENT", "Üçlü Mızrağı"});
        KINDS.put("spear", new String[]{"NETHERITE_SPEAR", "Mızrağı"});
        KINDS.put("mace", new String[]{"MACE", "Gürzü"});
        KINDS.put("elytra", new String[]{"ELYTRA", "Kanatları"});
        KINDS.put("helmet", new String[]{"NETHERITE_HELMET", "Miğferi"});
        KINDS.put("chestplate", new String[]{"NETHERITE_CHESTPLATE", "Göğüslüğü"});
        KINDS.put("leggings", new String[]{"NETHERITE_LEGGINGS", "Pantolonu"});
        KINDS.put("boots", new String[]{"NETHERITE_BOOTS", "Botları"});
        for (String t : THEMES.keySet())
            for (Map.Entry<String, String[]> k : KINDS.entrySet()) {
                if (!has(t, k.getKey())) continue;
                Def d = new Def(t + "_" + k.getKey(), t, k.getKey(), k.getValue()[0], k.getValue()[1]);
                ALL.add(d);
                BY_ID.put(d.id(), d);
            }
    }

    /** Eski 3 temada 12 esya, yeni temalarda resmi olan 8-9 esya var. */
    static boolean has(String theme, String kind) {
        if (kind.equals("silkpick")) return theme.equals("amethyst");
        if (theme.equals("venom") || theme.equals("buzul") || theme.equals("alev")) return true;
        if (kind.equals("shovel")) return theme.equals("amethyst");
        if (kind.equals("trident") || kind.equals("spear")) return theme.equals("legendary") || theme.equals("king");
        return !(kind.equals("mace") && (theme.equals("amethyst") || theme.equals("zombie") || theme.equals("orumcek") || theme.equals("ghast")));
    }

    static ItemStack make(Def d) {
        ItemStack it = new ItemStack(d.material());
        ItemMeta m = it.getItemMeta();
        String[] th = THEMES.get(d.theme());
        m.displayName(deco(th[1] + "&l" + th[0] + " " + d.name()));
        applyLook(m, d);
        m.setUnbreakable(true);
        m.getPersistentDataContainer().set(ID_KEY, PersistentDataType.STRING, d.id());
        m.getPersistentDataContainer().set(UID_KEY, PersistentDataType.STRING, java.util.UUID.randomUUID().toString().substring(0, 8));
        it.setItemMeta(m);
        return it;
    }

    /** item_model + (zirhsa) giyilince gorunen ozel model. Eski esyalari yenilemek icin tekrar cagrilabilir. */
    static void applyLook(ItemMeta m, Def d) {
        m.setItemModel(d.model());
        EquipmentSlot slot = switch (d.kind()) {
            case "helmet" -> EquipmentSlot.HEAD;
            case "chestplate", "elytra" -> EquipmentSlot.CHEST;
            case "leggings" -> EquipmentSlot.LEGS;
            case "boots" -> EquipmentSlot.FEET;
            default -> null;
        };
        if (slot != null) {
            EquippableComponent eq = m.getEquippable();
            eq.setSlot(slot);
            eq.setModel(new NamespacedKey("yedili", d.kind().equals("elytra") ? d.theme() + "_wings" : d.theme()));
            m.setEquippable(eq);
        }
    }

    /** {Guc adi, aciklama satirlari...} */
    static String[] desc(String theme, String kind) {
        String t = theme;
        String[] nd = newDesc(theme, kind);
        if (nd != null) return nd;
        switch (kind) {
            case "sword": return switch (t) {
                case "venom" -> new String[]{"Zehir Çarpması", "Vurunca zehirler, bazen yakındakileri havaya fırlatır.", "Sağ tık: zehir topu (hasar + zehir + wither)."};
                case "buzul" -> new String[]{"Buz Çarpması", "Vurunca yavaşlatır, belli aralıkla 5 sn dondurur.", "Sağ tık: buz topu (hasar + yavaşlama)."};
                default -> new String[]{"Ejderha Alevi", "Vurunca yakar, level 3'ten sonra çevreye alev yayar.", "Sağ tık: ejderha topu (hasar + 3 sn yavaşlatma)."};
            };
            case "pickaxe": return switch (t) {
                case "venom" -> new String[]{"Zehir Gözü", "Elde tutarken gece görüşü ve kazma hızı verir."};
                case "buzul" -> new String[]{"Kristal Hız", "Elde tutarken çok yüksek kazma hızı verir."};
                default -> new String[]{"Eritici", "Kazılan madenleri otomatik eritir, kazma hızı verir."};
            };
            case "axe": return switch (t) {
                case "venom" -> new String[]{"Kanama", "Vurunca kanatır (wither), level başına bonus hasar verir."};
                case "buzul" -> new String[]{"Buz Kırığı", "Yavaşlamış veya donmuş hedeflere ekstra hasar verir."};
                default -> new String[]{"Lav Yarığı", "Vurduğun kişinin yanındakilere de alev hasarı verir."};
            };
            case "shovel": return switch (t) {
                case "venom" -> new String[]{"Çevik Adım", "Elde tutarken zıplama ve hız verir."};
                case "buzul" -> new String[]{"Buz Pateni", "Elde tutarken yüksek hız verir."};
                default -> new String[]{"Kor Adımı", "Elde tutarken ateş direnci ve hız verir."};
            };
            case "trident": return switch (t) {
                case "venom" -> new String[]{"Zehir Çekimi", "Vurduğun hedefi sana doğru çeker ve zehirler."};
                case "buzul" -> new String[]{"Buz Halkası", "Vurunca çevredekileri yavaşlatır."};
                default -> new String[]{"Yıldırım", "Vurunca hedefe yıldırım düşürür."};
            };
            case "spear": return switch (t) {
                case "venom" -> new String[]{"Zehirli Atılış", "Sağ tık: ileri atıl, çarptıklarını zehirle."};
                case "buzul" -> new String[]{"Buz Atılışı", "Sağ tık: ileri atıl, çarptıklarını yavaşlat."};
                default -> new String[]{"Alev Atılışı", "Sağ tık: ileri atıl, çarptıklarını yak."};
            };
            case "mace": return switch (t) {
                case "venom" -> new String[]{"Venom Dalışı", "Havadan düşerek vurunca zehir şoku: hasar, zehir ve venom sesi."};
                case "buzul" -> new String[]{"Buz Çöküşü", "Havadan düşerek vurunca buz şoku: hasar ve dondurma."};
                default -> new String[]{"Magma Çöküşü", "Havadan düşerek vurunca alev şoku: hasar ve yakma."};
            };
            default: {
                String bonus = switch (t) {
                    case "venom" -> "zehir ve wither bağışıklığı, saldıranı zehirler";
                    case "buzul" -> "donma bağışıklığı, saldıranı yavaşlatır";
                    default -> "ateş ve lav bağışıklığı, vuranı yakar";
                };
                String extra = kind.equals("elytra") ? "Duvara çarpma hasarını engeller." : "Her parça hasarı azaltır.";
                return new String[]{"Set Gücü", extra, "4 parça takınca: " + bonus + "."};
            }
        }
    }

    private static String[] newDesc(String t, String kind) {
        switch (t) {
            case "amethyst": return switch (kind) {
                case "sword" -> new String[]{"Kristal Kırığı", "Vurunca hedefi parlatır, bazen çevreye kristal şoku yayar.", "Sağ tık: kristal topu (hasar + parlama + yavaşlama)."};
                case "pickaxe" -> new String[]{"Kristal Hızı", "Elde tutarken yüksek kazma hızı verir.", "3x3 alan kazar, Şans III ile daha çok maden düşer."};
                case "silkpick" -> new String[]{"İpek Kristal", "Elde tutarken yüksek kazma hızı verir.", "3x3 alan kazar, İpek Dokunuşu ile blokları olduğu gibi alırsın."};
                case "shovel" -> new String[]{"Kristal Yürüyüşü", "Elde tutarken kazma hızı ve hız verir.", "3x3 alan kazar."};
                case "axe" -> new String[]{"Kristal Yarığı", "Parlayan hedeflere ekstra hasar verir, çevreye kırık saçar."};
                default -> setDesc(kind, "büyü hasarı bağışıklığı, saldıranı parlatıp zayıflatır");
            };
            case "zombie": return switch (kind) {
                case "sword" -> new String[]{"Çürütme", "Vurunca çürütür (açlık + wither), level 3'ten sonra can çalar.", "Sağ tık: çürüme topu (hasar + açlık + zehir)."};
                case "pickaxe" -> new String[]{"Aç Gözlü", "Elde tutarken kazma hızı ve tokluk verir."};
                case "axe" -> new String[]{"Kemik Kırıcı", "Vurunca yavaşlatır ve zayıflatır, level başına bonus hasar verir."};
                default -> setDesc(kind, "ölümden dönüş: ölümcül vuruşta 8 can ile ayakta kalırsın (3 dk bekleme), saldıranı zayıflatır");
            };
            case "orumcek": return switch (kind) {
                case "sword" -> new String[]{"Ağ Sarma", "Vurunca ağır yavaşlatır ve zehirler.", "Sağ tık: ağ topu (hasar + güçlü yavaşlama + zehir)."};
                case "pickaxe" -> new String[]{"Mağara Gözü", "Elde tutarken gece görüşü ve kazma hızı verir."};
                case "axe" -> new String[]{"Zehirli Diş", "Vurunca zehirler, zehirli hedefe ekstra hasar verir."};
                default -> setDesc(kind, "zehir bağışıklığı, yüksek zıplama, saldıranı yavaşlatır");
            };
            case "skeleton": return switch (kind) {
                case "sword" -> new String[]{"Kemik Okçusu", "Vurunca soldurur (Wither), yüksek seviyede yavaşlatır.", "Sağ tık: basılı tut, yay gibi dolsun, bırakınca ok fırlat.", "Seviye arttıkça şarj hızlanır; üçlü ok şansı ve efektli oklar."};
                case "pickaxe" -> new String[]{"Kemik Madeni", "Elde tutarken gece görüşü ve kazma hızı verir."};
                case "axe" -> new String[]{"Kemik Kıran", "Vurunca soldurur, level başına bonus hasar verir."};
                case "mace" -> new String[]{"Kemik Çöküşü", "Havadan düşerek vurunca çevreyi soldurur ve yavaşlatır."};
                default -> setDesc(kind, "ok bağışıklığı, hız, saldıranı yavaşlatır");
            };
            case "enderman": return switch (kind) {
                case "sword" -> new String[]{"Boşluk Vuruşu", "Vurunca bazen hedefi kör eder.", "Sağ tık: ileri ışınlan (en fazla 8 blok)."};
                case "pickaxe" -> new String[]{"Uçurum Gözü", "Elde tutarken gece görüşü ve kazma hızı verir."};
                case "axe" -> new String[]{"Boşluk Yarığı", "Vurunca kör eder, level başına bonus hasar verir."};
                case "mace" -> new String[]{"Boşluk Çöküşü", "Havadan düşerek vurunca çevreyi kör eder ve sersemletir."};
                default -> setDesc(kind, "düşme hasarı bağışıklığı, %10 ışınlanarak kaçınma, saldıranı kör eder");
            };
            case "cadi": return switch (kind) {
                case "sword" -> new String[]{"Cadı Büyüsü", "Vurunca rastgele bir lanet (zehir, zayıflık, yavaşlık, körlük).", "Sağ tık: iksir topu (rastgele lanet)."};
                case "pickaxe" -> new String[]{"Simya Kazması", "Elde tutarken kazma hızı ve su altı nefesi verir."};
                case "axe" -> new String[]{"Karışım", "Vurunca rastgele lanet bırakır, bonus hasar verir."};
                case "mace" -> new String[]{"Kazan Çöküşü", "Havadan düşerek vurunca çevreye rastgele lanetler yağdırır."};
                default -> setDesc(kind, "büyü hasarı bağışıklığı, saldırana rastgele lanet atar");
            };
            case "warden": return switch (kind) {
                case "sword" -> new String[]{"Sonik Vuruş", "Vurunca karanlık verir, bazen sonik şok yayar.", "Sağ tık: sonik dalga (hasar + karanlık)."};
                case "pickaxe" -> new String[]{"Derin Karanlık", "Elde tutarken gece görüşü ve yüksek kazma hızı verir."};
                case "axe" -> new String[]{"Ezici Darbe", "Vurunca karanlık verir, level başına bonus hasar verir."};
                case "mace" -> new String[]{"Sonik Çöküş", "Havadan düşerek vurunca sonik patlama: hasar ve karanlık."};
                default -> setDesc(kind, "sonik hasar bağışıklığı, gece görüşü, saldıranı karanlığa gömer");
            };
            case "shulker": return switch (kind) {
                case "sword" -> new String[]{"Levitasyon", "Vurunca hedefi havaya kaldırır.", "Sağ tık: kabuk topu (hasar + levitasyon)."};
                case "pickaxe" -> new String[]{"Kabuk Gücü", "Elde tutarken kazma hızı ve direnç verir."};
                case "axe" -> new String[]{"Kabuk Kırığı", "Havadaki hedeflere ekstra hasar verir."};
                case "mace" -> new String[]{"Kabuk Çöküşü", "Havadan düşerek vurunca çevreyi havaya fırlatır."};
                default -> setDesc(kind, "düşme hasarı bağışıklığı, yavaş düşme, saldıranı havaya kaldırır");
            };
            case "ejderha": return switch (kind) {
                case "sword" -> new String[]{"Ejderha Nefesi", "Vurunca çevreye ejderha nefesi yayar (hasar + wither).", "Sağ tık: ejderha topu (hasar + yavaşlama)."};
                case "pickaxe" -> new String[]{"Ender Gücü", "Elde tutarken çok yüksek kazma hızı ve hız verir."};
                case "axe" -> new String[]{"Ejderha Pençesi", "Vurunca çevredekilere de pençe hasarı verir."};
                case "mace" -> new String[]{"Ejderha Çöküşü", "Havadan düşerek vurunca nefes şoku: hasar ve wither."};
                default -> setDesc(kind, "düşme ve nefes hasarı bağışıklığı, saldıranı witherlar");
            };
            case "creeper": return switch (kind) {
                case "sword" -> new String[]{"Patlama", "Vurunca bazen blok kırmayan patlama yapar.", "Sağ tık: patlayan top (hasar + fırlatma)."};
                case "pickaxe" -> new String[]{"Fitil Hızı", "Elde tutarken kazma hızı ve hız verir."};
                case "axe" -> new String[]{"Fitil", "Vurunca bazen küçük patlama yapar, bonus hasar verir."};
                case "mace" -> new String[]{"Büyük Patlama", "Havadan düşerek vurunca blok kırmayan büyük patlama yapar."};
                default -> setDesc(kind, "patlama bağışıklığı, vurulunca %15 şansla saldıranın yanında patlama");
            };
            case "devil": return switch (kind) {
                case "sword" -> new String[]{"Cehennem Mührü", "Vurunca hedefi yakar, bazen zayıflatır.", "Sağ tık: cehennem topu (hasar + yanma)."};
                case "pickaxe" -> new String[]{"Lav Kalbi", "Elde tutarken kazma hızı ve ateş direnci verir."};
                case "axe" -> new String[]{"Cehennem Pençesi", "Vurunca yakar, level başına bonus hasar verir."};
                case "mace" -> new String[]{"Cehennem Çöküşü", "Havadan düşerek vurunca çevreyi yakar."};
                default -> setDesc(kind, "ateş ve lav bağışıklığı, saldıranı yakar");
            };
            case "golem": return switch (kind) {
                case "sword" -> new String[]{"Demir Yumruk", "Vurunca hedefi güçlü şekilde geri savurur ve yavaşlatır.", "Sağ tık: demir top (hasar + yavaşlama)."};
                case "pickaxe" -> new String[]{"Demir Deri", "Elde tutarken kazma hızı ve direnç verir."};
                case "axe" -> new String[]{"Ezici Yumruk", "Vurunca yavaşlatır, level başına bonus hasar verir."};
                case "mace" -> new String[]{"Golem Darbesi", "Havadan düşerek vurunca çevredekileri havaya fırlatır."};
                default -> setDesc(kind, "düşme hasarı bağışıklığı, sürekli direnç, saldıranı geri savurur");
            };
            case "ocean": return switch (kind) {
                case "sword" -> new String[]{"Med-Cezir", "Vurunca hedefi dalga gibi geri iter ve yavaşlatır.", "Sağ tık: su topu (hasar + yavaşlama + mide bulantısı)."};
                case "pickaxe" -> new String[]{"Derin Kazı", "Elde tutarken kazma hızı, su altı nefesi ve kanal gücü verir."};
                case "axe" -> new String[]{"Derin Pençe", "Vurunca yavaşlatır, sudaki hedeflere ekstra hasar verir."};
                case "mace" -> new String[]{"Tsunami", "Havadan düşerek vurunca çevreyi dalga gibi savurur ve yavaşlatır."};
                default -> setDesc(kind, "boğulma bağışıklığı, su altı nefesi, yunus hızı, saldıranı yavaşlatır");
            };
            case "wither": return switch (kind) {
                case "sword" -> new String[]{"Wither Kafatası", "Vurunca hedefi witherlar.", "Sağ tık: kafatası topu (hasar + wither + karanlık)."};
                case "pickaxe" -> new String[]{"Kemik Madeni", "Elde tutarken gece görüşü ve kazma hızı verir."};
                case "axe" -> new String[]{"Kemik Parçalayıcı", "Vurunca witherlar, witherlı hedefe ekstra hasar verir."};
                case "mace" -> new String[]{"Wither Çöküşü", "Havadan düşerek vurunca çevreyi witherlar."};
                default -> setDesc(kind, "wither bağışıklığı, saldıranı witherlar");
            };
            case "ghast": return switch (kind) {
                case "sword" -> new String[]{"Hayalet Çığlığı", "Vurunca hedefi parlatır ve yavaşlatır.", "Sağ tık: gözyaşı topu (blok kırmayan patlama)."};
                case "pickaxe" -> new String[]{"Ağıt Kazması", "Elde tutarken kazma hızı ve yavaş düşme verir."};
                case "axe" -> new String[]{"Ağıt", "Vurunca zayıflatır, level başına bonus hasar verir."};
                default -> setDesc(kind, "patlama bağışıklığı, yavaş düşme, saldırana gözyaşı patlaması");
            };
            case "legendary": return switch (kind) {
                case "sword" -> new String[]{"Efsanevi Yıldırım", "Vurunca hedefi parlatır, bazen yıldırım düşürür.", "Sağ tık: altın ışın (hasar + parlama + zayıflık)."};
                case "pickaxe" -> new String[]{"Altın Damar", "Elde tutarken yüksek kazma hızı, gece görüşü ve hız verir."};
                case "axe" -> new String[]{"Efsanevi Balta", "Vurunca çevredekilere de hasar verir, parlatır."};
                case "spear" -> new String[]{"Altın Mızrak", "Vurunca parlatır ve zayıflatır.", "Sağ tık: ileri atılış."};
                case "mace" -> new String[]{"Altın Çöküş", "Havadan düşerek vurunca çevreyi parlatır ve zayıflatır."};
                case "trident" -> new String[]{"Gök Gürültüsü", "Vurunca yıldırım efekti ve ekstra hasar verir."};
                default -> setDesc(kind, "ateş ve büyü bağışıklığı, saldıranı parlatır");
            };
            case "king": return switch (kind) {
                case "sword" -> new String[]{"Kraliyet Fermanı", "Vurunca hedefi yavaşlatıp zayıflatır.", "Sağ tık: taç ışını (hasar + yavaşlama + parlama)."};
                case "pickaxe" -> new String[]{"Kraliyet Hazinesi", "Elde tutarken yüksek kazma hızı, gece görüşü ve hız verir."};
                case "axe" -> new String[]{"Cellat Baltası", "Vurunca yavaşlatır, level başına bonus hasar verir."};
                case "spear" -> new String[]{"Kraliyet Mızrağı", "Vurunca yavaşlatır ve parlatır.", "Sağ tık: ileri atılış."};
                case "mace" -> new String[]{"Taç Çöküşü", "Havadan düşerek vurunca çevreyi yavaşlatır ve savurur."};
                case "trident" -> new String[]{"Kral Üçlüsü", "Vurunca yıldırım efekti ve ekstra hasar verir."};
                default -> setDesc(kind, "düşme ve büyü bağışıklığı, saldıranı parlatır");
            };
            default: return null;
        }
    }

    private static String[] setDesc(String kind, String bonus) {
        String extra = kind.equals("elytra") ? "Duvara çarpma hasarını engeller." : "Her parça hasarı azaltır.";
        return new String[]{"Set Gücü", extra, "4 parça takınca: " + bonus + "."};
    }

    static Component deco(String legacy) {
        return LEG.deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }
}
