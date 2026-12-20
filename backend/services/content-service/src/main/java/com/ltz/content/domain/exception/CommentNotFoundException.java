package com.ltz.content.domain.exception;

/** Yorum yok, bu içeriğe ait değil ya da okunamaz durumda (404). */
public class CommentNotFoundException extends RuntimeException {

	public CommentNotFoundException() {
		super("The comment was not found.");
	}
}
