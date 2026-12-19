package com.resolveiq.ticketservice.config;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqConfig {

    public static final String EXCHANGE = "resolveiq.exchange";
    public static final String TRIAGE_QUEUE = "ticket.triage.queue";
    public static final String TRIAGE_ROUTING_KEY = "ticket.created";

    @Bean
    public DirectExchange resolveIqExchange() {
        return new DirectExchange(EXCHANGE);
    }

    @Bean
    public Queue triageQueue() {
        return QueueBuilder.durable(TRIAGE_QUEUE).build();
    }

    @Bean
    public Binding triageBinding(Queue triageQueue, DirectExchange resolveIqExchange) {
        return BindingBuilder.bind(triageQueue).to(resolveIqExchange).with(TRIAGE_ROUTING_KEY);
    }
}
