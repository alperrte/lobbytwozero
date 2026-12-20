package com.ltz.content.domain.enums;

/** Moderatör kararı (CONT-10): yayından kaldırma ve (yanlış kararda) geri alma. */
public enum ModerationActionType {

	/** Yayımlanmış içeriği yayından kaldırır ({@code REMOVED}) ve öne çıkarmayı sona erdirir. */
	REMOVE,

	/** Kaldırılmış içeriği yayına geri alır; yayın zamanı değişmez, öne çıkarma geri gelmez. */
	RESTORE
}
