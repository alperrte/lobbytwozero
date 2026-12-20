package com.ltz.community.domain.exception;

/** Görsel yok ya da istenen gönderiye ait değilse fırlatılır; 404 ile yanıtlanır. */
public class PostImageNotFoundException extends RuntimeException {

	public PostImageNotFoundException() {
		super("Image not found.");
	}
}
