package com.leobanksoms.messaging.publisher;

import com.leobanksoms.messaging.event.OrderCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Publisher responsável por despachar eventos do OMS para o RabbitMQ.
 *
 * Abstrai o RabbitTemplate do serviço de domínio — seguindo o princípio
 * de separação de responsabilidades entre domínio e infraestrutura.
 */
@Component
public class OrderEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    @Value("${oms.rabbitmq.exchange}")
    private String exchange;

    @Value("${oms.rabbitmq.routing-key.order-created}")
    private String orderCreatedRoutingKey;

    public OrderEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /**
     * Publica o evento de criação de ordem no RabbitMQ.
     *
     * A mensagem é serializada automaticamente para JSON
     * pelo Jackson2JsonMessageConverter configurado no RabbitMQConfig.
     *
     * @param event Evento imutável contendo os dados da ordem criada.
     */
    public void publishOrderCreated(OrderCreatedEvent event) {
        try {
            rabbitTemplate.convertAndSend(exchange, orderCreatedRoutingKey, event);
            log.debug("[OMS] Evento publicado. exchange={} routingKey={} eventId={}",
                    exchange, orderCreatedRoutingKey, event.eventId());
        } catch (Exception ex) {
            // Em produção: implementar retry policy / dead-letter queue
            log.error("[OMS] Falha ao publicar evento OrderCreated. orderId={} error={}",
                    event.orderId(), ex.getMessage(), ex);
            throw new RuntimeException("Falha na publicação do evento de ordem", ex);
        }
    }
}
