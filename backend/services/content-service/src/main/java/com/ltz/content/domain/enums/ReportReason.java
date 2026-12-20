package com.ltz.content.domain.enums;

/** Haber ve haber yorumu raporunun sabit gerekçesi (Community rapor gerekçeleriyle aynı liste; V200 CHECK). */
public enum ReportReason {
	/** İstenmeyen ya da tekrarlayan reklam/içerik. */
	SPAM,

	/** Kişiye yönelik taciz. */
	HARASSMENT,

	/** Nefret söylemi. */
	HATE_SPEECH,

	/** Cinsel içerik. */
	SEXUAL_CONTENT,

	/** Şiddet içeren içerik. */
	VIOLENCE,

	/** Yasa dışı içerik. */
	ILLEGAL_CONTENT,

	/** Yanıltıcı ya da yanlış bilgi. */
	MISINFORMATION,

	/** Yukarıdakilere uymayan diğer gerekçe. */
	OTHER
}
