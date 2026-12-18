package com.ltz.community.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.community.domain.entity.Report;
import com.ltz.community.domain.enums.ReportReason;
import com.ltz.community.domain.enums.ReportStatus;
import com.ltz.community.domain.enums.ReportTarget;

public interface ReportRepository extends JpaRepository<Report, UUID> {

	boolean existsByTargetTypeAndTargetIdAndReporterId(ReportTarget targetType, UUID targetId, UUID reporterId);

	long countByReporterIdAndCreatedAtAfter(UUID reporterId, Instant after);

	List<Report> findByTargetTypeAndTargetIdAndStatus(ReportTarget targetType, UUID targetId, ReportStatus status);

	boolean existsByTargetTypeAndTargetIdAndStatus(ReportTarget targetType, UUID targetId, ReportStatus status);

	/** İçeriğin raporları, yeniden eskiye (moderatör görünümü; en çok 100 kayıt). */
	List<Report> findTop100ByTargetTypeAndTargetIdOrderByCreatedAtDesc(ReportTarget targetType, UUID targetId);

	/** Verilen durumdaki raporların içerik bazında grupları; en son raporlanan önce (moderasyon kuyruğu). */
	@Query("""
			select r.targetType as targetType, r.targetId as targetId, count(r) as reportCount,
			       min(r.createdAt) as firstReportedAt, max(r.createdAt) as lastReportedAt
			from Report r
			where r.status = :status and r.targetType in :targetTypes
			group by r.targetType, r.targetId
			order by max(r.createdAt) desc, r.targetId desc
			""")
	Slice<ReportGroup> findGroups(@Param("status") ReportStatus status,
			@Param("targetTypes") Collection<ReportTarget> targetTypes, Pageable pageable);

	/** Verilen içeriklerin verilen durumdaki raporlarının neden dağılımı (sayfa başına tek sorgu). */
	@Query("""
			select r.targetId as targetId, r.reason as reason, count(r) as total
			from Report r
			where r.status = :status and r.targetId in :targetIds
			group by r.targetId, r.reason
			""")
	List<ReasonCount> countReasons(@Param("status") ReportStatus status, @Param("targetIds") Collection<UUID> targetIds);

	interface ReportGroup {
		ReportTarget getTargetType();

		UUID getTargetId();

		long getReportCount();

		Instant getFirstReportedAt();

		Instant getLastReportedAt();
	}

	interface ReasonCount {
		UUID getTargetId();

		ReportReason getReason();

		long getTotal();
	}
}
