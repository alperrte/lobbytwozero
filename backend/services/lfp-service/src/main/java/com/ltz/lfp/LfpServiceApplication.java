package com.ltz.lfp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Oyun arkadaşı ilanları servisi.
 * Katmanlar: {@code api} (HTTP) → {@code application} (iş kuralları) → {@code infrastructure} (DB, diğer servisler);
 * {@code domain} entity ve hata tiplerini tutar.
 */
@SpringBootApplication
public class LfpServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(LfpServiceApplication.class, args);
	}

}
