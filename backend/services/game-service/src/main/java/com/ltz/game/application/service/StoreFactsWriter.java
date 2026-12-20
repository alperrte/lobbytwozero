package com.ltz.game.application.service;

import com.ltz.game.application.port.GameProvider;
import com.ltz.game.domain.entity.Game;
import com.ltz.game.domain.entity.GameLanguageSupport;
import com.ltz.game.domain.enums.MetadataDataState;
import com.ltz.game.domain.enums.OverridableField;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.stereotype.Component;

/**
 * Steam mağaza verisini (kapak, geliştirici, yayıncı, dil desteği) oyuna yazar. Yalnız BOŞ alanlar doldurulur; manuel kilitli alan ve
 * mevcut doluluk ezilmez (kapak için bkz. {@link GameCoverWriter}). Yazılan her alanın kaynağı provenance'a kaydedilir.
 */
@Component
class StoreFactsWriter {
    private final MetadataProvenanceService provenance;

    StoreFactsWriter(MetadataProvenanceService provenance) { this.provenance = provenance; }

    /** Tek mağaza öğesinin oyuna yazılabilen bölümü. */
    record Facts(String source, String headerImageUrl, Collection<String> developers, Collection<String> publishers,
            List<GameProvider.LanguageSupport> languages) { }

    /** @return en az bir alan yazıldıysa true */
    boolean apply(Game game, Facts facts, Set<OverridableField> locked) {
        boolean cover = GameCoverWriter.apply(game, facts.headerImageUrl(), facts.source());
        if (cover) recordAvailable(game, "COVER_URL", facts);
        boolean developers = !locked.contains(OverridableField.DEVELOPERS) && fillEmpty(game.getDevelopers(), facts.developers());
        if (developers) recordAvailable(game, "DEVELOPERS", facts);
        boolean publishers = !locked.contains(OverridableField.PUBLISHERS) && fillEmpty(game.getPublishers(), facts.publishers());
        if (publishers) recordAvailable(game, "PUBLISHERS", facts);
        boolean languages = !locked.contains(OverridableField.LOCALIZATION) && fillLanguages(game, facts);
        return cover || developers || publishers || languages;
    }

    private static boolean fillEmpty(Collection<String> target, Collection<String> values) {
        return target.isEmpty() && target.addAll(values);
    }

    private boolean fillLanguages(Game game, Facts facts) {
        if (game.getLanguageDataState() == MetadataDataState.AVAILABLE || facts.languages().isEmpty()) return false;
        Set<GameLanguageSupport> supports = new HashSet<>();
        Set<String> codes = new TreeSet<>();
        for (GameProvider.LanguageSupport language : facts.languages()) {
            var value = new GameLanguageSupport();
            value.setLanguageCode(language.languageCode());
            value.setInterfaceSupport(language.interfaceSupport());
            value.setAudioSupport(language.audioSupport());
            value.setSubtitleSupport(language.subtitleSupport());
            supports.add(value);
            codes.add(language.languageCode());
        }
        game.getLanguageSupport().clear();
        game.getLanguageSupport().addAll(supports);
        game.setLanguageDataState(MetadataDataState.AVAILABLE);
        recordAvailable(game, "LOCALIZATION", facts);
        if (fillEmpty(game.getLanguages(), codes)) recordAvailable(game, "LANGUAGES", facts);
        return true;
    }

    private void recordAvailable(Game game, String field, Facts facts) {
        provenance.recordObservation(game, field, facts.source(), MetadataDataState.AVAILABLE, false);
    }
}
