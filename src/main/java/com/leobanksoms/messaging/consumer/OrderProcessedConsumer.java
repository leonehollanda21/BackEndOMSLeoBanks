package com.leobanksoms.messaging.consumer;

import com.leobanksoms.domain.model.OrderStatus;
import com.leobanksoms.messaging.event.OrderProcessedEvent;
import com.leobanksoms.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class OrderProcessedConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderProcessedConsumer.class);

    private final OrderService orderService;

    public OrderProcessedConsumer(OrderService orderService) {
        this.orderService = orderService;
    }

    @RabbitListener(queues = "${oms.rabbitmq.queue.order-processed}")
    public void consumeOrderProcessed(OrderProcessedEvent event) {
        log.info("[OMS] Recebido OrderProcessedEvent do Ledger: orderId={} | status={}",
                event.orderId(), event.status());

        try {
            OrderStatus newStatus = OrderStatus.valueOf(event.status());
            orderService.updateOrderStatus(event.orderId(), newStatus);
        } catch (IllegalArgumentException e) {
            log.error("[OMS] Status inválido recebido do Ledger: status={}", event.status());
        } catch (Exception e) {
            log.error("[OMS] Erro ao atualizar o status da ordem: orderId={} | erro={}", 
                      event.orderId(), e.getMessage(), e);
        }
    }
}
