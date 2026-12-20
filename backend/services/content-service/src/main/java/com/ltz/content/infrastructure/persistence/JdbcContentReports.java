package com.ltz.content.infrastructure.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.ltz.content.application.port.ContentReportPort;
import com.ltz.content.domain.enums.ModerationActionType;
import com.ltz.content.domain.enums.ModeratorRole;
import com.ltz.content.domain.enums.ReportStatus;
import com.ltz.content.domain.enums.ReportTargetType;

/**
 * {@link ContentReportPort} için sabit SQL'ler (kullanıcı girdisi yalnız bağlı parametredir): {@code content_reports} (haber ve
 * yorum raporları) ile {@code content_comment_moderation_actions} (yorum kararlarının değişmez kaydı) tablolarına erişir.
 * İşlemler çağıranın transaction'ında çalışır; rapor kotası ve mükerrer rapor kuralları bu sınıfın kilit ve kısıtlarıyla korunur.
 */
@Repository
public class JdbcContentReports implements ContentReportPort {

	private static final String ACCOUNT = "account";
	private static final String ERASED = "erased";

	private final JdbcClient jdbc;

	public JdbcContentReports(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Kişi bazlı transaction kapsamlı advisory kilit alır ({@code pg_advisory_xact_lock}); kilit transaction bitince kendiliğinden
	 * kalkar. Aynı kişinin eşzamanlı iki raporu "sayım, sonra ekleme" adımlarında iç içe geçip saatlik sınırı aşamaz. Anahtar,
	 * {@code "content-report:" + kişi kimliği} metninin 64 bitlik özetidir; farklı kişiler birbirini beklemez. Sorgu sonuç
	 * döndürdüğü için {@code query(..).list()} ile çalıştırılır, sonuç kullanılmaz.
	 */
	@Override
	public void lockReporter(UUID reporterId) {
		jdbc.sql("select pg_advisory_xact_lock(hashtextextended('content-report:' || cast(:reporter as text), 0))")
				.param("reporter", reporterId)
				.query((rs, rowNum) -> 1)
				.list();
	}

	/** Saatlik rapor kotası için kişinin son raporlarını sayar ({@code ix_content_reports_reporter_created} indeksi kullanılır). */
	@Override
	public int countSince(UUID reporterId, Instant since) {
		Integer count = jdbc.sql("select count(*) from content_reports where reporter_id = :reporter and created_at > :since")
				.param("reporter", reporterId)
				.param("since", since.atOffset(ZoneOffset.UTC))
				.query(Integer.class)
				.single();
		return count == null ? 0 : count;
	}

	/**
	 * Raporu OPEN olarak ekler. {@code (reporter_id, target_type, target_id)} tekil kısıtı yüzünden aynı kişinin aynı hedefi
	 * ikinci kez raporlaması {@code on conflict do nothing} ile sessizce atlanır ve {@code false} döner; yarışta da tek satır kalır.
	 */
	@Override
	public boolean insert(NewReport report) {
		return jdbc.sql("""
				insert into content_reports (id, target_type, target_id, content_id, reporter_id, target_author_id, reason, detail,
				                             status, created_at, updated_at)
				values (:id, :targetType, :targetId, :contentId, :reporter, :author, :reason, :detail, 'OPEN', :now, :now)
				on conflict (reporter_id, target_type, target_id) do nothing
				""")
				.param("id", report.id())
				.param("targetType", report.targetType().name())
				.param("targetId", report.targetId())
				.param("contentId", report.contentId())
				.param("reporter", report.reporterId())
				.param("author", report.targetAuthorId())
				.param("reason", report.reason().name())
				.param("detail", report.detail())
				.param("now", report.createdAt().atOffset(ZoneOffset.UTC))
				.update() == 1;
	}

	/** Hedefin yalnız hâlâ OPEN raporlarını kapatır (zaten karara bağlanmış raporlar değişmez); sürümü artırır. */
	@Override
	public int closeOpen(ReportTargetType targetType, UUID targetId, ReportStatus status, Instant now) {
		return jdbc.sql("""
				update content_reports set status = :status, updated_at = :now, version = version + 1
				where target_type = :targetType and target_id = :targetId and status = 'OPEN'
				""")
				.param("status", status.name())
				.param("now", now.atOffset(ZoneOffset.UTC))
				.param("targetType", targetType.name())
				.param("targetId", targetId)
				.update();
	}

	/**
	 * Yorum moderasyon kararını değişmez kayıt olarak ekler (güncelleme/silme yolu yoktur); {@code event_id} kararı getiren olayın
	 * kimliğidir (olaysız karar için null).
	 */
	@Override
	public void recordCommentDecision(UUID commentId, UUID contentId, ModerationActionType action, UUID actorId,
			ModeratorRole role, String reason, UUID eventId, Instant now) {
		jdbc.sql("""
				insert into content_comment_moderation_actions (id, comment_id, content_id, action, actor_id, actor_role, reason,
				                                                event_id, created_at)
				values (:id, :comment, :content, :action, :actor, :role, :reason, :event, :now)
				""")
				.param("id", UUID.randomUUID())
				.param("comment", commentId)
				.param("content", contentId)
				.param("action", action.name())
				.param("actor", actorId)
				.param("role", role.name())
				.param("reason", reason)
				.param("event", eventId)
				.param("now", now.atOffset(ZoneOffset.UTC))
				.update();
	}

	/**
	 * Hesap silme: kişinin yaptığı raporlar tamamen silinir; başkasına ait raporlarda yalnız kişinin hedef yazarlığı ve yorum
	 * kararlarındaki karar verici kimliği {@code erasedAccount} ile değiştirilir (kayıt ve karar içeriği korunur).
	 */
	@Override
	public void eraseAccount(UUID accountId, UUID erasedAccount) {
		jdbc.sql("delete from content_reports where reporter_id = :account").param(ACCOUNT, accountId).update();
		jdbc.sql("update content_reports set target_author_id = :erased where target_author_id = :account")
				.param(ACCOUNT, accountId).param(ERASED, erasedAccount).update();
		jdbc.sql("update content_comment_moderation_actions set actor_id = :erased where actor_id = :account")
				.param(ACCOUNT, accountId).param(ERASED, erasedAccount).update();
	}
}
