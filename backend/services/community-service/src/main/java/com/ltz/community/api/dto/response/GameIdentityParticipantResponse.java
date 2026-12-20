package com.ltz.community.api.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.UUID;

/** Hazırlama, kesin karar ve durum yanıtı; yalnız oyun başına toplam referans sayısı döner (kişisel veri yok). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GameIdentityParticipantResponse(int contractVersion, UUID operationId, String participant, String state,
		List<Reference> references, String kind, UUID sourceGameId, UUID targetGameId, Integer decisionVersion) {
	/** Bir oyun için bu servisteki kalıcı iş ilişkisi sayısı. */
	public record Reference(UUID gameId, long count) { }
}
