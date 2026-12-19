package com.ltz.hardware.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HardwareCampaignTest {
    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    private static HardwareCampaign.Terms terms(String title, String sale, String currency) {
        return new HardwareCampaign.Terms(title, "Mağaza", "https://itopya.com/urun", new BigDecimal("100.00"),
                new BigDecimal(sale), currency, NOW.minusSeconds(60), NOW.plusSeconds(3600), NOW);
    }

    @Test
    void failedUpdateLeavesEntityUntouched() {
        var campaign = new HardwareCampaign(UUID.randomUUID(), terms("İlk başlık", "80.00", "TRY"), NOW);
        var later = NOW.plusSeconds(10);

        assertThatIllegalArgumentException().isThrownBy(() -> campaign.update(terms("Yeni başlık", "90.00", "XXZ"), later));
        assertThatIllegalArgumentException().isThrownBy(() -> campaign.update(terms("Yeni başlık", "120.00", "TRY"), later));
        assertThatIllegalArgumentException().isThrownBy(() -> campaign.update(terms("Yeni başlık", "90.00", null), later));

        assertThat(campaign.getTitle()).isEqualTo("İlk başlık");
        assertThat(campaign.getSalePrice()).isEqualByComparingTo("80.00");
        assertThat(campaign.getCurrency()).isEqualTo("TRY");
        assertThat(campaign.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void successfulUpdateAssignsAllFields() {
        var campaign = new HardwareCampaign(UUID.randomUUID(), terms("İlk başlık", "80.00", "TRY"), NOW);
        var later = NOW.plusSeconds(10);

        campaign.update(terms("Yeni başlık", "70.00", "EUR"), later);

        assertThat(campaign.getTitle()).isEqualTo("Yeni başlık");
        assertThat(campaign.getSalePrice()).isEqualByComparingTo("70.00");
        assertThat(campaign.getCurrency()).isEqualTo("EUR");
        assertThat(campaign.getUpdatedAt()).isEqualTo(later);
        assertThat(campaign.discountPercent()).isEqualByComparingTo("30.00");
    }
}
