package com.banking.transactionservice.service;

import org.springframework.messaging.handler.annotation.Payload;

import java.util.Map;

public class TransactionEventConsumer {
    public void consumeVerificationRequired(
            @Payload Map<String, Object> payload
    ){
        
    }
}
