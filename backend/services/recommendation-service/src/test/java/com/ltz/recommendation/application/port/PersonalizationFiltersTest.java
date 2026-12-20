package com.ltz.recommendation.application.port;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ltz.recommendation.application.port.PersonalizationSource.Filters;
import org.junit.jupiter.api.Test;

/** Öneri filtreleri: tür/platform kodları küçük harfe normalize edilir, geçersiz metin ve boyut reddedilir. */
class PersonalizationFiltersTest {
    @Test
    void genreAndPlatformAreLowercasedSoUppercaseRequestsStillMatchCatalogCodes() {
        var filters = new Filters("RPG", "Win", 20);
        assertThat(filters.genre()).isEqualTo("rpg");
        assertThat(filters.platform()).isEqualTo("win");
    }

    @Test
    void absentFiltersStayNullAndMeanNoFilter() {
        var filters = new Filters(null, null, 1);
        assertThat(filters.genre()).isNull();
        assertThat(filters.platform()).isNull();
    }

    @Test
    void blankLongControlCharacterTextAndOutOfRangeSizeAreRejected() {
        assertThatThrownBy(() -> new Filters(" ", null, 20)).isInstanceOf(IllegalArgumentException.class);
        String tooLong = "x".repeat(Filters.MAX_TEXT_LENGTH + 1);
        assertThatThrownBy(() -> new Filters(null, tooLong, 20))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Filters("rpg\n", null, 20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Filters(null, null, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Filters(null, null, Filters.MAX_SIZE + 1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Filters("x".repeat(Filters.MAX_TEXT_LENGTH), null, Filters.MAX_SIZE).size()).isEqualTo(50);
    }
}
