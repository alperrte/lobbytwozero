-- Kampanyalar: kullanıcı fırsat forumu (HW V2 §F). Katalog kampanyalarından (hardware_campaigns) bağımsızdır.
-- Yazar/oy veren/raporlayan UUID'leri başka servise ait mantıksal REF'tir; FK değildir.

CREATE TABLE hardware_deal_posts (
    id uuid CONSTRAINT pk_hardware_deal_posts PRIMARY KEY,
    author_id uuid NOT NULL,
    category varchar(24) NOT NULL,
    title varchar(160),
    body varchar(5000),
    source_name varchar(80),
    source_url varchar(2048),
    old_price numeric(12,2),
    new_price numeric(12,2),
    currency varchar(3),
    ends_at timestamptz,
    status varchar(16) NOT NULL DEFAULT 'VISIBLE',
    upvote_count integer NOT NULL DEFAULT 0,
    comment_count integer NOT NULL DEFAULT 0,
    popularity_score integer GENERATED ALWAYS AS (upvote_count * 2 + comment_count) STORED,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    deleted_at timestamptz,
    CONSTRAINT ck_hardware_deal_posts_category CHECK (category IN
        ('HARDWARE','SOFTWARE','GAMES','PHONES_TABLETS','CLOTHING','GROCERY','HOME','SERVICES','OTHER')),
    CONSTRAINT ck_hardware_deal_posts_status CHECK (status IN ('VISIBLE','HIDDEN','DELETED')),
    CONSTRAINT ck_hardware_deal_posts_currency CHECK (currency IS NULL OR currency IN ('TRY','USD','EUR','GBP')),
    CONSTRAINT ck_hardware_deal_posts_prices CHECK (
        (old_price IS NULL OR old_price >= 0) AND (new_price IS NULL OR new_price >= 0)
        AND ((old_price IS NULL AND new_price IS NULL) OR currency IS NOT NULL)),
    CONSTRAINT ck_hardware_deal_posts_url CHECK (source_url IS NULL OR source_url ~ '^https://[^[:space:]]+$'),
    CONSTRAINT ck_hardware_deal_posts_counts CHECK (upvote_count >= 0 AND comment_count >= 0),
    CONSTRAINT ck_hardware_deal_posts_version CHECK (version >= 0),
    CONSTRAINT ck_hardware_deal_posts_content CHECK (
        (status = 'DELETED' AND title IS NULL AND body IS NULL AND source_name IS NULL AND source_url IS NULL
            AND old_price IS NULL AND new_price IS NULL AND currency IS NULL AND ends_at IS NULL
            AND deleted_at IS NOT NULL)
        OR (status <> 'DELETED' AND title IS NOT NULL AND length(btrim(title)) BETWEEN 3 AND 160
            AND body IS NOT NULL AND length(btrim(body)) BETWEEN 10 AND 5000 AND deleted_at IS NULL))
);

CREATE INDEX ix_hardware_deal_posts_feed ON hardware_deal_posts(status, created_at DESC, id DESC);
CREATE INDEX ix_hardware_deal_posts_category ON hardware_deal_posts(status, category, created_at DESC, id DESC);
CREATE INDEX ix_hardware_deal_posts_popular ON hardware_deal_posts(status, popularity_score DESC, created_at DESC, id DESC);
CREATE INDEX ix_hardware_deal_posts_author ON hardware_deal_posts(author_id, created_at DESC, id DESC);

CREATE TABLE hardware_deal_comments (
    id uuid CONSTRAINT pk_hardware_deal_comments PRIMARY KEY,
    post_id uuid NOT NULL CONSTRAINT fk_hardware_deal_comments_post REFERENCES hardware_deal_posts(id),
    parent_id uuid CONSTRAINT fk_hardware_deal_comments_parent REFERENCES hardware_deal_comments(id),
    author_id uuid NOT NULL,
    body varchar(2000),
    status varchar(16) NOT NULL DEFAULT 'VISIBLE',
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    deleted_at timestamptz,
    CONSTRAINT ck_hardware_deal_comments_status CHECK (status IN ('VISIBLE','HIDDEN','DELETED')),
    CONSTRAINT ck_hardware_deal_comments_parent CHECK (parent_id IS NULL OR parent_id <> id),
    CONSTRAINT ck_hardware_deal_comments_version CHECK (version >= 0),
    CONSTRAINT ck_hardware_deal_comments_content CHECK (
        (status = 'DELETED' AND body IS NULL AND deleted_at IS NOT NULL)
        OR (status <> 'DELETED' AND body IS NOT NULL AND length(btrim(body)) BETWEEN 1 AND 2000 AND deleted_at IS NULL))
);

