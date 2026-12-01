package com.ltz.hardware.infrastructure.client;

import java.net.InetAddress;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThat;

class DealLinkAddressPolicyTest {
    @ParameterizedTest
    @ValueSource(strings = {"https://www.amazon.com.tr/dp/1", "https://trendyol.com/a", "https://store.steampowered.com:443/app/1"})
    void listedStoresAndSubdomainsAreAccepted(String url) {
        assertThat(DealLinkAddressPolicy.store(URI.create(url))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://www.amazon.com.tr/dp/1", "https://evilamazon.com.tr/", "https://amazon.com.tr.evil.net/",
        "https://user@amazon.com.tr/", "https://amazon.com.tr:8443/", "https://169.254.169.254/", "https://localhost/",
        "https://m.media-amazon.com/a.jpg", "mailto:a@amazon.com.tr"})
    void everythingElseIsRejectedAsPage(String url) {
        assertThat(DealLinkAddressPolicy.store(URI.create(url))).isFalse();
    }

    @Test
    void imageHostsExtendStores() {
        assertThat(DealLinkAddressPolicy.image(URI.create("https://m.media-amazon.com/a.jpg"))).isTrue();
        assertThat(DealLinkAddressPolicy.image(URI.create("https://itopya.com/a.jpg"))).isTrue();
        assertThat(DealLinkAddressPolicy.image(URI.create("https://example.com/a.jpg"))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0", "10.0.0.1", "100.64.0.1", "127.0.0.1", "169.254.169.254", "172.16.0.1", "192.0.0.1",
        "192.168.1.1", "198.18.0.1", "224.0.0.1", "255.255.255.255", "::", "::1", "::ffff:10.0.0.1", "fe80::1", "fc00::1",
        "64:ff9b::a00:1", "2002:a00:1::", "2001:0:a00:1::", "ff02::1"})
    void internalAddressesAreNotPublic(String address) throws Exception {
        assertThat(DealLinkAddressPolicy.publicAddress(InetAddress.getByName(address))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.1.1.1", "100.128.0.1", "198.20.0.1", "2606:4700:4700::1111"})
    void globalAddressesArePublic(String address) throws Exception {
        assertThat(DealLinkAddressPolicy.publicAddress(InetAddress.getByName(address))).isTrue();
    }
}
