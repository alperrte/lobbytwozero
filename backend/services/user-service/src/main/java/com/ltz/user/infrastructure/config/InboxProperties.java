package com.ltz.user.infrastructure.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * İşlenen olay kayıtlarının ({@code inbox_events}) saklama süresi (docs/database.md §5).
 *
 * @param retention bu süreden eski kayıtlar silinir; aynı olay daha sonra yeniden gelirse tekrar uygulanır, bu yüzden
 *                  üreticinin yeniden deneme penceresinden uzun olmalıdır (olay etkileri {@code occurredAt} ile korunur)
 */
@ConfigurationProperties("ltz.user.inbox")
public record InboxProperties(@DefaultValue("P30D") Duration retention) {

    private static final Duration MINIMUM = Duration.ofDays(1);

    /** Saklama süresi bir günden kısaysa uygulamanın açılmasını engeller. */
    public InboxProperties {
        if (retention.compareTo(MINIMUM) < 0) {
            throw new IllegalStateException("ltz.user.inbox.retention must be at least " + MINIMUM);
        }
    }
}
