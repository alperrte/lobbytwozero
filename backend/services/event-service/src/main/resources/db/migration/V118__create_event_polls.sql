-- EVT-20: topluluk oylaması tabloları. Var olan tablolar ve veriler değiştirilmez.
-- Önceki migration'lar uygulanmış olduğundan değiştirilmez. Event aralığında V119–V120 ortak Admin/Notification
-- aşamasına bırakıldı.

-- POLL türündeki etkinliğin tek soruluk oylaması. Oylama süresi etkinliğin süresidir (ayrı kapanış alanı yoktur).
create table event_polls (
    id         uuid         not null,
    event_id   uuid         not null,
    question   varchar(200) not null,
    created_at timestamptz  not null,
    updated_at timestamptz  not null,
    version    bigint       not null default 0,
    constraint pk_event_polls primary key (id),
    constraint uq_event_polls_event unique (event_id),
    constraint fk_event_polls_event foreign key (event_id) references events (id) on delete cascade,
    constraint ck_event_polls_question check (char_length(btrim(question)) between 1 and 200)
);

create table event_poll_options (
    id       uuid         not null,
    poll_id  uuid         not null,
    position smallint     not null,
    label    varchar(100) not null,
    constraint pk_event_poll_options primary key (id),
    constraint uq_event_poll_options_position unique (poll_id, position),
    constraint uq_event_poll_options_poll unique (id, poll_id),
    constraint fk_event_poll_options_poll foreign key (poll_id) references event_polls (id) on delete cascade,
    constraint ck_event_poll_options_position check (position between 0 and 9),
    constraint ck_event_poll_options_label check (char_length(btrim(label)) between 1 and 100)
);

-- Kullanıcı başına tek oy; seçilen seçenek aynı oylamaya ait olmak zorundadır. user_id REF'tir.
create table event_poll_votes (
    poll_id    uuid        not null,
    user_id    uuid        not null,
    option_id  uuid        not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint pk_event_poll_votes primary key (poll_id, user_id),
    constraint fk_event_poll_votes_option foreign key (option_id, poll_id)
        references event_poll_options (id, poll_id) on delete cascade
);

create index ix_event_poll_votes_option on event_poll_votes (option_id);
create index ix_event_poll_votes_user on event_poll_votes (user_id);
