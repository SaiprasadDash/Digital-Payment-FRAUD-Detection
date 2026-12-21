package com.banking.accountservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

@Service
@Slf4j
public class AccountEventConsumer {

    private AccountService accountService;

    /**
     * Consume transaction completed event from kafka
     * Credits Receiver Account
     * @param payload
     */
    @KafkaListener(topics = "transaction.completed")
    public void consumeTransactionCompleted(
            @Payload Map<String, Object> payload
    ){
        try{
            String reciverAccount = (String) payload.get("reciverAccountNumber");
            BigDecimal amount = (BigDecimal) payload.get("amount");

            log.info("Creading account: {} amount: {}", reciverAccount, amount);
            accountService.creditBalance(reciverAccount, amount);
        }
        catch (Exception e){
            log.error("Error Crediting account: {}", e.getMessage());
        }
    }

    /**
     * Consume the fraud detectedevent from kafka
     * Blocks the flagged account
     * @param payload
     */
    @KafkaListener(topics = "fraud.detected")
    public void consumeFraudDetected(
            @Payload Map<String, Object> payload
    ){
        try{
            String reciverAccount = (String) payload.get("accountNumber");
            log.info("Fraud detected - Blocking account: {}", reciverAccount);

            accountService.blockAccount(reciverAccount);
        }
        catch (Exception e){
            log.error("Error blocking account: {}", e.getMessage());
        }
    }
}
