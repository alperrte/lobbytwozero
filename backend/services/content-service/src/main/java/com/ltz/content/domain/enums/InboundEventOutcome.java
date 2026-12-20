package com.ltz.content.domain.enums;

/**
 * Servisler arası bir olayın işlenme sonucu ({@code InboundEventResult.outcome} olarak JSON'a adıyla yazılır). Üç değer de
 * başarı yanıtıdır; üretici servis hiçbirinde olayı yeniden göndermez.
 */
public enum InboundEventOutcome {

	/** Olay işlendi: içerik değiştiyse etki uygulandı; içerik yok ya da durum zaten uygunsa etkisiz geçti. */
	PROCESSED,

	/** Olay daha önce işlenmişti (inbox kaydı var); hiçbir şey yapılmadı. */
	DUPLICATE,

	/** Bu servisin ilgilenmediği olay türü; üretici yeniden denemesin diye başarı döner. */
	IGNORED
}
