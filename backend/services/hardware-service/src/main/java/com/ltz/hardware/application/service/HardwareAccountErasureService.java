package com.ltz.hardware.application.service;

import com.ltz.hardware.application.port.HardwareAccountErasure;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hesap silme temizliğini sınırlı bir işlemde çalıştırır. İşlem zaman aşımı {@value #ERASURE_TIMEOUT_SECONDS} sn'dir;
 * Auth'un 5 sn'lik HTTP zaman aşımının altında kalır, böylece bitmeyen temizlik Auth'a 503 olarak dönebilir ve
 * yeniden denenir.
 */
@Service
public class HardwareAccountErasureService {
    /** Auth servisinin 5 sn'lik HTTP zaman aşımından kısa tutulur; yanıt Auth zaman aşımına düşmeden döner. */
    static final int ERASURE_TIMEOUT_SECONDS = 4;

    private final HardwareAccountErasure erasure;
    public HardwareAccountErasureService(HardwareAccountErasure erasure) { this.erasure = erasure; }

    /** Temizlik tek işlemde yapılır: tüm silmeler birlikte uygulanır veya zaman aşımında birlikte geri alınır. */
    @Transactional(timeout = ERASURE_TIMEOUT_SECONDS)
    public boolean erase(UUID accountId) { return erasure.erase(accountId); }
}
