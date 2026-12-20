package com.ltz.content.infrastructure.persistence.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ltz.content.domain.entity.ContentCategory;

/** Sabit kategori sözlüğü (kod, ad, sıra). Okunur; içerik yazılırken gelen kodlar buradan çözülür. */
public interface ContentCategoryRepository extends JpaRepository<ContentCategory, UUID> {

	/** Kategori listesi ucu için tüm kategoriler, gösterim sırasına göre. */
	List<ContentCategory> findAllByOrderBySortOrderAsc();

	/** İstekteki kategori kodlarını kayıtlara çözer; tanınmayan kod sonuçta yoktur (çağıran sayıyı karşılaştırıp reddeder). */
	List<ContentCategory> findByCodeIn(Collection<String> codes);
}
