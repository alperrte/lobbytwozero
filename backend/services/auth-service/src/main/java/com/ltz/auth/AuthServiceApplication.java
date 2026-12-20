package com.ltz.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Auth Service'in giriş noktası: kayıt, giriş, oturum, parola, 2FA, sosyal giriş ve hesap silme bu serviste yürür. */
@SpringBootApplication
public class AuthServiceApplication {

	/** Spring Boot uygulamasını başlatır. */
	public static void main(String[] args) {
		SpringApplication.run(AuthServiceApplication.class, args);
	}

}
