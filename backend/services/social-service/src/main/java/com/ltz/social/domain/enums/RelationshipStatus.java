package com.ltz.social.domain.enums;

/** İsteği yapan kullanıcının bir başka hesapla ilişkisi (profil sayfasındaki düğmeler için). */
public enum RelationshipStatus {
    SELF,
    FRIEND,
    REQUEST_SENT,
    REQUEST_RECEIVED,
    BLOCKED,
    NONE
}
