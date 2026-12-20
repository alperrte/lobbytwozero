package com.ltz.community.application.port;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import com.ltz.community.domain.enums.PostSort;
import com.ltz.community.domain.exception.InvalidPostQueryException;

/**
 * Akışın sıralaması: öncelik sırasıyla ölçütler. İlk ölçüt ana sıralamadır, sonrakiler yalnız eşitlikte devreye girer.
 * Her sıralamada tam olarak bir zaman yönü bulunur: istekte yoksa sona {@code NEWEST} eklenir. En son anahtar kimliktir
 * (zaman yönüyle aynı yönde), böylece eşit değerlerde de sıra kararlıdır ve keyset sayfalama boşluksuz ilerler.
 *
 * <p>Geçersiz istekler 400'dür: aynı ölçütün tekrarı ve birbiriyle çelişen {@code NEWEST} + {@code OLDEST}.
 */
public record FeedOrder(List<PostSort> keys) {

	/** İstekte en çok bu kadar ölçüt (zaman yönü dahil) olabilir. */
	public static final int MAX_CRITERIA = 4;

	/** Varsayılan sıralama: yalnız en yeni önce. */
	public static final FeedOrder NEWEST = new FeedOrder(List.of(PostSort.NEWEST));

	public FeedOrder {
		keys = List.copyOf(keys);
		if (keys.stream().filter(PostSort::isTimeDirection).count() != 1
				|| keys.stream().distinct().count() != keys.size()) {
			throw new IllegalArgumentException("A feed order needs exactly one time direction and unique keys.");
		}
	}

	/** İstekteki ölçütler (null/boş = en yeni). */
	public static FeedOrder of(List<PostSort> requested) {
		if (requested == null || requested.isEmpty()) {
			return NEWEST;
		}
		if (requested.size() > MAX_CRITERIA) {
			throw new InvalidPostQueryException("At most " + MAX_CRITERIA + " sort criteria are allowed.");
		}
		List<PostSort> keys = new ArrayList<>(requested.size() + 1);
		for (PostSort key : requested) {
			if (key == null || keys.contains(key)) {
				throw new InvalidPostQueryException("Each sort criterion may be given only once.");
			}
			keys.add(key);
		}
		if (keys.contains(PostSort.NEWEST) && keys.contains(PostSort.OLDEST)) {
			throw new InvalidPostQueryException("NEWEST and OLDEST cannot be combined.");
		}
		if (keys.stream().noneMatch(PostSort::isTimeDirection)) {
			keys.add(PostSort.NEWEST);
		}
		return new FeedOrder(keys);
	}

	/** Zaman yönü eskiden yeniye mi? Kimlik anahtarı da bu yönde sıralanır. */
	public boolean ascending() {
		return keys.contains(PostSort.OLDEST);
	}

	/** İmleçte saklanan, sıralamayı tek değerle ifade eden imza (ör. {@code MOST_LIKED,NEWEST}). */
	public String signature() {
		return keys.stream().map(Enum::name).collect(Collectors.joining(","));
	}
}
