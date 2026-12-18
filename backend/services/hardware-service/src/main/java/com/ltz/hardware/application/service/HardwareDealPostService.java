package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.CreateDealPostRequest;
import com.ltz.hardware.api.dto.request.UpdateDealPostRequest;
import com.ltz.hardware.api.dto.response.DealPostPageResponse;
import com.ltz.hardware.api.dto.response.DealPostResponse;
import com.ltz.hardware.api.dto.response.DealVoteResponse;
import com.ltz.hardware.application.mapper.HardwareDealMapper;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.HardwareDealPost;
import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealSort;
import com.ltz.hardware.domain.enums.DealVoteDirection;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.domain.exception.HardwareRateLimitException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealJdbcRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealPostRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealSearch;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kampanya forumu gönderileri ve oyları. Yazma işlemleri hız sınırına tabidir; günlük gönderi sınırı
 * {@code DAILY_POST_LIMIT}, aynı kullanıcının aktif aynı başlığı yinelemesi çakışmadır. Gönderiyi yalnız sahibi
 * günceller/siler (aksi 404); yazar kendi gönderisine oy veremez. Gizli gönderiyi yalnız yazarı görebilir.
 */
@Service
public class HardwareDealPostService {
    /** Kullanıcının {@link #DAILY_WINDOW} içinde açabileceği en fazla gönderi; aşılırsa hız sınırı hatası. */
    static final int DAILY_POST_LIMIT = 10;
    private static final Duration DAILY_WINDOW = Duration.ofDays(1);

    private final HardwareDealPostRepository posts;
    private final HardwareDealJdbcRepository jdbc;
    private final HardwareDealSearch search;
    private final HardwareDealMapper mapper;
    private final HardwareReviewWriteRepository writes;
    private final CurrentActor actor;

    public HardwareDealPostService(HardwareDealPostRepository posts, HardwareDealJdbcRepository jdbc,
            HardwareDealSearch search, HardwareDealMapper mapper, HardwareReviewWriteRepository writes,
            CurrentActor actor) {
        this.posts = posts;
        this.jdbc = jdbc;
        this.search = search;
        this.mapper = mapper;
        this.writes = writes;
        this.actor = actor;
    }

    /**
     * Gönderi açar: hız sınırı, son 24 saatteki gönderi sayısı ({@link #DAILY_POST_LIMIT}) ve aynı yazarın aktif aynı başlığı
     * (çakışma) denetlenir. Gönderi ve denetim kaydı tek işlemde yazılır.
     */
    @Transactional
    public DealPostResponse create(CreateDealPostRequest request, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        if (posts.countByAuthorIdAndCreatedAtAfter(viewer, Instant.now().minus(DAILY_WINDOW)) >= DAILY_POST_LIMIT) {
            throw new HardwareRateLimitException();
        }
        if (posts.existsActiveTitle(viewer, request.title().strip())) throw new HardwareConflictException();
        var post = posts.saveAndFlush(new HardwareDealPost(viewer, details(request)));
        jdbc.audit(viewer, "CREATE_POST", post.getId(), "USER_DEAL_POST_CREATED");
        return mapper.toResponse(post, viewer, null, null);
    }

    /** Akışı kategori, arama ve sıralamaya göre sayfalar; oy ve görsel bilgisi sayfa için tek toplu sorguyla eklenir. */
    @Transactional(readOnly = true)
    public DealPostPageResponse list(DealSort sort, DealCategory category, String query, int page, int size) {
        var viewer = actor.requireUserId();
        var result = posts.findAll(search.feed(category, query, sort, Instant.now()),
                PageRequest.of(page, size, search.order(sort)));
        var ids = result.map(HardwareDealPost::getId).getContent();
        var votes = jdbc.votesAmong(viewer, ids);
        var images = jdbc.imagesAmong(ids);
        var items = result.map(p -> mapper.toResponse(p, viewer, votes.get(p.getId()), images.get(p.getId()))).getContent();
        return new DealPostPageResponse(items, result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages());
    }

    /** Silinmiş gönderi 404'tür; gizli gönderiyi yalnız yazarı görür (başkası için varlığı sızmaz, yine 404). */
    @Transactional(readOnly = true)
    public DealPostResponse detail(UUID id) {
        var viewer = actor.requireUserId();
        var post = posts.findByIdAndStatusNot(id, DealContentStatus.DELETED).orElseThrow(HardwareNotFoundException::new);
        if (post.getStatus() != DealContentStatus.VISIBLE && !viewer.equals(post.getAuthorId())) {
            throw new HardwareNotFoundException();
        }
        return withViewerState(post, viewer);
    }

