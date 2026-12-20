-- HW-13/HW-14: inceleme ve kampanya gönderisi raporlarının yönetim paneline, moderasyon bildirimlerinin
-- Notification'a teslimi. Mevcut migration'lar değiştirilmez; hiçbir satır SENT işaretlenmez.

ALTER TABLE outbox_events DROP CONSTRAINT ck_outbox_events_aggregate;
ALTER TABLE outbox_events ADD CONSTRAINT ck_outbox_events_aggregate
    CHECK (aggregate_type IN ('HARDWARE_REVIEW','DEAL_POST'));
ALTER TABLE outbox_events DROP CONSTRAINT ck_outbox_events_type;
ALTER TABLE outbox_events ADD CONSTRAINT ck_outbox_events_type
    CHECK (event_type IN ('ContentReported','HardwareReviewModerated','ContentRemoved','ModerationDecisionApplied'));
ALTER TABLE outbox_events DROP CONSTRAINT ck_outbox_events_status;
ALTER TABLE outbox_events ADD CONSTRAINT ck_outbox_events_status
    CHECK (status IN ('PENDING','SENT','FAILED','UNROUTED'));
-- HardwareReviewModerated için alıcı yoktur; teslim edilmemiş satırlar kuyruktan çıkarılır.
UPDATE outbox_events SET status='UNROUTED', next_attempt_at=NULL
    WHERE event_type='HardwareReviewModerated' AND status IN ('PENDING','FAILED');

ALTER TABLE hardware_review_reports ADD COLUMN status varchar(16) NOT NULL DEFAULT 'PENDING';
ALTER TABLE hardware_review_reports ADD COLUMN resolved_at timestamptz;
ALTER TABLE hardware_review_reports ADD CONSTRAINT ck_hardware_review_reports_status
    CHECK (status IN ('PENDING','RESOLVED','DISMISSED'));
CREATE INDEX ix_hardware_review_reports_review_status ON hardware_review_reports(review_id, status);
-- Daha önce gizlenmiş incelemelerin raporları moderatörce sonuçlandırılmıştır; yeniden vaka açılmaz.
UPDATE hardware_review_reports r SET status='RESOLVED', resolved_at=now()
    FROM hardware_reviews v WHERE v.id=r.review_id AND v.status='HIDDEN';
UPDATE outbox_events o SET status='UNROUTED', next_attempt_at=NULL
    FROM hardware_review_reports r
    WHERE r.outbox_event_id=o.id AND r.status<>'PENDING' AND o.status IN ('PENDING','FAILED');

-- Gönderi raporunun yönetim kuyruğuna alındığı an; NULL yalnız bu migration'dan önceki raporlarda kalır.
-- Outbox satırı hesap silmede kaldırılsa da açılış aktarımı raporu yeniden üretmez.
ALTER TABLE hardware_deal_reports ADD COLUMN queued_at timestamptz;

CREATE TABLE hardware_inbox_events (
    event_id uuid CONSTRAINT pk_hardware_inbox_events PRIMARY KEY,
    event_type varchar(128) NOT NULL,
    producer varchar(64) NOT NULL,
    processed_at timestamptz NOT NULL
);

ALTER TABLE hardware_review_audit DROP CONSTRAINT ck_hardware_review_audit_action;
ALTER TABLE hardware_review_audit ADD CONSTRAINT ck_hardware_review_audit_action CHECK (action IN
    ('CREATE_REVIEW','UPDATE_REVIEW','DELETE_REVIEW','REPORT_REVIEW','HIDE_REVIEW','RESTORE_REVIEW',
     'DISMISS_REPORTS'));
ALTER TABLE hardware_deal_audit DROP CONSTRAINT ck_hardware_deal_audit_action;
ALTER TABLE hardware_deal_audit ADD CONSTRAINT ck_hardware_deal_audit_action CHECK (action IN
    ('CREATE_POST','UPDATE_POST','DELETE_POST','CREATE_COMMENT','DELETE_COMMENT',
     'VOTE_POST','UNVOTE_POST','REPORT_POST','REPORT_COMMENT','PUT_POST_IMAGE','DELETE_POST_IMAGE',
     'MODERATE_HIDE_POST','MODERATE_RESTORE_POST','MODERATE_DISMISS_REPORTS'));

