package com.ltz.game.application.port;

import com.ltz.game.domain.enums.LanguageSupportStatus;
import com.ltz.game.domain.exception.ProviderException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GameProviderContractTest {
    @Test void invalidPriceIsReportedAsInvalidProviderData() {
        var error = assertThrows(ProviderException.class, () -> new GameProvider.StorePrice(200, 100, 0, null));
        assertEquals("INVALID_PROVIDER_RESPONSE", error.code());
    }

    @Test void linkedParentMustHaveAnExternalId() {
        var error = assertThrows(ProviderException.class,
                () -> new GameProvider.RelationEvidence(1, GameProvider.ParentState.LINKED, null));
        assertEquals("INVALID_PROVIDER_RESPONSE", error.code());
    }

    @Test void emptyItemEvidenceIsRejected() {
        var error = assertThrows(ProviderException.class, () -> new GameProvider.ItemEvidence(null, null));
        assertEquals("INVALID_PROVIDER_RESPONSE", error.code());
    }

    @Test void blankProviderTypeIsRejected() {
        var error = assertThrows(ProviderException.class, () -> new GameProvider.ItemEvidence(" ", null));
        assertEquals("INVALID_PROVIDER_RESPONSE", error.code());
    }

    @Test void malformedLanguageCodeIsRejected() {
        var error = assertThrows(ProviderException.class, () -> new GameProvider.LanguageSupport("en_US",
                LanguageSupportStatus.SUPPORTED, LanguageSupportStatus.UNKNOWN, LanguageSupportStatus.UNKNOWN));
        assertEquals("INVALID_PROVIDER_RESPONSE", error.code());
    }
}
