package com.resolveiq.ticketservice.config;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqConfig {

    public static final String EXCHANGE = "resolveiq.exchange";
    public static final String TRIAGE_QUEUE = "ticket.triage.queue";
    public static final String TRIAGE_ROUTING_KEY = "ticket.created";
    public static final String EMAIL_QUEUE = "ticket.email.queue";
    public static final String EMAIL_ROUTING_KEY = "ticket.email";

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

    @Bean
    public Queue emailQueue() {
        return QueueBuilder.durable(EMAIL_QUEUE).build();
    }

    @Bean
    public Binding emailBinding(Queue emailQueue, DirectExchange resolveIqExchange) {
        return BindingBuilder.bind(emailQueue).to(resolveIqExchange).with(EMAIL_ROUTING_KEY);
    }
}
