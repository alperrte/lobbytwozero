package com.ltz.auth.domain.enums;

/** Steam kanıt token'ının hangi iş için verildiği; bir iş için verilen kanıt diğerinde geçmez. */
public enum SteamProofPurpose {
    /** Doğrulanmış SteamID ile yeni hesap açma hakkı. */
    REGISTRATION,
    /** Bekleyen Steam hesabının e-posta doğrulamasını yapanın SteamID'yi kontrol ettiğinin kanıtı. */
    EMAIL_VERIFICATION
}
