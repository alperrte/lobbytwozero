package com.ltz.content.domain.enums;

/** Habere verilen oy (V200): yukarı ({@code UP}) ya da aşağı ({@code DOWN}). Kişi başına içerik başına tek oy. */
public enum VoteDirection {

	/** Beğeni; skoru artırır ve (kendi haberi değilse) ilk seferinde yazara bildirim üretir. */
	UP,

	/** Beğenmeme; skoru azaltır, bildirim üretmez. */
	DOWN
}
