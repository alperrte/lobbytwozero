package com.ltz.community.domain.exception;

/** Yorum yok, silinmiş/gizli ya da çağıran için görünmezse fırlatılır; varlığı sızdırmamak için hepsi aynı 404 ile yanıtlanır. */
public class CommentNotFoundException extends RuntimeException {

	public CommentNotFoundException() {
		super("Comment not found.");
	}
}
