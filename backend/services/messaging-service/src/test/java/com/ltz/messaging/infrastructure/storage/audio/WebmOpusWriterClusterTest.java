package com.ltz.messaging.infrastructure.storage.audio;

import static org.assertj.core.api.Assertions.assertThat;

import com.ltz.messaging.infrastructure.storage.audio.WebmOpusWriter.Cluster;
import org.junit.jupiter.api.Test;

/** Küme kaydı bayt dizisinin içeriğine göre karşılaştırılır; referansına göre değil. */
class WebmOpusWriterClusterTest {

    private static final Object STRANGER = new Object();

    @Test
    void clustersCompareByTimestampAndByteContent() {
        var first = new Cluster(40L, new byte[] {1, 2, 3});
        var same = new Cluster(40L, new byte[] {1, 2, 3});

        assertThat(first).isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo(new Cluster(41L, new byte[] {1, 2, 3}))
                .isNotEqualTo(new Cluster(40L, new byte[] {1, 2})).isNotEqualTo(STRANGER);
        assertThat(first.toString()).contains("timestamp=40", "3 bytes").doesNotContain("[B@");
    }
}
