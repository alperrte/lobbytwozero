package com.ltz.hardware.application.mapper;

import com.ltz.hardware.api.dto.request.ApplyHardwareSyncRequest;
import com.ltz.hardware.api.dto.response.HardwareSyncConsentResponse;
import com.ltz.hardware.api.dto.response.HardwareSyncReceiptResponse;
import com.ltz.hardware.application.port.AuthenticatedHardwareDevice;
import com.ltz.hardware.domain.entity.HardwareProfile;
import com.ltz.hardware.domain.entity.HardwareScan;
import com.ltz.hardware.domain.entity.HardwareSyncConsent;
import com.ltz.hardware.domain.entity.HardwareSyncDigest;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Senkronizasyon yanıtlarını üretir. İstek parmak izi profil, kullanıcı, cihaz, izin kuşağı, sürüm, sıra
 * ve tarama içeriğinin kanonik JSON'unun SHA-256 özetidir; aynı Idempotency-Key ile farklı içerik tespit
 * edilir. Anahtarlar alfabetik sıralanır, zaman ISO-8601 metni olarak yazılır; böylece özet Jackson'ın alan
 * sırasına ve tarih ayarlarına bağlı değildir. İzin durumu kayıt yoksa NOT_GRANTED sayılır.
 */
@Component
public class HardwareSyncMapper {
    private static final String NOT_GRANTED = "NOT_GRANTED";
    private final ObjectMapper json;
    private final HardwareScanMapper scans;
    public HardwareSyncMapper(ObjectMapper json, HardwareScanMapper scans) { this.json = json; this.scans = scans; }

    public HardwareScan scan(ApplyHardwareSyncRequest request) { return scans.toScan(request.scan()); }

    /** İstek parmak izi (SHA-256, kanonik JSON); aynı Idempotency-Key ile gelen yeniden denemenin içeriğini karşılaştırmak için. */
    public String fingerprint(UUID profileId, AuthenticatedHardwareDevice device,
            ApplyHardwareSyncRequest request, HardwareScan scan) {
        var canonical = new TreeMap<String, Object>();
        canonical.put("profileId", profileId.toString());
        canonical.put("userId", device.userId().toString());
        canonical.put("deviceId", device.deviceId().toString());
        canonical.put("generation", request.consentGeneration().toString());
        canonical.put("profileVersion", request.profileVersion());
        canonical.put("sequence", request.sequence());
        canonical.put("scan", canonical(scan));
        return HardwareSyncDigest.hash(json.writeValueAsString(canonical));
    }

    /** Tarama içeriği; bileşenler HardwareScan tarafından anahtara göre sıralanmıştır. */
    private static Map<String, Object> canonical(HardwareScan scan) {
        var result = new TreeMap<String, Object>();
        result.put("schemaVersion", scan.schemaVersion());
        result.put("capturedAt", scan.capturedAt().toString());
        result.put("components", scan.components().stream().map(HardwareSyncMapper::canonical).toList());
        return result;
    }

    private static Map<String, Object> canonical(HardwareScan.Component component) {
        var result = new TreeMap<String, Object>();
        result.put("componentKey", component.componentKey().toString());
        result.put("category", component.category().name());
        result.put("modelName", component.modelName());
        result.put("brandName", component.brandName());
        result.put("quantity", component.quantity());
        var specs = component.specifications();
        var values = new TreeMap<String, Object>();
        if (specs != null) {
            values.put("capacityGb", specs.getCapacityGb());
            values.put("clockMhz", specs.getClockMhz());
            values.put("coreCount", specs.getCoreCount());
            values.put("powerWatts", specs.getPowerWatts());
            values.put("memoryType", specs.getMemoryType());
            values.put("socket", specs.getSocket());
            values.put("interfaceType", specs.getInterfaceType());
            values.put("formFactor", specs.getFormFactor());
        }
        result.put("specifications", specs == null ? null : values);
        return result;
    }

    public String encode(HardwareSyncReceiptResponse response) { return json.writeValueAsString(response); }
    public HardwareSyncReceiptResponse decode(String body) { return json.readValue(body, HardwareSyncReceiptResponse.class); }

    /** İzin yanıtı; izin kaydı yoksa durum {@code NOT_GRANTED} ve alanlar boştur. */
    public HardwareSyncConsentResponse consent(HardwareProfile profile, HardwareSyncConsent state) {
        if (state == null) {
            return new HardwareSyncConsentResponse(profile.getVersion(), NOT_GRANTED, null, null, null, null, 0, null, null);
        }
        return new HardwareSyncConsentResponse(profile.getVersion(), state.getStatus(), state.getDeviceId(), state.getGeneration(),
                state.getGrantedAt(), state.getRevokedAt(), state.getLastSequence(), state.getLastCapturedAt(), state.getLastSyncedAt());
    }
}
