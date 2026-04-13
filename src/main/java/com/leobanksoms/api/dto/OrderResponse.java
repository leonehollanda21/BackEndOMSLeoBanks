package com.leobanksoms.api.dto;

import com.leobanksoms.domain.model.Order;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * DTO de saída da API — isola o modelo de domínio da camada HTTP.
 *
 * Usando Record para garantir imutabilidade e serialização JSON automática
 * sem precisar de anotações Jackson extras.
 */
public record OrderResponse(
        UUID id,
        UUID accountId,
        String assetId,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal totalAmount,
        String orderType,
        String status,
        OffsetDateTime createdAt
) {
    /**
     * Mapeia um Order de domínio para o DTO de resposta.
     */
    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getAccountId(),
                order.getAssetId(),
                order.getQuantity(),
                order.getUnitPrice(),
                order.getTotalAmount() != null
                        ? order.getTotalAmount()
                        : order.getQuantity().multiply(order.getUnitPrice()),
                order.getOrderType().name(),
                order.getStatus().name(),
                order.getCreatedAt()
        );
    }
}
