package com.ltz.auth.api.dto.response;

import java.util.List;

/** Kurtarma kodları yalnız bu yanıtta bir kez görünür; sunucuda yalnız özetleri tutulur. */
public record RecoveryCodesResponse(List<String> recoveryCodes) {

    /** Kurtarma kodu listesini değiştirilemez kopyayla saklar. */
    public RecoveryCodesResponse {
        recoveryCodes = List.copyOf(recoveryCodes);
    }

    /** Kurtarma kodları log'a düşmesin diye gizlenir. */
    @Override
    public String toString() {
        return "RecoveryCodesResponse[recoveryCodes=***]";
    }
}
