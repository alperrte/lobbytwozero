package com.ltz.lfp.application.service;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import com.ltz.lfp.domain.entity.ListingText;
import com.ltz.lfp.domain.enums.Platform;
import com.ltz.lfp.domain.exception.LfpErrorCode;
import com.ltz.lfp.domain.exception.LfpException;

/**
 * LFP-11 arama süzgeçleri; hepsi isteğe bağlıdır ve birlikte (VE) uygulanır. Metin süzgeçleri büyük/küçük harfe
 * duyarsızdır.
 *
 * @param skillLevel seviye metninde geçen ifade; seviyesi <b>belirtilmemiş</b> ilanlar da eşleşir (seviye beklentisi
 *                   olmayan ilan her seviyeye açıktır)
 * @param role       ilanın rollerinden biriyle tam eşleşme
 * @param playFrom   planlanan başlangıç bu andan önce olmayan ilanlar (oyun zamanı belirtilmemiş ilan eşleşmez)
 * @param playTo     planlanan başlangıç bu andan sonra olmayan ilanlar
 * @param hourFrom   her gün için geçerli en erken başlangıç saati (0-23); yalnız verilirse o saat ve sonrası
 * @param hourTo     en geç başlangıç saati (dahil); yalnız verilirse o saate kadar. {@code hourFrom}'dan küçükse aralık
 *                   gece yarısını aşar
 * @param timeZone   saatlerin yorumlanacağı IANA zaman dilimi; saat süzgeciyle birlikte zorunludur
 * @param query      oyun adında ya da açıklamada geçen ifade
 */
public record ListingSearch(UUID gameId, Platform platform, String skillLevel, String role, Instant playFrom,
                            Instant playTo, Boolean micRequired, String query, Integer hourFrom, Integer hourTo,
                            String timeZone) {

    static final int MAX_QUERY = 100;

    /** Boş metin süzgeçlerini kaldırır, uzunluk ve aralık kurallarını uygular; ihlal 400 {@code INVALID_FILTER}. */
    ListingSearch normalized() {
        String skill = text(skillLevel, ListingText.MAX_SKILL_LEVEL);
        String roleKey = text(role, ListingText.MAX_ROLE);
        String text = text(query, MAX_QUERY);
        if (playFrom != null && playTo != null && playFrom.isAfter(playTo)) {
            throw new LfpException(LfpErrorCode.INVALID_FILTER);
        }
        boolean hours = hourFrom != null || hourTo != null;
        boolean sameHour = hourFrom != null && hourFrom.equals(hourTo);
        if (hours && !(isHour(hourFrom) && isHour(hourTo) && !sameHour && isZone(timeZone))) {
            throw new LfpException(LfpErrorCode.INVALID_FILTER);
        }
        return new ListingSearch(gameId, platform, skill, roleKey == null ? null : ListingText.roleKey(roleKey),
                playFrom, playTo, micRequired, text, hourFrom, hourTo, hours ? timeZone : null);
    }

    private static boolean isHour(Integer hour) {
        return hour == null || hour >= 0 && hour <= 23;
    }

    /** Yalnız bölge adları kabul edilir: {@code +03:00} gibi ofsetleri veritabanı ters işaretle yorumlar. */
    private static boolean isZone(String zone) {
        return zone != null && ZoneId.getAvailableZoneIds().contains(zone);
    }

    /** Metin süzgecini kırpar; boşsa null, çok uzun ya da kontrol karakterliyse hata. */
    private static String text(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.strip();
        if (value.codePointCount(0, value.length()) > max
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new LfpException(LfpErrorCode.INVALID_FILTER);
        }
        return value;
    }
}
