package com.ltz.community.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ltz.community.domain.entity.Report;
import com.ltz.community.domain.enums.ReportStatus;
import com.ltz.community.domain.enums.ReportTarget;

/** Rapor erişimi: mükerrer ve kota denetimi için sayım/varlık sorguları ile moderatör görünümü sorguları. */
public interface ReportRepository extends JpaRepository<Report, UUID> {

	/** Kullanıcı bu içeriği daha önce raporlamış mı (mükerrer rapor ön denetimi). */
	boolean existsByTargetTypeAndTargetIdAndReporterId(ReportTarget targetType, UUID targetId, UUID reporterId);

	/** Kullanıcının {@code after} sonrasındaki rapor sayısı (saatlik rapor kotası). */
	long countByReporterIdAndCreatedAtAfter(UUID reporterId, Instant after);

	/** İçeriğin verilen durumdaki raporları (moderasyon kararında açık raporları kapatmak için). */
	List<Report> findByTargetTypeAndTargetIdAndStatus(ReportTarget targetType, UUID targetId, ReportStatus status);

	/** İçeriğin raporları, yeniden eskiye (moderatör görünümü; en çok 100 kayıt). */
	List<Report> findTop100ByTargetTypeAndTargetIdOrderByCreatedAtDesc(ReportTarget targetType, UUID targetId);
}
