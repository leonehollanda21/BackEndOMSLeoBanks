package com.leobanksoms.api.controller;

import com.leobanksoms.api.dto.CreateOrderRequest;
import com.leobanksoms.api.dto.OrderResponse;
import com.leobanksoms.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Controller REST para o domínio de Ordens de Investimento.
 *
 * Porta de entrada da API do OMS.
 * Responsabilidade exclusiva: receber HTTP, delegar ao serviço, responder.
 */
@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders", description = "Gerenciamento de ordens de compra e venda de ativos financeiros")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * POST /api/orders
     *
     * Recebe a intenção de compra/venda de um ativo.
     * → Persiste com status PENDING_FUNDS
     * → Dispara OrderCreatedEvent no RabbitMQ (Ledger valida o saldo)
     * → Responde com HTTP 201 e a ordem criada
     */
    @PostMapping
    @Operation(
            summary     = "Criar nova ordem",
            description = "Registra uma ordem de compra ou venda de ativo financeiro. " +
                          "A ordem é criada com status PENDING_FUNDS e um evento " +
                          "assíncrono é disparado para o Ledger validar o saldo."
    )
    public ResponseEntity<OrderResponse> createOrder(@RequestBody @Valid CreateOrderRequest request) {
        var order    = orderService.createOrder(request);
        var response = OrderResponse.from(order);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * GET /api/orders/{orderId}
     *
     * Consulta detalhes de uma ordem pelo ID.
     */
    @GetMapping("/{orderId}")
    @Operation(summary = "Buscar ordem por ID")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable UUID orderId) {
        var order = orderService.getOrderById(orderId);
        return ResponseEntity.ok(OrderResponse.from(order));
    }

    /**
     * GET /api/orders/account/{accountId}?page=0&size=20
     *
     * Lista as ordens de uma conta com paginação simples.
     */
    @GetMapping("/account/{accountId}")
    @Operation(
            summary     = "Listar ordens de uma conta",
            description = "Retorna as ordens de um cliente, paginadas por data de criação (mais recentes primeiro)."
    )
    public ResponseEntity<List<OrderResponse>> getOrdersByAccount(
            @PathVariable UUID accountId,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        var orders = orderService.getOrdersByAccount(accountId, page, size)
                .stream()
                .map(OrderResponse::from)
                .toList();
        return ResponseEntity.ok(orders);
    }
}
