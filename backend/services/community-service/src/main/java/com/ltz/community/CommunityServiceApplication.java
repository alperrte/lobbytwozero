package com.ltz.community;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Community Service giriş noktası. Gönderi, yorum, forum, oy, repost ve rapor işlemlerini yürütür; kullanıcı
 * kimliğini Auth Service token'larından, oyun doğrulamasını Game Service'ten alır, bildirim ve moderasyon olaylarını
 * outbox üzerinden Notification ve Admin servislerine iletir.
 */
@SpringBootApplication
public class CommunityServiceApplication {

	/** Spring Boot uygulamasını başlatır. */
	public static void main(String[] args) {
		SpringApplication.run(CommunityServiceApplication.class, args);
	}

}
