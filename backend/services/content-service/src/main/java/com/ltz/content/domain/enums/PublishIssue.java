package com.ltz.content.domain.enums;

/**
 * Bir çevirinin yayın için neden yetersiz olduğunu anlatan eksik kodu (CONT-18). {@code ContentPublishRules} üretir;
 * yanıtta {@code <dil>:<kod>} biçiminde ({@code tr:BODY_TOO_SHORT}) {@code issues} listesine yazılır, böylece istemci
 * hangi dilde hangi alanın eksik olduğunu gösterebilir.
 */
public enum PublishIssue {

	/** Başlık, baştaki ve sondaki boşluklar atıldıktan sonra asgari uzunluktan kısa. */
	TITLE_TOO_SHORT,

	/** Gövde asgari uzunluktan kısa ve içerikte görsel de yok (görselli içerikte gövde uzunluğu aranmaz). */
	BODY_TOO_SHORT
}
