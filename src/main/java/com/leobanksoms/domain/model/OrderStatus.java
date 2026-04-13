package com.leobanksoms.domain.model;

/**
 * Enum de status do ciclo de vida de uma Ordem.
 *
 * PENDING_FUNDS  → Ordem criada, aguardando confirmação de saldo no Ledger.
 * CONFIRMED      → Ledger confirmou o débito; ordem pronta para execução.
 * REJECTED       → Ledger recusou (saldo insuficiente ou conta bloqueada).
 * EXECUTED       → Ordem executada na bolsa (B3).
 * CANCELLED      → Cancelada pelo cliente antes da execução.
 */
public enum OrderStatus {
    PENDING_FUNDS,
    CONFIRMED,
    REJECTED,
    EXECUTED,
    CANCELLED
}
