package com.ltz.social.infrastructure.client;

import java.util.UUID;

import com.ltz.social.application.port.FriendsVisibility;
import com.ltz.social.application.port.FriendsVisibilityPort;
import com.ltz.social.application.port.PrivacyUnavailableException;

/**
 * Varsayılan uygulama: gizlilik tercihi okunmaz. Tercih bilinmediği için çağıran fail-closed davranır (başkasının
 * arkadaş listesi gösterilmez). {@code ltz.social.privacy.adapter=user} ayarıyla yerine {@code UserPrivacyClient}
 * geçer.
 */
public class UnavailableFriendsVisibility implements FriendsVisibilityPort {

    @Override
    public FriendsVisibility visibilityOf(UUID ownerId) {
        throw new PrivacyUnavailableException("No privacy adapter is available");
    }
}
