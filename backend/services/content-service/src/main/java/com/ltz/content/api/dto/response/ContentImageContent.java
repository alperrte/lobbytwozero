package com.ltz.content.api.dto.response;

import java.util.Arrays;
import java.util.Objects;

/** Görsel içeriği; {@code mimeType} istemciden değil, sunucunun doğruladığı biçimden gelir. */
public record ContentImageContent(byte[] content, String mimeType) {

	/** Dizi alanı olduğu için varsayılan referans eşitliği yerine bayt içeriği karşılaştırılır. */
	@Override
	public boolean equals(Object other) {
		return other instanceof ContentImageContent(byte[] otherContent, String otherMimeType)
				&& Arrays.equals(content, otherContent)
				&& Objects.equals(mimeType, otherMimeType);
	}

	/** {@link #equals} ile tutarlı: bayt içeriği ve tür birlikte özetlenir. */
	@Override
	public int hashCode() {
		return 31 * Arrays.hashCode(content) + Objects.hashCode(mimeType);
	}

	/** Baytlar log'a yazılmasın diye yalnız tür ve boyut gösterilir. */
	@Override
	public String toString() {
		return "ContentImageContent[mimeType=" + mimeType + ", size=" + content.length + "]";
	}
}
