package com.ltz.mail;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Mail Service: e-posta isteklerini kuyruğa alır ve SMTP ile gönderir; kullanıcıya açık ucu yoktur. */
@SpringBootApplication
public class MailServiceApplication {

	/** Uygulamayı başlatır. */
	public static void main(String[] args) {
		SpringApplication.run(MailServiceApplication.class, args);
	}

}
