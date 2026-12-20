package com.ltz.mail.application.service;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.mail.infrastructure.persistence.repository.ErasedAccountRepository;
import com.ltz.mail.infrastructure.persistence.repository.MailMessageRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Auth → Mail hesap verisi silme (AUTH-16/17, D4): hesaba ait bekleyen/gönderilmiş tüm kuyruk ve geçmiş kayıtları
 * silinir ve hesabın izi ({@code erased_accounts}) yazılır.
 * İdempotenttir: kayıt olmasa da başarılı sayılır. Deneme geçmişi {@code ON DELETE CASCADE} ile birlikte gider;
 * bu sırada gönderilmekte olan bir kaydın sonucu iyimser kilit nedeniyle atılır.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountErasureService {

    private final MailMessageRepository messages;
    private final ErasedAccountRepository erased;
    private final Clock clock;

    /**
     * Hesabı "silindi" olarak işaretler ve bütün mail kayıtlarını siler. İkisi tek işlemdedir; tekrar çağrılması
     * zararsızdır.
     */
    @Transactional
    public void erase(UUID accountId) {
        // Sıra önemli: kilitle, silindi olarak işaretle, sonra kayıtları sil. Geç gelen istek yeniden yazamaz.
        erased.lock(accountId);
        erased.markErased(accountId, clock.instant());
        int removed = messages.deleteAllForUser(accountId);
        log.info("Account mail data erased accountId={} removedMessages={}", accountId, removed);
    }
}
