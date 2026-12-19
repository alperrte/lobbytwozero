package com.ltz.hardware.application.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.ltz.hardware.api.dto.request.ApplyHardwareSyncRequest;
import com.ltz.hardware.application.port.AuthenticatedHardwareDevice;
import com.ltz.hardware.domain.entity.HardwareScan;
import com.ltz.hardware.domain.entity.HardwareSpecifications;
import com.ltz.hardware.domain.entity.HardwareSyncDigest;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

/** İstek parmak izi: aynı içerik her koşulda aynı özeti, farklı içerik farklı özeti verir. */
class HardwareSyncMapperTest {
    private static final UUID PROFILE = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final AuthenticatedHardwareDevice DEVICE = new AuthenticatedHardwareDevice(
            UUID.fromString("00000000-0000-0000-0000-000000000002"), UUID.fromString("00000000-0000-0000-0000-000000000003"));
    private static final UUID GENERATION = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final Instant CAPTURED = Instant.parse("2026-01-01T10:00:00.123456Z");
    private static final UUID KEY_A = UUID.fromString("10000000-0000-0000-0000-000000000000");
    private static final UUID KEY_B = UUID.fromString("20000000-0000-0000-0000-000000000000");

    private static HardwareScan.Component cpu(UUID key, int cores) {
        return new HardwareScan.Component(key, ComponentCategory.CPU, "CPU " + key, "Maker", 1,
                new HardwareSpecifications(new HardwareSpecifications.Values(null, 3600, cores, 65, null, "AM5", null, null)));
    }

    private static HardwareScan scan(HardwareScan.Component... components) {
        return new HardwareScan(1, CAPTURED, List.of(components));
    }

    private static String fingerprint(HardwareSyncMapper mapper, long sequence, HardwareScan scan) {
        var request = new ApplyHardwareSyncRequest(3L, GENERATION, sequence, null);
        return mapper.fingerprint(PROFILE, DEVICE, request, scan);
    }

    @Test
    void sameContentGivesSameFingerprintRegardlessOfJacksonConfigurationAndComponentOrder() {
        var defaults = new HardwareSyncMapper(JsonMapper.builder().build(), null);
        var sorted = new HardwareSyncMapper(JsonMapper.builder().enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY).build(), null);

        var first = fingerprint(defaults, 7, scan(cpu(KEY_A, 8), cpu(KEY_B, 16)));

        assertThat(first).matches("[0-9a-f]{64}");
        assertThat(fingerprint(sorted, 7, scan(cpu(KEY_A, 8), cpu(KEY_B, 16)))).isEqualTo(first);
        assertThat(fingerprint(defaults, 7, scan(cpu(KEY_B, 16), cpu(KEY_A, 8)))).isEqualTo(first);
        assertThat(fingerprint(sorted, 7, scan(cpu(KEY_B, 16), cpu(KEY_A, 8)))).isEqualTo(first);
    }

    /** Kanonik biçimden önceki özet girdisi (Jackson kayıt serileştirmesi); üretim koduyla aynı alan sırası. */
    record Legacy(UUID profileId, UUID userId, UUID deviceId, UUID generation, long profileVersion, long sequence, HardwareScan scan) { }

    private static String legacy(HardwareSyncMapper mapper, long sequence, HardwareScan scan) {
        return HardwareSyncDigest.hash(JsonMapper.builder().build().writeValueAsString(
                new Legacy(PROFILE, DEVICE.userId(), DEVICE.deviceId(), GENERATION, 3L, sequence, scan)));
    }

    @Test
    void sameRequestAcceptsCanonicalAndLegacyReceiptsOfSameContentOnly() {
        var mapper = new HardwareSyncMapper(JsonMapper.builder().build(), null);
        var scan = scan(cpu(KEY_A, 8));
        var request = new ApplyHardwareSyncRequest(3L, GENERATION, 7L, null);
        var canonical = mapper.fingerprint(PROFILE, DEVICE, request, scan);

        assertThat(mapper.sameRequest(canonical, canonical, PROFILE, DEVICE, request, scan)).isTrue();
        assertThat(mapper.sameRequest(legacy(mapper, 7, scan), canonical, PROFILE, DEVICE, request, scan)).isTrue();
        assertThat(mapper.sameRequest(legacy(mapper, 7, scan(cpu(KEY_A, 12))), canonical, PROFILE, DEVICE, request, scan)).isFalse();
        assertThat(mapper.sameRequest(legacy(mapper, 8, scan), canonical, PROFILE, DEVICE, request, scan)).isFalse();
        assertThat(mapper.sameRequest("0".repeat(64), canonical, PROFILE, DEVICE, request, scan)).isFalse();
    }

    @Test
    void anyContentChangeChangesFingerprint() {
        var mapper = new HardwareSyncMapper(JsonMapper.builder().build(), null);
        var base = fingerprint(mapper, 7, scan(cpu(KEY_A, 8)));

        assertThat(fingerprint(mapper, 8, scan(cpu(KEY_A, 8)))).isNotEqualTo(base);
        assertThat(fingerprint(mapper, 7, scan(cpu(KEY_A, 12)))).isNotEqualTo(base);
        assertThat(fingerprint(mapper, 7, scan(cpu(KEY_A, 8), cpu(KEY_B, 8)))).isNotEqualTo(base);
        assertThat(fingerprint(mapper, 7, new HardwareScan(1, CAPTURED.plusNanos(1000), List.of(cpu(KEY_A, 8))))).isNotEqualTo(base);
        assertThat(fingerprint(mapper, 7, scan(new HardwareScan.Component(KEY_A, ComponentCategory.CPU, "CPU " + KEY_A,
                "Maker", 1, null)))).isNotEqualTo(base);
    }
}
