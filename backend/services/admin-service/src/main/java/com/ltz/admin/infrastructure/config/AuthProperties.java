package com.ltz.admin.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;

/** Auth Service'in servis token sözleşmesi; değerler Auth ile ortak ENV'den gelir. */
@Validated
@ConfigurationProperties("ltz.admin.auth")
public record AuthProperties(@NotBlank String jwksUri, @NotBlank String issuer, @NotBlank String serviceAudience) {
}
