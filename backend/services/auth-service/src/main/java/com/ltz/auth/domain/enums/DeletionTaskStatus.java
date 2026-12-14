package com.ltz.auth.domain.enums;

/** Tek bir servisin silme görevi: servis onaylayana kadar PENDING kalır ve yeniden denenir. */
public enum DeletionTaskStatus {
    PENDING,
    CONFIRMED
}
