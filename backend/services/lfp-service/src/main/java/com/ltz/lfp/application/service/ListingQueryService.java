package com.ltz.lfp.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ltz.lfp.application.mapper.ListingMapper;
import com.ltz.lfp.domain.entity.Listing;
import com.ltz.lfp.domain.enums.ListingStatus;
import com.ltz.lfp.domain.exception.LfpErrorCode;
import com.ltz.lfp.domain.exception.LfpException;
import com.ltz.lfp.infrastructure.config.ListingProperties;
import com.ltz.lfp.infrastructure.persistence.repository.ListingRepository;
import com.ltz.lfp.infrastructure.persistence.repository.ListingSpecifications;

/**
 * İlan okumaları: aktif ilan listesi ve arama (LFP-10, LFP-11), sahibin kendi ilanları, ilan detayı ve ilan sahibiyle
 * iletişim izni (LFP-16). Engel kuralı (LFP-17) social-service'e sorulur: aralarında engel olan kullanıcıların ilanları
 * listede görünmez, detayı ve iletişimi {@code 404}'tür (ilanın varlığı sızdırılmaz). Veritabanı okumaları kısa, salt
 * okunur transaction'lardadır; Social çağrısı transaction dışındadır (uzak çağrı süresince bağlantı tutulmaz).
 */
@Service
public class ListingQueryService {

    /** social-service tek engel sorgusunda en çok bu kadar kullanıcı kabul eder. */
    private static final int BLOCK_CHECK_BATCH = 100;

    private static final int MAX_PAGE = 10_000;

    private final ListingRepository listings;
    private final ListingProperties properties;
    private final BlockGuard blockGuard;
    private final TransactionTemplate readOnly;
    private final Clock clock;

    public ListingQueryService(ListingRepository listings, ListingProperties properties, BlockGuard blockGuard,
                               PlatformTransactionManager transactionManager, Clock clock) {
        this.listings = listings;
        this.properties = properties;
        this.blockGuard = blockGuard;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
        this.clock = clock;
    }

    /**
     * LFP-10/11/17: aktif ilanlar, isteğe bağlı süzgeçlerle, numaralı sayfalar. Engelli sahipler sorgunun dışında
     * bırakılır; son sayfa dışında her sayfa {@code limit} kadar ilan taşır ve {@code total} görünen ilan sayısıdır.
     *
     * @param page 1'den başlar; verilmezse ilk sayfa. Son sayfadan sonrası boştur
     */
    public ListingPageView search(UUID viewerId, ListingSearch search, Integer limit, Integer page) {
        ListingSearch filters = search.normalized();
        int size = pageSize(limit);
        int number = pageNumber(page);
        Instant now = now();
        List<Specification<Listing>> base = new ArrayList<>();
        base.add(ListingSpecifications.openAt(now));
        addFilters(base, filters);

        Map<UUID, Long> perOwner = readOnly.execute(status ->
                listings.countByOwner(ListingSpecifications.allOf(base)));
        Set<UUID> blocked = blockedAmong(viewerId, perOwner.keySet());
        long total = visibleTotal(perOwner, blocked);
        if (!blocked.isEmpty()) {
            base.add(ListingSpecifications.ownerNotIn(blocked));
        }
        List<ListingView> items = loadPage(base, number, size, now);
        return new ListingPageView(withoutLateBlocked(viewerId, items, perOwner.keySet()), null, total);
    }

    /** Engelli sahiplerin ilanları sayılmadan toplam ilan sayısı. */
    private static long visibleTotal(Map<UUID, Long> perOwner, Set<UUID> blocked) {
        return perOwner.entrySet().stream()
                .filter(entry -> !blocked.contains(entry.getKey()))
                .mapToLong(Map.Entry::getValue)
                .sum();
    }

    /** İstenen numaralı sayfa, yeniden eskiye. */
    private List<ListingView> loadPage(List<Specification<Listing>> specifications, int number, int size, Instant now) {
        return readOnly.execute(status -> listings.findBy(ListingSpecifications.allOf(specifications),
                        query -> query.page(PageRequest.of(number - 1, size, ListingSpecifications.NEWEST_FIRST)))
                .stream().map(listing -> ListingMapper.toView(listing, now)).toList());
    }

    /** Sayım ile okuma arasında ilan açan sahip de engel denetiminden geçer. */
    private List<ListingView> withoutLateBlocked(UUID viewerId, List<ListingView> items, Set<UUID> checkedOwners) {
        List<UUID> late = items.stream().map(ListingView::ownerId).filter(owner -> !checkedOwners.contains(owner))
                .toList();
        Set<UUID> blockedLate = blockedAmong(viewerId, late);
        return items.stream().filter(item -> !blockedLate.contains(item.ownerId())).toList();
    }

    /** social-service tek sorguda sınırlı sayıda kullanıcı kabul eder; liste gruplara bölünür. */
    private Set<UUID> blockedAmong(UUID viewerId, Collection<UUID> owners) {
        List<UUID> distinct = owners.stream().distinct().toList();
        Set<UUID> blocked = new HashSet<>();
        for (int start = 0; start < distinct.size(); start += BLOCK_CHECK_BATCH) {
            blocked.addAll(blockGuard.blockedOwners(viewerId,
                    distinct.subList(start, Math.min(start + BLOCK_CHECK_BATCH, distinct.size()))));
        }
        return blocked;
    }

