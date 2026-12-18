package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.CreateHardwareProfileRequest;
import com.ltz.hardware.api.dto.request.UpdateHardwareProfileRequest;
import com.ltz.hardware.api.dto.response.HardwareProfileResponse;
import com.ltz.hardware.api.dto.response.HardwareProfilePageResponse;
import com.ltz.hardware.api.dto.response.HardwareProfileDetailResponse;
import com.ltz.hardware.application.mapper.HardwareProfileMapper;
import com.ltz.hardware.application.mapper.HardwareComponentMapper;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.HardwareProfile;
import com.ltz.hardware.domain.enums.CaseColor;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import java.util.UUID;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProfileRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareComponentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * Kullanıcının kendi bilgisayar profillerini yönetir. Güncelleme ve silme profili {@code findOwnedForUpdate} ile
 * kilitler (sahibi değilse 404) ve istemci sürümünü doğrular. Kasa rengi verilmezse oluşturmada BLACK atanır,
 * güncellemede mevcut renk korunur. Sayfa boyutu en fazla 100'dür.
 */
@Service
public class HardwareProfileService {
    /** Liste ve ayrıntı sayfalarında istenebilecek en büyük sayfa boyutu. */
    static final int MAX_PAGE_SIZE = 100;
    private static final String INVALID_PAGING = "Geçersiz sayfalama";
    private static final Sort BY_CREATION = Sort.by("createdAt", "id");

    private final HardwareProfileRepository profiles;
    private final CurrentActor actor;
    private final HardwareProfileMapper mapper;
    private final HardwareComponentRepository components;
    private final HardwareComponentMapper componentMapper;

    public HardwareProfileService(HardwareProfileRepository profiles, CurrentActor actor,
                                  HardwareProfileMapper mapper, HardwareComponentRepository components,
                                  HardwareComponentMapper componentMapper) {
        this.profiles = profiles;
        this.actor = actor;
        this.mapper = mapper;
        this.components = components;
        this.componentMapper = componentMapper;
    }

    /** Profili oturumdaki kullanıcı adına açar; kasa rengi verilmezse siyahtır. Sahip kimliği istekten değil oturumdan gelir. */
    @Transactional
    public HardwareProfileResponse create(CreateHardwareProfileRequest request) {
        var profile = new HardwareProfile(actor.requireUserId(), request.name(), request.deviceType(),
                request.caseColor() == null ? CaseColor.BLACK : request.caseColor());
        return mapper.toResponse(profiles.saveAndFlush(profile));
    }

    /** Profili kilitleyip sürümü doğrular ve günceller; renk verilmezse mevcut renk korunur. Başkasının profili 404'tür. */
    @Transactional
    public HardwareProfileResponse update(UUID profileId, UpdateHardwareProfileRequest request) {
        var profile = profiles.findOwnedForUpdate(profileId, actor.requireUserId())
                .orElseThrow(HardwareNotFoundException::new);
        profile.requireVersion(request.profileVersion());
        profile.update(request.name(), request.deviceType(),
                request.caseColor() == null ? profile.getCaseColor() : request.caseColor());
        profiles.flush();
        return mapper.toResponse(profile);
    }

    /** Kullanıcının kendi profillerini oluşturulma sırasıyla sayfalar; sayfa boyutu 1-{@value #MAX_PAGE_SIZE} aralığında olmalıdır. */
    @Transactional(readOnly = true)
    public HardwareProfilePageResponse list(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) throw new IllegalArgumentException(INVALID_PAGING);
        var result = profiles.findAllByUserId(actor.requireUserId(),
                PageRequest.of(page, size, BY_CREATION));
        return new HardwareProfilePageResponse(result.getContent().stream().map(mapper::toResponse).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    /**
     * Profili ve bileşenlerinin bir sayfasını döner. Profil ile bileşenler iki ayrı sorgudur; REPEATABLE_READ ikisinin
     * aynı anlık görüntüden okunmasını sağlar. Başkasının profili 404'tür.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareProfileDetailResponse detail(UUID profileId, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) throw new IllegalArgumentException(INVALID_PAGING);
        var profile = profiles.findByIdAndUserId(profileId, actor.requireUserId())
                .orElseThrow(HardwareNotFoundException::new);
        var result = components.findAllByProfileId(profileId, PageRequest.of(page, size, BY_CREATION));
        return new HardwareProfileDetailResponse(mapper.toResponse(profile),
                result.getContent().stream().map(componentMapper::toResponse).toList(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }

    /**
     * Profili kilitleyip sürümü doğruladıktan sonra siler; bağlı bileşenler, gizlilik ve senkron kayıtları
     * veritabanında ON DELETE CASCADE ile silinir.
     */
    @Transactional
    public void delete(UUID profileId, long expectedVersion) {
        var profile = profiles.findOwnedForUpdate(profileId, actor.requireUserId())
                .orElseThrow(HardwareNotFoundException::new);
        profile.requireVersion(expectedVersion);
        profiles.delete(profile);
        profiles.flush();
    }
}
