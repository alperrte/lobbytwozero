package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.ApplyHardwareSyncRequest;
import com.ltz.hardware.api.dto.response.HardwareSyncReceiptResponse;
import com.ltz.hardware.application.mapper.HardwareSyncMapper;
import com.ltz.hardware.application.port.HardwareSyncDeviceAccess;
import com.ltz.hardware.domain.entity.HardwareComponent;
import com.ltz.hardware.domain.entity.HardwareProfile;
import com.ltz.hardware.domain.entity.HardwareScan;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareComponentRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProfileRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareSyncConsentRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareSyncLimits;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareSyncReceiptRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Masaüstü cihazından gelen taramayı profile uygular. Cihaz doğrulanır, profil kilitlenir ve geçerli izin ile
 * izin kuşağı denetlenir. Aynı {@code Idempotency-Key} ile tekrar gelen istek, içerik parmak izi aynıysa kayıtlı
 * yanıtı döner, farklıysa çakışmadır. Sıra numarası geriye gidemez.
 */
@Service
public class HardwareSyncService {
    private final HardwareProfileRepository profiles;
    private final HardwareSyncConsentRepository consents;
    private final HardwareComponentRepository components;
    private final HardwareSyncDeviceAccess access;
    private final HardwareSyncMapper mapper;
    private final HardwareSyncLimits limits;
    private final HardwareSyncReceiptRepository receipts;

    public HardwareSyncService(HardwareProfileRepository profiles, HardwareSyncConsentRepository consents,
            HardwareComponentRepository components, HardwareSyncDeviceAccess access, HardwareSyncMapper mapper,
            HardwareSyncLimits limits, HardwareSyncReceiptRepository receipts) {
        this.profiles = profiles; this.consents = consents; this.components = components;
        this.access = access; this.mapper = mapper; this.limits = limits; this.receipts = receipts;
    }

    /**
     * Taramayı uygular. Sıra önemlidir: önce yineleme (aynı anahtar) kontrolü yapılır, çünkü ilk uygulama profil sürümünü
     * artırmıştır ve yeniden deneme eski sürümle gelir; yineleme değilse sürüm ve tarama zamanı doğrulanır, sıra ilerletilir,
     * bileşenler uzlaştırılır ve makbuz saklanır. Zaman {@code MICROS} duyarlığına kırpılır, çünkü veritabanı mikrosaniye
     * saklar; böylece saklanan ve döndürülen zaman aynıdır. Hepsi tek işlemdedir, hata olursa sıra ilerlemez.
     */
    @Transactional
    public HardwareSyncReceiptResponse apply(UUID profileId, UUID key, ApplyHardwareSyncRequest request, String peer) {
        var device = access.requireDevice();
        var profile = profiles.findOwnedForUpdate(profileId, device.userId()).orElseThrow(HardwareNotFoundException::new);
        var state = consents.findByProfileId(profileId).orElseThrow(HardwareConflictException::new);
        state.requireGrant(device.deviceId(), request.consentGeneration());
        limits.apply(device.userId(), device.deviceId(), peer);
        var scan = mapper.scan(request);
        var hash = mapper.fingerprint(profileId, device, request, scan);
        var now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var cached = receipts.findLive(profileId, key, now);
        if (cached.isPresent()) {
            if (!mapper.sameRequest(cached.get().requestHash(), hash, profileId, device, request, scan)) throw new HardwareConflictException();
            return mapper.decode(cached.get().responseBody());
        }
        profile.requireVersion(request.profileVersion());
        scan.validateTime(now);
        state.advance(request.sequence(), scan.capturedAt(), now);
        var changes = synchronize(profileId, scan);
        profile.touch();
        profiles.flush();
        var response = new HardwareSyncReceiptResponse(key, profile.getVersion(), request.sequence(),
                scan.capturedAt(), now, scan.components().size(), changes.created(), changes.updated(), changes.removed());
        receipts.store(profileId, key, state.getGeneration(), request.sequence(), hash, mapper.encode(response), now);
        return response;
    }

    private record Changes(int created, int updated, int removed) { }

    /**
     * DESKTOP_SYNC kaynaklı bileşenleri tarama ile uzlaştırır: yeni olan eklenir, olan güncellenir, taramada olmayan
     * silinir. Elle girilen (MANUAL) bileşenlere dokunulmaz; profil toplamı en fazla
     * {@value HardwareProfile#MAX_COMPONENTS} bileşen olabilir.
     */
    private Changes synchronize(UUID profileId, HardwareScan scan) {
        var manualCount = components.countByProfileIdAndSource(profileId, HardwareComponent.SOURCE_MANUAL);
        if (manualCount + scan.components().size() > HardwareProfile.MAX_COMPONENTS) {
            throw new IllegalArgumentException("Profil bileşen sınırı aşıldı");
        }
        var remaining = new HashMap<UUID, HardwareComponent>();
        components.findAllByProfileIdAndSource(profileId, HardwareComponent.SOURCE_DESKTOP_SYNC)
                .forEach(c -> remaining.put(c.getSyncComponentKey(), c));
        int created = 0;
        int updated = 0;
        for (var scanned : scan.components()) {
            var existing = remaining.remove(scanned.componentKey());
            if (existing == null) { components.save(HardwareComponent.desktop(profileId, scanned)); created++; }
            else { existing.replaceFromScan(scanned); updated++; }
        }
        components.deleteAll(remaining.values());
        return new Changes(created, updated, remaining.size());
    }
}
