package com.ltz.hardware.domain.enums;

/**
 * NEW: en yeni önce. POPULAR: son 7 günün gönderileri, (artı oy - eksi oy) * 2 + yorum sayısına
 * göre (DB'deki {@code popularity_score}). COMMENTED: en çok yorum alan önce. Sayfalamanın kararlı
 * olması için her sıralama {@code created_at DESC, id DESC} ile biter.
 */
public enum DealSort { NEW, POPULAR, COMMENTED }
