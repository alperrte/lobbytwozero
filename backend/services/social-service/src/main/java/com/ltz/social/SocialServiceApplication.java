package com.ltz.social;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Arkadaşlık, engelleme ve davet kodu servisi. Katmanlar: {@code api} (HTTP) → {@code application.service} (iş
 * kuralları) → {@code infrastructure} (DB, diğer servisler); {@code domain} entity, olay ve hata tiplerini tutar.
 */
@SpringBootApplication
public class SocialServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(SocialServiceApplication.class, args);
	}

}
