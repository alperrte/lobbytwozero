package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.HardwareBatchRequest;
import com.ltz.hardware.api.dto.response.HardwareBatchResponse;
import com.ltz.hardware.application.mapper.HardwareComponentMapper;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.HardwareComponent;
import com.ltz.hardware.domain.entity.HardwareProfile;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareBatchQuery;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareComponentRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProfileRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Birden çok profilin bileşenlerini tek istekte sayfalı okur. En fazla toplam {@value #MAX_TOTAL_ROWS} satır ve
 * tekil profil kimliği gerekir; tüm profiller isteyen kullanıcıya ait olmalıdır, biri bile değilse 404 döner (IDOR).
 * Tek REPEATABLE_READ anlık görüntüsü kullanıldığından profil sürümü, toplamlar ve sayfa içeriği tutarlıdır.
 */
@Service
public class HardwareBatchService {
    /** Tek istekte okunabilecek toplam satır sayısı. */
    static final int MAX_TOTAL_ROWS = 200;

    private final HardwareProfileRepository profiles;
    private final HardwareComponentRepository components;
    private final HardwareBatchQuery query;
    private final CurrentActor actor;
    private final HardwareComponentMapper mapper;

    public HardwareBatchService(HardwareProfileRepository profiles, HardwareComponentRepository components,
            HardwareBatchQuery query, CurrentActor actor, HardwareComponentMapper mapper) {
        this.profiles = profiles;
        this.components = components;
        this.query = query;
        this.actor = actor;
        this.mapper = mapper;
    }

    /**
     * Veri kaynakları: profiller (sahiplik), bileşen toplamları (profil başına sayım), {@code HardwareBatchQuery}
     * (profil başına sayfa penceresindeki bileşen kimlikleri) ve bileşen kayıtları. Salt okunur ve
     * REPEATABLE_READ'dir; dört sorgu aynı anlık görüntüyü gördüğü için toplam ile sayfa içeriği çelişmez.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareBatchResponse read(HardwareBatchRequest request) {
        var userId = actor.requireUserId();
        var ids = request.profiles().stream().map(HardwareBatchRequest.ProfilePage::profileId).toList();
        if (new HashSet<>(ids).size() != ids.size()
                || request.profiles().stream().mapToInt(HardwareBatchRequest.ProfilePage::size).sum() > MAX_TOTAL_ROWS) {
            throw new IllegalArgumentException("Tekil profiller ve toplam en fazla " + MAX_TOTAL_ROWS + " satır gerekli");
        }
        var owned = profiles.findAllByIdInAndUserId(ids, userId).stream()
                .collect(Collectors.toMap(HardwareProfile::getId, Function.identity()));
        if (owned.size() != ids.size()) throw new HardwareNotFoundException();
        var totals = components.totalsByProfiles(ids).stream().collect(Collectors.toMap(
                HardwareComponentRepository.ProfileTotal::getProfileId, HardwareComponentRepository.ProfileTotal::getTotal));
        var windows = request.profiles().stream()
                .map(p -> new HardwareBatchQuery.Window(p.profileId(), p.page(), p.size())).toList();
        var selected = query.componentIds(windows);
        var selectedIds = selected.values().stream().flatMap(Collection::stream).toList();
        var records = components.findAllById(selectedIds).stream()
                .collect(Collectors.toMap(HardwareComponent::getId, Function.identity()));
        var result = request.profiles().stream().map(p -> {
            var profile = owned.get(p.profileId());
            var items = selected.getOrDefault(p.profileId(), List.of()).stream()
                    .map(records::get).map(mapper::toResponse).toList();
            long total = totals.getOrDefault(p.profileId(), 0L);
            // Sayfa sayısı yukarı yuvarlanır; sayfalar 0'dan başladığı için
            // page + 1 < totalPages ise sonraki sayfa vardır.
            long totalPages = (total + p.size() - 1) / p.size();
            boolean hasNext = (long) p.page() + 1 < totalPages;
            return new HardwareBatchResponse.Profile(p.profileId(), profile.getVersion(), profile.getDeviceType(), items,
                    new HardwareBatchResponse.Page(p.page(), p.size(), total, totalPages, hasNext, hasNext ? p.page() + 1 : null));
        }).toList();
        return new HardwareBatchResponse(result);
    }
}
