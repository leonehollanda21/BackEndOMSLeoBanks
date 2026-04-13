package com.leobanksoms.messaging.event;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Contrato assíncrono disparado no RabbitMQ após a criação de uma ordem.
 *
 * Usa Java Record (imutável por padrão) — garante que nenhum consumer
 * altere os dados do evento no meio do processamento.
 *
 * Consumido pelo Ledger para: validar saldo e debitar a conta do cliente.
 *
 * @param eventId     UUID único do evento (para idempotência no consumer)
 * @param orderId     ID da ordem que originou o evento
 * @param accountId   Conta do cliente que deve ser debitada
 * @param assetId     Ativo financeiro comprado/vendido
 * @param quantity    Quantidade de ativos
 * @param unitPrice   Preço unitário no momento da ordem
 * @param totalAmount Valor total a debitar/creditar
 * @param orderType   "BUY" ou "SELL"
 */
public record OrderCreatedEvent(
        UUID eventId,
        UUID orderId,
        UUID accountId,
        String assetId,
        java.math.BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal totalAmount,
        String orderType
) {
    /**
     * Factory method para criar o evento a partir de uma Order,
     * gerando automaticamente um eventId único para rastreabilidade.
     */
    public static OrderCreatedEvent from(com.leobanksoms.domain.model.Order order) {
        return new OrderCreatedEvent(
                UUID.randomUUID(),
                order.getId(),
                order.getAccountId(),
                order.getAssetId(),
                order.getQuantity(),
                order.getUnitPrice(),
                order.getQuantity().multiply(order.getUnitPrice()),
                order.getOrderType().name()
        );
    }
}
