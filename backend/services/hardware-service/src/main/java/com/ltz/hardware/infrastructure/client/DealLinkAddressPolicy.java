package com.ltz.hardware.infrastructure.client;

import java.net.InetAddress;
import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * SECURITY.md §7: kullanıcı bağlantısına sunucu isteği yalnız burada listelenen ana makinelere
 * gider. Liste bir güvenlik sınırıdır; genişletmek kod incelemesi gerektirir, joker yoktur.
 */
final class DealLinkAddressPolicy {
    private static final Set<String> STORES = Set.of("amazon.com.tr", "amazon.com", "hepsiburada.com", "trendyol.com",
            "n11.com", "vatanbilgisayar.com", "itopya.com", "incehesap.com", "sinerji.gen.tr", "gaming.gen.tr",
            "mediamarkt.com.tr", "teknosa.com", "pttavm.com", "pazarama.com", "idefix.com", "tebilon.com",
            "steampowered.com", "epicgames.com", "gog.com", "humblebundle.com", "greenmangaming.com", "fanatical.com",
            "playstation.com", "xbox.com", "nintendo.com", "asus.com", "msi.com", "lenovo.com", "hp.com",
            "monsternotebook.com.tr", "casper.com.tr", "logitechg.com", "razer.com", "steelseries.com", "corsair.com");
    private static final Set<String> IMAGE_HOSTS = Set.of("media-amazon.com", "ssl-images-amazon.com", "dsmcdn.com",
            "productimages.hepsiburada.net", "n11scdn.akamaized.net", "steamstatic.com", "gog-statics.com",
            "hb.imgix.net", "store-images.s-microsoft.com", "assets.nintendo.com", "assets.nintendo.eu");

    private DealLinkAddressPolicy() { }

    /** Mağaza bağlantısı: yalnız https, kimlik bilgisiz, 443 portu ve allowlist'teki ana makine. */
    static boolean store(URI uri) {
        return https(uri) && listed(STORES, uri.getHost());
    }

    /**
     * Görsel bağlantısı: mağaza ana makineleri veya ek görsel CDN'leri; aynı https kuralları
     * geçerlidir.
     */
    static boolean image(URI uri) {
        return https(uri) && (listed(STORES, uri.getHost()) || listed(IMAGE_HOSTS, uri.getHost()));
    }

    /** Şema https, ana makine var, kimlik bilgisi yok ve port varsayılan (443) olmalıdır. */
    private static boolean https(URI uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    /**
     * Yalnız tam ad veya nokta ile ayrılmış alt alan adı: evilamazon.com ve amazon.com.evil.net
     * eşleşmez.
     */
    private static boolean listed(Set<String> hosts, String host) {
        var lower = host.toLowerCase(Locale.ROOT);
        return hosts.stream().anyMatch(allowed -> lower.equals(allowed) || lower.endsWith("." + allowed));
    }

    /**
     * DNS çözümlemesinden dönen adresin genel ağa ait olduğunu doğrular (SSRF engeli); yerel,
     * özel, bağlantı-yerel ve multicast adresler reddedilir.
     */
    static boolean publicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isSiteLocalAddress()
                || address.isLinkLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        var bytes = address.getAddress();
        return bytes.length == 4 ? publicV4(bytes) : publicV6(bytes);
    }

    /**
     * Ek olarak 0.0.0.0/8, 224.0.0.0 ve üstü (multicast/rezerve, RFC 5735), CGNAT
     * (100.64.0.0/10), benchmark (198.18.0.0/15) ve 192.0.0.0/24 aralıklarını dışarıda bırakır.
     */
    private static boolean publicV4(byte[] bytes) {
        int first = bytes[0] & 0xff;
        int second = bytes[1] & 0xff;
        boolean carrierNat = first == 100 && second >= 64 && second <= 127;
        boolean benchmark = first == 198 && (second == 18 || second == 19);
        boolean protocol = first == 192 && second == 0;
        return first != 0 && first < 224 && !carrierNat && !benchmark && !protocol;
    }

    /**
     * Yalnız 2000::/3; IPv4 taşıyan Teredo (2001:0::/32) ve 6to4 (2002::/16) ile ULA/NAT64 dışarıda
     * kalır.
     */
    private static boolean publicV6(byte[] bytes) {
        int head = ((bytes[0] & 0xff) << 8) | (bytes[1] & 0xff);
        boolean global = (head & 0xe000) == 0x2000;
        boolean teredo = head == 0x2001 && bytes[2] == 0 && bytes[3] == 0;
        return global && !teredo && head != 0x2002;
    }
}
