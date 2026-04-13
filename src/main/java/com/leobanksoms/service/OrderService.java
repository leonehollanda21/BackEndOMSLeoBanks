package com.leobanksoms.service;

import com.leobanksoms.api.dto.CreateOrderRequest;
import com.leobanksoms.domain.model.Order;
import com.leobanksoms.messaging.event.OrderCreatedEvent;
import com.leobanksoms.messaging.publisher.OrderEventPublisher;
import com.leobanksoms.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Serviço de domínio do OMS — orquestra o fluxo de criação de ordem.
 *
 * FLUXO:
 *   1. Recebe o request validado do Controller
 *   2. Cria a entidade Order (status = PENDING_FUNDS)
 *   3. Persiste no PostgreSQL via JdbcTemplate (ultra-rápido)
 *   4. Publica OrderCreatedEvent no RabbitMQ (assíncrono)
 *   5. Retorna a ordem salva — resposta ao cliente em < 50ms
 *
 * O Ledger consumirá o evento e atualizará o status via outro endpoint.
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final OrderEventPublisher eventPublisher;

    public OrderService(OrderRepository orderRepository, OrderEventPublisher eventPublisher) {
        this.orderRepository = orderRepository;
        this.eventPublisher  = eventPublisher;
    }

    /**
     * Cria uma nova ordem de investimento e dispara o evento assíncrono.
     *
     * @param request DTO validado vindo do Controller.
     * @return Ordem persistida com status PENDING_FUNDS.
     */
    public Order createOrder(CreateOrderRequest request) {
        // 1. Criar entidade de domínio (status inicial = PENDING_FUNDS)
        Order order = Order.newOrder(
                request.accountId(),
                request.assetId(),
                request.quantity(),
                request.unitPrice(),
                request.orderType()
        );

        // 2. Persistir no banco — JDBC puro, sem overhead de ORM
        orderRepository.save(order);
        log.info("[OMS] Ordem salva no banco. id={} asset={} type={} status={}",
                order.getId(), order.getAssetId(), order.getOrderType(), order.getStatus());

        // 3. Publicar evento no RabbitMQ — Ledger irá validar saldo e confirmar/rejeitar
        OrderCreatedEvent event = OrderCreatedEvent.from(order);
        eventPublisher.publishOrderCreated(event);
        log.info("[OMS] Evento OrderCreated publicado. orderId={} eventId={}",
                order.getId(), event.eventId());

        return order;
    }

    /**
     * Busca ordens de um cliente com paginação.
     */
    public List<Order> getOrdersByAccount(UUID accountId, int page, int size) {
        int offset = page * size;
        return orderRepository.findByAccountId(accountId, size, offset);
    }

    /**
     * Busca uma ordem pelo ID.
     */
    public Order getOrderById(UUID orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new com.leobanksoms.exception.OrderNotFoundException(orderId));
    }

    /**
     * Atualiza o status da ordem (Chamado pelo consumer do Ledger).
     */
    public void updateOrderStatus(UUID orderId, com.leobanksoms.domain.model.OrderStatus status) {
        orderRepository.findById(orderId).ifPresent(order -> {
            orderRepository.updateStatus(orderId, status);
            log.info("[OMS] Status da ordem atualizado. orderId={} novoStatus={}", orderId, status);
        });
    }
}
