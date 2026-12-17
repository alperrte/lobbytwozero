package com.ltz.hardware.infrastructure.security;

import com.ltz.hardware.application.port.HardwareReviewAudiencePolicy;
import java.util.UUID;
import java.util.Set;

/** Testlerde kullanılan kapalı (hep reddeden) politika; üretim bean'i dış servis istemcisidir. */
public class UnavailableHardwareReviewAudiencePolicy implements HardwareReviewAudiencePolicy {
    @Override
    public Decision evaluate(UUID viewerId, Set<UUID> authors) { return Decision.denyOthers(); }
}
