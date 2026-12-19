package com.ltz.user.application.service;

import java.time.Clock;

import com.ltz.user.infrastructure.config.InboxProperties;
import com.ltz.user.infrastructure.persistence.repository.InboxEventRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saklama süresi dolan olay kayıtlarını siler. */
@Service
@RequiredArgsConstructor
@EnableConfigurationProperties(InboxProperties.class)
public class InboxCleanupService {

    private final InboxEventRepository inbox;
    private final InboxProperties properties;
    private final Clock clock;

    /** Saklama süresinden eski inbox kayıtlarını siler ve silinen sayıyı döner. */
    @Transactional
    public int purge() {
        return inbox.deleteProcessedBefore(clock.instant().minus(properties.retention()));
    }
}
