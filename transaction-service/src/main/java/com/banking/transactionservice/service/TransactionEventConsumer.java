package com.banking.transactionservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@Slf4j
public class TransactionEventConsumer {
    public void consumeVerificationRequired(
            @Payload Map<String, Object> payload
    ){
        try {
            String transactionId = (String) payload.get("transactionId");
            String accountNumber = (String) payload.get("accountNumber");
            String reason = (String) payload.get("reason");

            log.info("Verification required - transaction: {}, reason: {}", transactionId, reason);


        }catch (Exception e){

        }
    }
}
