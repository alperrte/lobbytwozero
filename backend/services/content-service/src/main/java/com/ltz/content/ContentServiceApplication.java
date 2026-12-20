package com.ltz.content;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Content service giriş noktası (haber, resmî duyuru, yorum, oy ve moderasyon; kendi {@code content_db} veritabanı). Bileşenler
 * {@code com.ltz.content} altında taranır: {@code api} (HTTP), {@code application} (iş kuralları ve portlar), {@code domain}
 * (entity ve kurallar), {@code infrastructure} (veritabanı, güvenlik, diğer servislerle iletişim).
 */
@SpringBootApplication
public class ContentServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(ContentServiceApplication.class, args);
	}

}
