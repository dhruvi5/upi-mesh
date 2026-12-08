package com.dhruvi.upimesh.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Demo request: "the phone deviceId creates a payment while offline". */
public record InjectRequest(
        @NotBlank String deviceId,
        @NotBlank String senderVpa,
        @NotBlank String receiverVpa,
        @NotNull @DecimalMin(value = "0.01") BigDecimal amount) {
}
