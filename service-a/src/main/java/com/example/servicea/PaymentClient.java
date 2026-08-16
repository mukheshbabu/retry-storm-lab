package com.example.servicea;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Service
public class PaymentClient {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(1))
            .build();

    @CircuitBreaker(
            name = "paymentService",
            fallbackMethod = "paymentFallback"
    )
    public String callPaymentService() throws Exception {

        System.out.println("Calling Service B...");

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8082/slow"))
                .timeout(Duration.ofSeconds(2))
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );

        return response.body();
    }

    public String paymentFallback(Throwable throwable) {

        System.out.println(
                "CIRCUIT BREAKER FALLBACK → "
                        + throwable.getClass().getSimpleName()
        );

        return "Payment service unavailable";
    }
}