package com.ltz.messaging;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Birebir ve grup mesajlaşması. Katmanlar: {@code api} (HTTP) → {@code application.service} (iş kuralları) → {@code
 * infrastructure} (DB, canlı akış, dosya işleme, diğer servisler); {@code domain} entity ve hata tiplerini tutar.
 */
@SpringBootApplication
public class MessagingServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(MessagingServiceApplication.class, args);
	}

}
