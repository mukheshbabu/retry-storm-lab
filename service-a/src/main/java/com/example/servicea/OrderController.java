package com.example.servicea;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {

    private final PaymentClient paymentClient;

    public OrderController(PaymentClient paymentClient) {
        this.paymentClient = paymentClient;
    }

    @GetMapping("/call")
    public String callPaymentService() {
        try {
            return paymentClient.callPaymentService();
        } catch (Exception e) {
            return "Unexpected error";
        }
    }
}