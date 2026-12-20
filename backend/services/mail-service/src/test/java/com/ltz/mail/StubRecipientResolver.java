package com.ltz.mail;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.ltz.mail.application.port.MailDeliveryException;
import com.ltz.mail.application.port.RecipientResolverPort;

/**
 * Testlerde Auth'un yerine geçen alıcı çözücü: hesap başına adres/durum programlanır, çağrılar sayılır, bir sonraki
 * çağrı için geçici ya da kalıcı hata verdirilebilir. Programlanmamış hesap "hesap yok" (kalıcı) döner.
 */
public class StubRecipientResolver implements RecipientResolverPort {

    private final Map<UUID, AccountContact> contacts = new ConcurrentHashMap<>();
    private final AtomicInteger calls = new AtomicInteger();
    private volatile MailDeliveryException nextFailure;
    private volatile boolean configured = true;

    /** Testin ayarladığı yapılandırma durumunu döner. */
    @Override
    public boolean isConfigured() {
        return configured;
    }

    /** Programlanmış hesabı döner; hata programlanmışsa onu, hesap yoksa "bulunamadı" hatası fırlatır. */
    @Override
    public AccountContact resolve(UUID accountId) {
        calls.incrementAndGet();
        MailDeliveryException failure = nextFailure;
        if (failure != null) {
            nextFailure = null;
            throw failure;
        }
        AccountContact contact = contacts.get(accountId);
        if (contact == null) {
            throw MailDeliveryException.permanent("RECIPIENT_NOT_FOUND", null);
        }
        return contact;
    }

    /** Verilen hesabın adresini ve durumunu tanımlar. */
    public void givenAccount(UUID accountId, String email, boolean verified, String status) {
        contacts.put(accountId, new AccountContact(email, verified, status));
    }

    /** Sıradaki çözümlemenin verilen hatayla bitmesini sağlar. */
    public void failNext(MailDeliveryException failure) {
        this.nextFailure = failure;
    }

    /** Platform kapısının yapılandırılmış olup olmadığını ayarlar. */
    public void setConfigured(boolean configured) {
        this.configured = configured;
    }

    /** Kaç kez adres sorulduğu. */
    public int calls() {
        return calls.get();
    }

    /** Sahte hesapları, sayacı ve ayarları sıfırlar. */
    public void reset() {
        contacts.clear();
        calls.set(0);
        nextFailure = null;
        configured = true;
    }
}
