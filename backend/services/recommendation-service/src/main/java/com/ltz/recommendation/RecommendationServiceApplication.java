package com.ltz.recommendation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Recommendation servisinin Spring Boot giriş noktası; öneri, donanım değerlendirme ve LTZ Rehber
 * uçlarını tek süreçte başlatır.
 */
@SpringBootApplication
public class RecommendationServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(RecommendationServiceApplication.class, args);
	}

}
