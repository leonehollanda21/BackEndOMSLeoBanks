package com.leobanksoms.api.dto;

import com.leobanksoms.domain.model.OrderType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * DTO de entrada para criação de uma nova ordem de investimento.
 * Validado pelo Bean Validation antes de chegar no serviço.
 */
public record CreateOrderRequest(

        @NotNull(message = "accountId é obrigatório")
        UUID accountId,

        @NotBlank(message = "assetId é obrigatório")
        @Size(max = 20, message = "assetId deve ter no máximo 20 caracteres")
        String assetId,

        @NotNull(message = "quantity é obrigatório")
        @DecimalMin(value = "0.00000001", message = "quantity deve ser maior que zero")
        BigDecimal quantity,

        @NotNull(message = "unitPrice é obrigatório")
        @DecimalMin(value = "0.01", message = "unitPrice deve ser maior que zero")
        BigDecimal unitPrice,

        @NotNull(message = "orderType é obrigatório (BUY ou SELL)")
        OrderType orderType
) {}
