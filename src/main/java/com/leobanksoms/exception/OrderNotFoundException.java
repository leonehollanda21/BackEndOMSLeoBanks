package com.leobanksoms.exception;

import java.util.UUID;

/**
 * Exceção lançada quando uma ordem não é encontrada pelo ID.
 */
public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(UUID orderId) {
        super("Ordem não encontrada: " + orderId);
    }
}
