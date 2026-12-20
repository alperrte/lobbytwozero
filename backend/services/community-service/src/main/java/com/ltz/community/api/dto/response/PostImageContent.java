package com.ltz.community.api.dto.response;

import java.util.Arrays;
import java.util.Objects;

/** Görsel içeriği; {@code mimeType} istemciden değil, sunucunun doğruladığı biçimden gelir. */
public record PostImageContent(byte[] content, String mimeType) {

	/** Dizi alanı olduğundan referans yerine bayt içeriğinin eşitliğine bakar. */
	@Override
	public boolean equals(Object other) {
		return other instanceof PostImageContent(byte[] otherContent, String otherMimeType)
				&& Arrays.equals(content, otherContent)
				&& Objects.equals(mimeType, otherMimeType);
	}

	/** {@link #equals} ile tutarlı olarak bayt içeriğinden hesaplanır. */
	@Override
	public int hashCode() {
		return 31 * Arrays.hashCode(content) + Objects.hashCode(mimeType);
	}

	/** Log ve hata iletilerine görsel baytları sızmasın diye yalnız tür ve boyutu yazar. */
	@Override
	public String toString() {
		return "PostImageContent[mimeType=" + mimeType + ", size=" + content.length + "]";
	}
}
