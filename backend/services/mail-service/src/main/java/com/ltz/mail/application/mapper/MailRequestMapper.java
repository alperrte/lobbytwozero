package com.ltz.mail.application.mapper;

import com.ltz.mail.api.dto.request.AccountDeletionMailRequest;
import com.ltz.mail.api.dto.request.NoticeMailRequest;
import com.ltz.mail.api.dto.request.PasswordResetMailRequest;
import com.ltz.mail.api.dto.request.SecurityNotificationMailRequest;
import com.ltz.mail.api.dto.request.VerificationCodeMailRequest;
import com.ltz.mail.application.service.MailCommand;
import com.ltz.mail.application.service.MailPayload;
import com.ltz.mail.application.service.NoticeCommand;
import com.ltz.mail.application.service.NoticeContent;
import com.ltz.mail.domain.enums.MailLocale;
import com.ltz.mail.domain.enums.MailType;

/** İstek DTO'su → kuyruğa alma komutu. Alan doğrulaması DTO'da (Bean Validation), bağlantı politikası serviste yapılır. */
public final class MailRequestMapper {

    /** Yalnız statik dönüştürücüler içerir; nesnesi oluşturulmaz. */
    private MailRequestMapper() {
    }

    /** Doğrulama kodu isteğini {@code EMAIL_VERIFICATION} komutuna çevirir. */
    public static MailCommand toCommand(VerificationCodeMailRequest request) {
        return new MailCommand(request.idempotencyKey(), request.accountId(), MailType.EMAIL_VERIFICATION,
                request.recipientEmail(), MailLocale.fromCode(request.locale()),
                new MailPayload(request.code(), null, request.validitySeconds(), null));
    }

    /** Parola sıfırlama isteğini {@code PASSWORD_RESET_LINK} komutuna çevirir. */
    public static MailCommand toCommand(PasswordResetMailRequest request) {
        return new MailCommand(request.idempotencyKey(), request.accountId(), MailType.PASSWORD_RESET_LINK,
                request.recipientEmail(), MailLocale.fromCode(request.locale()),
                new MailPayload(null, request.resetLink(), request.validitySeconds(), null));
    }

    /** Hesap silme onayı isteğini {@code ACCOUNT_DELETION_CONFIRMATION} komutuna çevirir. */
    public static MailCommand toCommand(AccountDeletionMailRequest request) {
        return new MailCommand(request.idempotencyKey(), request.accountId(), MailType.ACCOUNT_DELETION_CONFIRMATION,
                request.recipientEmail(), MailLocale.fromCode(request.locale()),
                new MailPayload(null, request.confirmationLink(), request.validitySeconds(), null));
    }

    /**
     * Platform bildirimi isteğini komuta çevirir: metinlerin baş/son boşluğunu atar, boş düğme alanlarını {@code
     * null} yapar.
     */
    public static NoticeCommand toCommand(NoticeMailRequest request) {
        return new NoticeCommand(request.idempotencyKey(), request.accountId(), MailLocale.fromCode(request.locale()),
                new NoticeContent(request.kind(), request.title().strip(), request.message().strip(),
                        blankToNull(request.actionLabel()), blankToNull(request.actionLink())));
    }

    /** Boş ya da yalnız boşluk olan metni {@code null} yapar, doluysa kırpar. */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /**
     * Güvenlik bildirimi isteğini komuta çevirir; e-posta türü bildirim türünden gelir, yükte yalnız olay zamanı
     * vardır.
     */
    public static MailCommand toCommand(SecurityNotificationMailRequest request) {
        return new MailCommand(request.idempotencyKey(), request.accountId(), request.type().mailType(),
                request.recipientEmail(), MailLocale.fromCode(request.locale()),
                new MailPayload(null, null, null, request.occurredAt()));
    }
}
