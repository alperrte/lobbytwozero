package com.ltz.hardware.domain.enums;

/**
 * Tek bir ölçütün sonucu. Yalnız LEADER durumunda lider ürün vardır; eksik veri, kaynak çelişkisi
 * veya karşılaştırılamaz değerler (INCOMPLETE, CONFLICT, MISMATCH) asla üstünlük üretmez.
 */
public enum ComparisonInsightStatus {
    LEADER, TIE, INCOMPLETE, CONFLICT, MATCH, MISMATCH
}
