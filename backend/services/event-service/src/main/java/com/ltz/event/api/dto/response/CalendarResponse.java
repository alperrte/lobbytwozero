package com.ltz.event.api.dto.response;

import java.time.Instant;
import java.util.List;

/**
 * Takvim (EVT-07): aralıkla kesişen yaklaşan ve süren etkinliklerin tamamı, başlangıca göre sıralı. Sayfalanmaz ve
 * kırpılmaz; sınır aşılırsa istek hata alır. Gün gruplaması istemcinin saat dilimine göre arayüzde yapılır.
 */
public record CalendarResponse(Instant from, Instant to, List<EventSummaryResponse> items) {
}