-- Yeni olay yükleri raporlayan ve içerik sahibi kimliği taşır; hesap silme bunları da kaldırır.
CREATE INDEX ix_outbox_events_reporter ON outbox_events((payload->'payload'->>'reporterId'));
CREATE INDEX ix_outbox_events_target_author ON outbox_events((payload->'payload'->>'targetAuthorId'));

CREATE OR REPLACE FUNCTION erase_hardware_account(account_id uuid) RETURNS boolean LANGUAGE plpgsql AS $$
DECLARE
    review_ids uuid[];
    profile_ids uuid[];
BEGIN
    -- Bound parent cascades (at most 200 components + 500 receipts per profile at the application boundary).
    SELECT ARRAY(SELECT id FROM hardware_profiles WHERE user_id=account_id ORDER BY id LIMIT 20) INTO profile_ids;
    -- Cross-user report/moderation also locks target reviews, before touching their children.
    SELECT ARRAY(SELECT id FROM hardware_reviews WHERE user_id=account_id ORDER BY id LIMIT 20 FOR UPDATE) INTO review_ids;
    PERFORM set_config('ltz.hardware.erasure_account',account_id::text,true);
    DELETE FROM hardware_catalog_audit WHERE id IN (
        SELECT id FROM hardware_catalog_audit WHERE actor_id=account_id ORDER BY id LIMIT 1000);
    DELETE FROM hardware_review_audit WHERE id IN (
        SELECT id FROM hardware_review_audit WHERE actor_id=account_id OR target_id=ANY(review_ids) ORDER BY id LIMIT 1000);
    DELETE FROM outbox_events WHERE id IN (
        SELECT id FROM outbox_events WHERE aggregate_id=ANY(review_ids)
            OR id IN (SELECT outbox_event_id FROM hardware_review_reports WHERE reporter_id=account_id)
            OR payload->'payload'->>'ownerId'=account_id::text
            OR payload->'payload'->>'reporterId'=account_id::text
            OR payload->'payload'->>'targetAuthorId'=account_id::text ORDER BY id LIMIT 1000);
    -- Keep the report link until its event is removed; ON DELETE SET NULL marks processed links.
    DELETE FROM hardware_review_reports WHERE id IN (
        SELECT id FROM hardware_review_reports WHERE (reporter_id=account_id OR review_id=ANY(review_ids))
            AND outbox_event_id IS NULL ORDER BY id LIMIT 1000);
    -- Do not orphan audit/outbox references or acknowledge a parent with unfinished children.
    DELETE FROM hardware_reviews r WHERE id=ANY(review_ids)
        AND NOT EXISTS(SELECT 1 FROM hardware_review_reports x WHERE x.review_id=r.id)
        AND NOT EXISTS(SELECT 1 FROM hardware_review_audit x WHERE x.target_id=r.id)
        AND NOT EXISTS(SELECT 1 FROM outbox_events x WHERE x.aggregate_id=r.id);
    DELETE FROM hardware_write_limits WHERE bucket_key IN ('actor:'||account_id, 'moderator:'||account_id,
        'sync-user:'||account_id, 'sync-apply-user:'||account_id)
        OR bucket_key LIKE 'sync-device:'||account_id||':%'
        OR bucket_key IN (SELECT 'sync-apply-device:'||c.device_id FROM hardware_sync_consents c WHERE c.profile_id=ANY(profile_ids));
    -- Cascades remove components, field/category privacy, consent and cached sync receipts.
    DELETE FROM hardware_profiles WHERE id=ANY(profile_ids);
    PERFORM set_config('ltz.hardware.erasure_account','',true);
    RETURN NOT (
        EXISTS(SELECT 1 FROM hardware_profiles WHERE user_id=account_id)
        OR EXISTS(SELECT 1 FROM hardware_reviews WHERE user_id=account_id)
        OR EXISTS(SELECT 1 FROM hardware_review_reports WHERE reporter_id=account_id)
        OR EXISTS(SELECT 1 FROM hardware_catalog_audit WHERE actor_id=account_id)
        OR EXISTS(SELECT 1 FROM hardware_review_audit WHERE actor_id=account_id)
        OR EXISTS(SELECT 1 FROM outbox_events WHERE payload->'payload'->>'ownerId'=account_id::text
            OR payload->'payload'->>'reporterId'=account_id::text
            OR payload->'payload'->>'targetAuthorId'=account_id::text));
END;
$$;
