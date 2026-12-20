package com.ltz.mail.domain.exception;

/** İstek reddedildiğinde fırlatılır; GlobalExceptionHandler hata koduna göre cevaba çevirir. */
public class MailException extends RuntimeException {

    private final MailErrorCode errorCode;

    /** Verilen hata koduyla istisna oluşturur. */
    public MailException(MailErrorCode errorCode) {
        super(errorCode.name());
        this.errorCode = errorCode;
    }

    /** İstemciye dönecek hatanın kodu. */
    public MailErrorCode errorCode() {
        return errorCode;
    }
}