    /** Gönderiyi yalnız sahibi günceller ({@code findOwnedForUpdate}; aksi 404, IDOR yok). İstemci sürümü doğrulanır. */
    @Transactional
    public DealPostResponse update(UUID id, UpdateDealPostRequest request, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        var post = posts.findOwnedForUpdate(id, viewer).orElseThrow(HardwareNotFoundException::new);
        post.requireVersion(request.postVersion());
        post.update(details(request));
        posts.flush();
        jdbc.audit(viewer, "UPDATE_POST", id, "USER_DEAL_POST_UPDATED");
        return withViewerState(post, viewer);
    }

    /** Gönderiyi yalnız sahibi siler (mantıksal silme). Eki görsel aynı işlemde silinir, yetim bayt kalmaz. */
    @Transactional
    public void delete(UUID id, long version, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        var post = posts.findOwnedForUpdate(id, viewer).orElseThrow(HardwareNotFoundException::new);
        post.requireVersion(version);
        post.delete();
        posts.flush();
        jdbc.deleteImage(id);
        jdbc.audit(viewer, "DELETE_POST", id, "USER_DEAL_POST_DELETED");
    }

    /**
     * Oy verir veya değiştirir; aynı yönde tekrar oy değişiklik yapmaz. Gönderi satırı {@code lockPost} ile kilitlenir:
     * aynı gönderiye eşzamanlı oylar sıraya girer, böylece sayaçlar oy satırlarıyla tutarlı kalır. Yazar kendi gönderisine
     * oy veremez. Sayaç değişimi {@link #delta} ile hesaplanır.
     */
    @Transactional
    public DealVoteResponse vote(UUID id, DealVoteDirection direction, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        var post = visiblePost(id);
        if (viewer.equals(post.getAuthorId())) throw new IllegalArgumentException("Kendi gönderine oy verilemez");
        jdbc.lockPost(id);
        var previous = jdbc.votesAmong(viewer, Set.of(id)).get(id);
        if (previous != direction) {
            jdbc.saveVote(id, viewer, direction);
            jdbc.adjustVotes(id, delta(previous, direction, DealVoteDirection.UP), delta(previous, direction, DealVoteDirection.DOWN));
            jdbc.audit(viewer, "VOTE_POST", id, "USER_DEAL_VOTE_" + direction);
        }
        return voteResponse(id, direction);
    }

    /** Oyu geri alır; oy yoksa sessizce başarılıdır (idempotent). Kilit ve sayaç kuralı {@link #vote} ile aynıdır. */
    @Transactional
    public DealVoteResponse unvote(UUID id, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        visiblePost(id);
        jdbc.lockPost(id);
        var previous = jdbc.votesAmong(viewer, Set.of(id)).get(id);
        if (previous != null) {
            jdbc.removeVote(id, viewer);
            jdbc.adjustVotes(id, delta(previous, null, DealVoteDirection.UP), delta(previous, null, DealVoteDirection.DOWN));
            jdbc.audit(viewer, "UNVOTE_POST", id, "USER_DEAL_VOTE_REMOVED");
        }
        return voteResponse(id, null);
    }

    /** Oy değişiminin {@code counted} yöndeki sayaca etkisi: -1, 0 veya +1. */
    private static int delta(DealVoteDirection previous, DealVoteDirection next, DealVoteDirection counted) {
        return (next == counted ? 1 : 0) - (previous == counted ? 1 : 0);
    }

    /** Güncel sayaçları ve görüntüleyicinin oyunu döner; {@code voted} yalnız yukarı oy için doğrudur. */
    private DealVoteResponse voteResponse(UUID id, DealVoteDirection vote) {
        var counts = jdbc.voteCounts(id);
        return new DealVoteResponse(vote == DealVoteDirection.UP, counts.up(), counts.down(), vote);
    }

    /** Gönderiyi görüntüleyicinin oyu ve görseliyle zenginleştirir. */
    private DealPostResponse withViewerState(HardwareDealPost post, UUID viewer) {
        var id = post.getId();
        return mapper.toResponse(post, viewer, jdbc.votesAmong(viewer, Set.of(id)).get(id), jdbc.imagesAmong(Set.of(id)).get(id));
    }

    /** Silinmemiş ve VISIBLE gönderiyi döner; gizli veya silinmiş gönderi 404 gibi davranır. */
    HardwareDealPost visiblePost(UUID id) {
        return posts.findByIdAndStatusNot(id, DealContentStatus.DELETED)
                .filter(p -> p.getStatus() == DealContentStatus.VISIBLE).orElseThrow(HardwareNotFoundException::new);
    }

    private static HardwareDealPost.Details details(CreateDealPostRequest request) {
        return new HardwareDealPost.Details(request.category(), request.title(), request.body(), request.sourceName(),
                request.sourceUrl(), request.oldPrice(), request.newPrice(), request.currency(), request.endsAt());
    }

    private static HardwareDealPost.Details details(UpdateDealPostRequest request) {
        return new HardwareDealPost.Details(request.category(), request.title(), request.body(), request.sourceName(),
                request.sourceUrl(), request.oldPrice(), request.newPrice(), request.currency(), request.endsAt());
    }
}
