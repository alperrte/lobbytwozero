package com.ltz.mail.application.port;

/**
 * Gönderim hatası. {@code permanent} ise tekrar denemenin anlamı yoktur (ör. alıcı reddedildi, şablon hatası);
 * değilse geçici sayılır ve geri çekilmeyle yeniden denenir. Hata kodu sabit bir metindir; alıcı adresi, SMTP sunucu
 * mesajı veya içerik taşımaz.
 */
public class MailDeliveryException extends RuntimeException {

    private final boolean permanent;
    private final String errorCode;
    private final Integer smtpCode;

    /** Dışarıdan doğrudan kurulmaz; {@code permanent} ve {@code transientFailure} kullanılır. */
    private MailDeliveryException(boolean permanent, String errorCode, Integer smtpCode) {
        super(errorCode);
        this.permanent = permanent;
        this.errorCode = errorCode;
        this.smtpCode = smtpCode;
    }

    /** Tekrar denenmeyecek hata oluşturur. */
    public static MailDeliveryException permanent(String errorCode, Integer smtpCode) {
        return new MailDeliveryException(true, errorCode, smtpCode);
    }

    /** Daha sonra yeniden denenecek geçici hata oluşturur. */
    public static MailDeliveryException transientFailure(String errorCode, Integer smtpCode) {
        return new MailDeliveryException(false, errorCode, smtpCode);
    }

    /** {@code true} ise kayıt yeniden denenmeden {@code FAILED} olur. */
    public boolean isPermanent() {
        return permanent;
    }

    /** Kayda ve deneme geçmişine yazılan sabit hata kodu. */
    public String errorCode() {
        return errorCode;
    }

    /** SMTP sunucusunun yanıt kodu; SMTP'den gelmeyen hatalarda {@code null}. */
    public Integer smtpCode() {
        return smtpCode;
    }
}
