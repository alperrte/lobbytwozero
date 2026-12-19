package com.ltz.notification;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository;

class NotificationServiceApplicationTests extends IntegrationTestSupport {

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
        assertThat(context.getBean(NotificationRepository.class)).isNotNull();
    }
}
