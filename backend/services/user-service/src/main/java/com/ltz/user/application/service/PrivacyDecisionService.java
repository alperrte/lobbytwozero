package com.ltz.user.application.service;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.user.domain.entity.PrivacySettings;
import com.ltz.user.domain.entity.UserConsents;
import com.ltz.user.domain.entity.UserProfile;
import com.ltz.user.domain.enums.DecisionField;
import com.ltz.user.domain.enums.PrivacyField;
import com.ltz.user.domain.enums.ViewerRelation;
import com.ltz.user.domain.enums.Visibility;
import com.ltz.user.infrastructure.config.SocialProperties;
import com.ltz.user.infrastructure.persistence.repository.PrivacySettingsRepository;
import com.ltz.user.infrastructure.persistence.repository.SocialProjectionRepository;
import com.ltz.user.infrastructure.persistence.repository.UserConsentsRepository;
import com.ltz.user.infrastructure.persistence.repository.UserProfileRepository;

import lombok.RequiredArgsConstructor;

/**
 * Diğer servislerin gizlilik kararı (Social SOC-12, Hardware HW-08, Library LIB-11). Tüm sahipler için en çok dört sorgu
 * (N+1 yok). Karar fail-closed'dır:
 * <ul>
 *   <li>Sahip izleyiciyse her zaman izin.</li>
 *   <li>Social yansıması güvenilir ilan edilmemişse ({@link SocialProperties#projectionEnabled()} {@code false}) engel ve
 *       arkadaşlık bilinmez; sahibi olmayan izleyiciye <b>hiç</b> izin verilmez (Hardware sözleşmesi: bilinmeyen karar
 *       reddedilir). {@code setting} yine döner; engel/arkadaşlığı kendisi bilen Social yalnız onu kullanır.</li>
 *   <li>Yasaklı/devre dışı/silinmekte olan hesap için ayar {@code PRIVATE} sayılır. Profili olmayan sahip için ayar
 *       varsayılandır ama sahibi olmayan izleyiciye <b>izin verilmez</b> (var olmayan kullanıcı gizli kullanıcıdan
 *       ayırt edilemez).</li>
 *   <li>{@link DecisionField#RECOMMENDATION}: profil ayarına değil, sahibin açık rızasına bağlıdır; ayrıntı
 *       {@link #recommendation}.</li>
 *   <li>{@link DecisionField#REVIEW_AUTHOR}: içerik herkese açıktır ({@code setting=PUBLIC}); profil ayarı ve misafir
 *       erişimi uygulanmaz, yalnız hesap durumu ile çift yönlü engel belirler. Yansıma güvenilir değilse yazar dışında
 *       kimseye izin verilmez.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class PrivacyDecisionService {

    private final UserProfileRepository profiles;
    private final PrivacySettingsRepository settings;
    private final SocialProjectionRepository social;
    private final SocialProperties socialProperties;
    private final UserConsentsRepository consents;

    /** Tek sahip için verilen karar. */
    public record Decision(UUID ownerId, Visibility setting, boolean allowed, boolean friends) {
    }

    /** Verilen sahiplerin her biri için izleyicinin istenen alanı görüp göremeyeceğine karar verir. */
    @Transactional(readOnly = true)
    public List<Decision> decide(Optional<UUID> viewer, DecisionField field, List<UUID> owners) {
        Set<UUID> ids = new LinkedHashSet<>(owners);
        Map<UUID, UserProfile> found = profiles.findAllById(ids).stream()
                .collect(Collectors.toMap(UserProfile::getUserId, Function.identity()));
        Map<UUID, PrivacySettings> stored = settings.findByUserIdIn(ids).stream()
                .collect(Collectors.toMap(PrivacySettings::getUserId, Function.identity()));
        if (field == DecisionField.RECOMMENDATION) {
            return recommendation(viewer, ids, found);
        }
        boolean trusted = socialProperties.projectionEnabled();
        Set<UUID> friends = trusted && viewer.isPresent()
                ? new HashSet<>(social.friendsAmong(viewer.get(), ids)) : Set.of();
        Set<UUID> blocked = trusted && viewer.isPresent()
                ? new HashSet<>(social.blockedAmong(viewer.get(), ids)) : Set.of();

        return ids.stream().map(owner -> {
            UserProfile profile = found.get(owner);
            // Hiç ayar kaydetmemiş kullanıcı için varsayılanlar geçerlidir.
            PrivacySettings privacy = stored.getOrDefault(owner, PrivacySettings.defaults(owner));
            boolean visibleAccount = profile == null || profile.isPubliclyVisible();
            Optional<PrivacyField> section = field.profileField();
            Visibility setting = !visibleAccount ? Visibility.PRIVATE
                    : section.map(privacy::visibilityOf).orElse(Visibility.PUBLIC);
            boolean isFriend = friends.contains(owner);
            ViewerRelation relation = relation(viewer, owner, isFriend);
            // Sahip hep görür; diğerleri için veri güvenilir, hesap görünür, engelsiz ve kurala uygun olmalı.
            boolean allowed = relation == ViewerRelation.OWNER
                    || (trusted && profile != null && visibleAccount && !blocked.contains(owner)
                        && (section.isEmpty()
                            || PrivacyRules.allows(relation, setting, privacy.getGuestAccess())));
            return new Decision(owner, setting, allowed, isFriend);
        }).toList();
    }

    /**
     * Öneri amacı: izin yalnız sahibin kendi verisi için, açık rızası varsa ve hesabı görünürse verilir. Sahiplik
     * kısayolu uygulanmaz (rıza yoksa sahip için de {@code false}); başka izleyici ve misafir her zaman reddedilir.
     * Social yansımasına bağlı değildir (arkadaşlık/engel bu amaçta kullanılmaz). Profili olmayan sahip reddedilir.
     */
    private List<Decision> recommendation(Optional<UUID> viewer, Set<UUID> ids, Map<UUID, UserProfile> found) {
        Set<UUID> granted = consents.findByUserIdIn(ids).stream()
                .filter(UserConsents::isRecommendationGranted)
                .map(UserConsents::getUserId)
                .collect(Collectors.toSet());
        return ids.stream().map(owner -> {
            UserProfile profile = found.get(owner);
            boolean allowed = viewer.filter(owner::equals).isPresent()
                    && profile != null && profile.isPubliclyVisible()
                    && granted.contains(owner);
            return new Decision(owner, allowed ? Visibility.PUBLIC : Visibility.PRIVATE, allowed, false);
        }).toList();
    }

    /** İzleyicinin sahiple ilişkisini (misafir, sahip, arkadaş, üye) belirler. */
    private static ViewerRelation relation(Optional<UUID> viewer, UUID owner, boolean friend) {
        if (viewer.isEmpty()) {
            return ViewerRelation.GUEST;
        }
        if (viewer.get().equals(owner)) {
            return ViewerRelation.OWNER;
        }
        return friend ? ViewerRelation.FRIEND : ViewerRelation.MEMBER;
    }
}
