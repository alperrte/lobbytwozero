package com.ltz.recommendation.application.port;

import com.ltz.recommendation.application.port.PersonalizationSource.Actor;
import java.util.Set;
import java.util.UUID;

/**
 * Social Service'in izleyiciye açık ilişki listeleri (SOC-05/06/11), izleyicinin kendi kullanıcı token'ıyla okunur.
 * Social bu verinin tek sahibidir; Recommendation saklamaz. Liste tam okunamazsa sonuç eksik kabul edilmez, kaynak
 * hatası döner (fail-closed): eksik engel listesiyle öneri üretmek engellenen kişiyi gösterebilir.
 */
public interface SocialRelationSource {
    /** İzleyicinin engellediği kullanıcılar. İzleyiciyi engelleyenler bu sözleşmede yoktur (Social sızdırmaz). */
    Set<UUID> blockedByViewer(Actor actor);

    /** Bekleyen arkadaşlık isteğinin karşı tarafları: izleyiciye istek gönderenler ve izleyicinin istek gönderdikleri. */
    Set<UUID> pendingRequestPeers(Actor actor);
}