    /** Sahibin tüm ilanları (açık, kapalı, süresi dolmuş); isteğe bağlı okuma anındaki duruma göre süzgeç. */
    public ListingPageView mine(UUID ownerId, ListingStatus status, Integer limit, String cursor) {
        int size = pageSize(limit);
        KeysetCursor after = cursor == null ? null : KeysetCursor.decode(cursor);
        Instant now = now();
        List<Specification<Listing>> base = new ArrayList<>();
        base.add(ListingSpecifications.ownedBy(ownerId));
        if (status != null) {
            base.add(ListingSpecifications.statusAt(status, now));
        }
        Batch batch = fetch(base, after, size, now);
        String nextCursor = batch.hasMore()
                ? new KeysetCursor(batch.items().getLast().createdAt(), batch.items().getLast().id()).encode()
                : null;
        return new ListingPageView(batch.items(), nextCursor, null);
    }

    /** İlan detayı; her durumdaki ilan görülebilir. Yoksa ya da sahibiyle aralarında engel varsa 404. */
    public ListingView get(UUID viewerId, UUID listingId) {
        ListingView listing = load(listingId);
        if (!listing.ownerId().equals(viewerId) && blockGuard.isBlocked(viewerId, listing.ownerId())) {
            throw new LfpException(LfpErrorCode.LISTING_NOT_FOUND);
        }
        return listing;
    }

    /**
     * LFP-16: ilan sahibiyle iletişim izni. Sıra: ilan var mı (404) → kendi ilanı mı (400) → aralarında engel var mı
     * (404, varlık sızdırılmaz) → ilan açık mı (409). İzin verilirse istemci messaging-service'te birebir sohbet açar;
     * messaging de engeli ayrıca denetler.
     */
    public ContactView contact(UUID viewerId, UUID listingId) {
        ListingView listing = load(listingId);
        if (listing.ownerId().equals(viewerId)) {
            throw new LfpException(LfpErrorCode.CANNOT_CONTACT_SELF);
        }
        if (blockGuard.isBlocked(viewerId, listing.ownerId())) {
            throw new LfpException(LfpErrorCode.LISTING_NOT_FOUND);
        }
        if (listing.status() != ListingStatus.OPEN) {
            throw new LfpException(LfpErrorCode.LISTING_NOT_OPEN);
        }
        return new ContactView(listing.id(), listing.ownerId());
    }

    /** İlanı kısa bir okuma transaction'ında yükler; yoksa 404. */
    private ListingView load(UUID listingId) {
        Instant now = now();
        return readOnly.execute(status -> listings.findById(listingId)
                .map(listing -> ListingMapper.toView(listing, now))
                .orElseThrow(() -> new LfpException(LfpErrorCode.LISTING_NOT_FOUND)));
    }

    /** Bir parti: en çok {@code size} ilan (roller transaction içinde yüklenir) ve sonrasında ilan olup olmadığı. */
    private Batch fetch(List<Specification<Listing>> base, KeysetCursor after, int size, Instant now) {
        List<Specification<Listing>> specifications = new ArrayList<>(base);
        if (after != null) {
            specifications.add(ListingSpecifications.after(after.createdAt(), after.id()));
        }
        return readOnly.execute(status -> {
            List<Listing> rows = listings.findBy(ListingSpecifications.allOf(specifications),
                    query -> query.sortBy(ListingSpecifications.NEWEST_FIRST).limit(size + 1).all());
            List<ListingView> views = rows.stream().limit(size).map(listing -> ListingMapper.toView(listing, now))
                    .toList();
            return new Batch(views, rows.size() > size);
        });
    }

    /** Dolu olan her arama süzgecini sorgu koşuluna çevirir. */
    private static void addFilters(List<Specification<Listing>> specifications, ListingSearch filters) {
        if (filters.gameId() != null) {
            specifications.add(ListingSpecifications.gameIs(filters.gameId()));
        }
        if (filters.platform() != null) {
            specifications.add(ListingSpecifications.platformIs(filters.platform()));
        }
        if (filters.micRequired() != null) {
            specifications.add(ListingSpecifications.micRequiredIs(filters.micRequired()));
        }
        if (filters.skillLevel() != null) {
            specifications.add(ListingSpecifications.skillLevelMatches(filters.skillLevel()));
        }
        if (filters.role() != null) {
            specifications.add(ListingSpecifications.hasRole(filters.role()));
        }
        if (filters.playFrom() != null || filters.playTo() != null) {
            specifications.add(ListingSpecifications.playTimeBetween(filters.playFrom(), filters.playTo()));
        }
        if (filters.hourFrom() != null || filters.hourTo() != null) {
            specifications.add(ListingSpecifications.startsBetweenHours(filters.hourFrom(), filters.hourTo(),
                    filters.timeZone()));
        }
        if (filters.query() != null) {
            specifications.add(ListingSpecifications.textMatches(filters.query()));
        }
    }

    /** Verilmezse varsayılan; aralık dışı 400 {@code INVALID_PAGE_SIZE}. */
    private int pageSize(Integer requested) {
        if (requested == null) {
            return properties.defaultPageSize();
        }
        if (requested < 1 || requested > properties.maxPageSize()) {
            throw new LfpException(LfpErrorCode.INVALID_PAGE_SIZE);
        }
        return requested;
    }

    /** Verilmezse ilk sayfa; aralık dışı 400 {@code INVALID_FILTER}. */
    private static int pageNumber(Integer requested) {
        if (requested == null) {
            return 1;
        }
        if (requested < 1 || requested > MAX_PAGE) {
            throw new LfpException(LfpErrorCode.INVALID_FILTER);
        }
        return requested;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private record Batch(List<ListingView> items, boolean hasMore) {
    }

}