CREATE INDEX ix_hardware_deal_comments_post_root ON hardware_deal_comments(post_id, created_at, id) WHERE parent_id IS NULL;
CREATE INDEX ix_hardware_deal_comments_parent ON hardware_deal_comments(parent_id, created_at, id) WHERE parent_id IS NOT NULL;
CREATE INDEX ix_hardware_deal_comments_author ON hardware_deal_comments(author_id, created_at DESC, id DESC);

CREATE TABLE hardware_deal_votes (
    id uuid CONSTRAINT pk_hardware_deal_votes PRIMARY KEY,
    post_id uuid NOT NULL CONSTRAINT fk_hardware_deal_votes_post REFERENCES hardware_deal_posts(id),
    user_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT uq_hardware_deal_votes_post_user UNIQUE (post_id, user_id)
);

CREATE INDEX ix_hardware_deal_votes_user ON hardware_deal_votes(user_id, post_id);

CREATE TABLE hardware_deal_reports (
    id uuid CONSTRAINT pk_hardware_deal_reports PRIMARY KEY,
    post_id uuid NOT NULL CONSTRAINT fk_hardware_deal_reports_post REFERENCES hardware_deal_posts(id),
    comment_id uuid CONSTRAINT fk_hardware_deal_reports_comment REFERENCES hardware_deal_comments(id),
    reporter_id uuid NOT NULL,
    reason varchar(24) NOT NULL,
    details varchar(500),
    status varchar(16) NOT NULL DEFAULT 'PENDING',
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL,
    CONSTRAINT ck_hardware_deal_reports_reason CHECK (reason IN
        ('EXPIRED','WRONG_INFO','SPAM','SUSPICIOUS_LINK','INAPPROPRIATE','OTHER')),
    CONSTRAINT ck_hardware_deal_reports_status CHECK (status IN ('PENDING','REVIEWED','DISMISSED')),
    CONSTRAINT ck_hardware_deal_reports_details CHECK (details IS NULL OR length(btrim(details)) BETWEEN 1 AND 500),
    CONSTRAINT ck_hardware_deal_reports_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_hardware_deal_reports_post_reporter ON hardware_deal_reports(post_id, reporter_id)
    WHERE comment_id IS NULL;
CREATE UNIQUE INDEX uq_hardware_deal_reports_comment_reporter ON hardware_deal_reports(comment_id, reporter_id)
    WHERE comment_id IS NOT NULL;
CREATE INDEX ix_hardware_deal_reports_status_created ON hardware_deal_reports(status, created_at, id);

CREATE TABLE hardware_deal_audit (
    id uuid CONSTRAINT pk_hardware_deal_audit PRIMARY KEY,
    actor_id uuid NOT NULL,
    action varchar(32) NOT NULL,
    target_id uuid NOT NULL,
    reason varchar(500) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_hardware_deal_audit_action CHECK (action IN
        ('CREATE_POST','UPDATE_POST','DELETE_POST','CREATE_COMMENT','DELETE_COMMENT',
         'VOTE_POST','UNVOTE_POST','REPORT_POST','REPORT_COMMENT')),
    CONSTRAINT ck_hardware_deal_audit_reason CHECK (length(btrim(reason)) BETWEEN 1 AND 500)
);

CREATE INDEX ix_hardware_deal_audit_target_created ON hardware_deal_audit(target_id, created_at, id);

CREATE FUNCTION reject_hardware_deal_audit_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Deal audit is append-only' USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER hardware_deal_audit_immutable BEFORE UPDATE OR DELETE OR TRUNCATE
    ON hardware_deal_audit FOR EACH STATEMENT EXECUTE FUNCTION reject_hardware_deal_audit_change();
