package com.ltz.game.application.port;

import com.ltz.game.domain.enums.LanguageSupportStatus;
import com.ltz.game.domain.exception.ProviderException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    private static void assertCode(String code, org.junit.jupiter.api.function.Executable call) {
        assertEquals(code, assertThrows(ProviderException.class, call).code());
    }

    @Test void aProviderThatDeclaresNoExtraCapabilityRejectsEveryOptionalOperation() {
        GameProvider provider = new GameProvider() {
            @Override public String provider() { return "TEST"; }
            @Override public Set<Capability> capabilities() { return Set.of(); }
            @Override public CatalogPage catalog(CatalogQuery query) { return null; }
        };
        var ids = List.of("1");
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> provider.details("1"));
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> provider.storeItems(ids));
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> provider.storeTypes(ids));
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, provider::storeTagNames);
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> provider.storePrices(ids, "TR"));
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> provider.shortDescriptions(ids, "tr"));
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> provider.bulkDetails(ids));
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> provider.itemEvidence(ids));
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, provider::catalogDlcIds);
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> provider.relationEvidence(ids));
        assertCode(ProviderException.PROVIDER_CAPABILITY_UNAVAILABLE, () -> provider.achievements("1"));
        assertFalse(provider.achievementsEnabled());
        assertFalse(provider.storePricesEnabled());
        assertTrue(provider.backgroundWorkAllowed());
    }

    @Test void aDetailSourceThatOnlyDeclaresItsNameRejectsBulkOperations() {
        GameDetailSource source = new GameDetailSource() {
            @Override public String source() { return "TEST"; }
            @Override public GameProvider.Details details(String steamAppId) { return null; }
        };
        var ids = List.of("1");
        assertFalse(source.reportsItemType());
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> source.itemEvidence(ids));
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> source.bulkDetails(ids));
        assertCode(ProviderException.UNSUPPORTED_CAPABILITY, () -> source.relationEvidence(ids));
    }
}
