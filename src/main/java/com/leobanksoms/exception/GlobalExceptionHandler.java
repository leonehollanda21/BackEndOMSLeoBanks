package com.leobanksoms.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Handler global de exceções — transforma erros em respostas HTTP padronizadas.
 *
 * Evita que stack traces vazem para o cliente e garante
 * respostas consistentes em toda a API.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // ─── 404 — Ordem não encontrada ───────────────────────────────────────────

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleOrderNotFound(OrderNotFoundException ex) {
        log.warn("[OMS] {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(errorBody(
                HttpStatus.NOT_FOUND.value(),
                "ORDER_NOT_FOUND",
                ex.getMessage()
        ));
    }

    // ─── 400 — Falha de validação de input (Bean Validation) ─────────────────

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        FieldError::getDefaultMessage,
                        (msg1, msg2) -> msg1
                ));

        log.warn("[OMS] Falha de validação: {}", errors);
        return ResponseEntity.badRequest().body(Map.of(
                "timestamp",  OffsetDateTime.now().toString(),
                "status",     400,
                "error",      "VALIDATION_ERROR",
                "violations", errors
        ));
    }

    // ─── 500 — Erro interno ───────────────────────────────────────────────────

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneric(Exception ex) {
        log.error("[OMS] Erro interno não tratado: {}", ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorBody(
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                "INTERNAL_SERVER_ERROR",
                "Ocorreu um erro interno. Contate o suporte."
        ));
    }

    // ─────────────── Helper ───────────────

    private Map<String, Object> errorBody(int status, String error, String message) {
        return Map.of(
                "timestamp", OffsetDateTime.now().toString(),
                "status",    status,
                "error",     error,
                "message",   message
        );
    }
}
