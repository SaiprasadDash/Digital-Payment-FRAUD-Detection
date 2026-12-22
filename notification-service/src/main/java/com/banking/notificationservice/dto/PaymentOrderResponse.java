package com.banking.notificationservice.dto;

import com.banking.notificationservice.entity.PaymentStatus;

import java.math.BigDecimal;

public class PaymentOrderResponse {

    private String paymentId;
    private String razorpayOrderId;
    private BigDecimal amount;
    private String currency;
    private String status;
    private String razorpayKeyId;
}
