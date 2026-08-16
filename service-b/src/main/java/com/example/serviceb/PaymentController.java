package com.example.serviceb;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.atomic.AtomicInteger;

@RestController
public class PaymentController {

    private final AtomicInteger requestCount = new AtomicInteger(0);
    private final AtomicInteger activeRequests = new AtomicInteger(0);

    @GetMapping("/slow")
    public String slow() throws InterruptedException {

        int requestNumber = requestCount.incrementAndGet();
        int active = activeRequests.incrementAndGet();

        long start = System.currentTimeMillis();

        System.out.println(
                "START request #" + requestNumber
                        + " | active=" + active
        );

        try {
            Thread.sleep(5000);

            return "Payment successful";

        } finally {

            long duration =
                    System.currentTimeMillis() - start;

            active = activeRequests.decrementAndGet();

            System.out.println(
                    "END request #" + requestNumber
                            + " | duration=" + duration + "ms"
                            + " | active=" + active
            );
        }
    }

    @GetMapping("/stats")
    public String stats() {
        return "Requests received by Service B: "
                + requestCount.get()
                + ", Active requests: "
                + activeRequests.get();
    }
}