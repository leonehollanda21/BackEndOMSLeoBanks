package com.leobanksoms.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração da infraestrutura de mensageria com RabbitMQ.
 *
 * Topologia:
 *   [OMS] → (order-created-exchange) → [oms.queue.order-created] → [Ledger]
 *
 * Usa Direct Exchange para roteamento preciso por routing key.
 */
@Configuration
public class RabbitMQConfig {

    @Value("${oms.rabbitmq.exchange}")
    private String exchangeName;

    @Value("${oms.rabbitmq.queue.order-created}")
    private String orderCreatedQueue;

    @Value("${oms.rabbitmq.routing-key.order-created}")
    private String orderCreatedRoutingKey;

    @Value("${oms.rabbitmq.queue.order-processed}")
    private String orderProcessedQueue;

    @Value("${ledger.rabbitmq.exchange}")
    private String ledgerExchangeName;

    @Value("${ledger.rabbitmq.routing-key.order-processed}")
    private String orderProcessedRoutingKey;

    // ─────────────── Exchange ───────────────

    @Bean
    public DirectExchange omsExchange() {
        return ExchangeBuilder
                .directExchange(exchangeName)
                .durable(true)
                .build();
    }

    @Bean
    public TopicExchange ledgerExchange() {
        return ExchangeBuilder
                .topicExchange(ledgerExchangeName)
                .durable(true)
                .build();
    }

    // ─────────────── Queues ───────────────

    @Bean
    public Queue orderCreatedQueue() {
        return QueueBuilder
                .durable(orderCreatedQueue)
                .withArgument("x-message-ttl", 86_400_000)   // TTL: 24h
                .build();
    }

    @Bean
    public Queue orderProcessedQueue() {
        return QueueBuilder
                .durable(orderProcessedQueue)
                .build();
    }

    // ─────────────── Bindings ───────────────

    @Bean
    public Binding orderCreatedBinding(Queue orderCreatedQueue, DirectExchange omsExchange) {
        return BindingBuilder
                .bind(orderCreatedQueue)
                .to(omsExchange)
                .with(orderCreatedRoutingKey);
    }

    @Bean
    public Binding orderProcessedBinding() {
        return BindingBuilder
                .bind(orderProcessedQueue())
                .to(ledgerExchange())
                .with(orderProcessedRoutingKey);
    }

    // ─────────────── Serialização JSON ───────────────

    /**
     * Converte mensagens para/de JSON automaticamente via Jackson.
     * Dispensa serialização manual nos publishers/consumers.
     */
    @Bean
    public MessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jackson2JsonMessageConverter());
        return template;
    }
}
