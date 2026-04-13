package com.leobanksoms.messaging.event;

import java.util.UUID;

/**
 * Evento consumido do Ledger indicando se a ordem foi processada
 * (saldo aprovado e descontado) ou rejeitada (saldo insuficiente).
 */
public record OrderProcessedEvent(
        UUID orderId,
        UUID accountId,
        String status
) {}
