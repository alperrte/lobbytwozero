package com.ltz.community.domain.exception;

/** Kullanıcı aynı orijinal gönderiyi (silinmemiş) zaten yeniden paylaşmışsa fırlatılır; 409 ile yanıtlanır. */
public class AlreadyRepostedException extends RuntimeException {

	public AlreadyRepostedException() {
		super("You have already reposted this post.");
	}
}
