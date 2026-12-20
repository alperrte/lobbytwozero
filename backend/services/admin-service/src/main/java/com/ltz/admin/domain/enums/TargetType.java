package com.ltz.admin.domain.enums;

/**
 * Moderasyon vakasının hedef türü. Community: {@code POST}, {@code COMMENT}; Content: {@code NEWS} haber,
 * {@code NEWS_COMMENT} haber yorumu; Hardware: {@code HARDWARE_REVIEW}, {@code DEAL_POST}.
 */
public enum TargetType {
    POST,
    COMMENT,
    NEWS,
    NEWS_COMMENT,
    HARDWARE_REVIEW,
    DEAL_POST
}
