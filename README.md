# Retry Storm Lab

A hands-on distributed-systems experiment to understand how seemingly helpful resilience mechanisms can contribute to cascading failures.

The project simulates a simple microservices architecture:

```text
Client → Service A → Service B
```

Service B can be deliberately slowed down or made unavailable so that we can observe:

- Timeouts
- Retry amplification
- Exponential backoff
- Jitter
- Circuit breakers
- Fail-fast behavior
- Circuit recovery

The goal is not just to read about these concepts, but to reproduce and observe their behavior locally.

---

## Architecture

```text
                    ┌─────────────────┐
                    │     Client      │
                    └────────┬────────┘
                             │
                             ▼
                    ┌───────────────────┐
                    │    Service A      │
                    │    Port 8081      │
                    │                   │
                    │ Timeout           │
                    │ Retry             │
                    │ Backoff + Jitter  │
                    │ Circuit Breaker   │
                    └────────┬──────────┘
                             │ HTTP
                             ▼
                    ┌─────────────────┐
                    │    Service B    │
                    │    Port 8082    │
                    │                 │
                    │ Artificial Delay│
                    └─────────────────┘
```

---

## Technology Stack

- Java 21
- Spring Boot 4.1.0
- Spring MVC
- Maven
- Resilience4j
- Java `HttpClient`
- macOS / Apple Silicon

---

## Project Structure

```text
retry-storm-lab/
│
├── service-a/
│   ├── src/
│   ├── pom.xml
│   └── ...
│
├── service-b/
│   ├── src/
│   ├── pom.xml
│   └── ...
│
└── README.md
```

---

# Running the Project

## 1. Start Service B

Open Terminal 1:

```bash
cd service-b
./mvnw spring-boot:run
```

Service B runs on:

```text
http://localhost:8082
```

Test it:

```bash
curl http://localhost:8082/slow
```

---

## 2. Start Service A

Open Terminal 2:

```bash
cd service-a
./mvnw spring-boot:run
```

Service A runs on:

```text
http://localhost:8081
```

Test it:

```bash
curl http://localhost:8081/call
```

---

# Experiments

## 1. Timeout

Service B intentionally takes longer to respond than Service A's timeout.

Example:

```text
Service B delay = 5 seconds
Service A timeout = 2 seconds
```

Run:

```bash
time curl http://localhost:8081/call
```

Expected behavior:

```text
Service A
    ↓
Service B
    ↓
5 second delay
    ↓
2 second timeout
    ↓
Request fails
```

### Key learning

A dependency does not have to be completely down to be unavailable.

A service can be running and accepting requests while still being effectively unavailable to its caller because it is too slow.

---

## 2. Retry Amplification

With multiple retry attempts, one logical request can become several physical requests.

Example:

```text
User request
     │
     ├── Attempt 1 ❌
     ├── Attempt 2 ❌
     └── Attempt 3 ❌
```

Generate concurrent traffic:

```bash
for i in {1..20}; do
  curl -s http://localhost:8081/call &
done
wait
```

In one experiment:

```text
Original requests: 20
Requests received by Service B: 60
```

### Key learning

Retries can amplify downstream traffic during exactly the period when a dependency may already be struggling.

---

## 3. Exponential Backoff

Instead of immediately retrying, introduce increasing delays:

```text
Attempt 1
   ↓
wait 1 second
   ↓
Attempt 2
   ↓
wait 2 seconds
   ↓
Attempt 3
```

Conceptually:

```text
1s → 2s → 4s → 8s
```

The goal is to give the struggling dependency time to recover instead of immediately sending more traffic.

---

## 4. Jitter

Exponential backoff alone can still create synchronized retries.

If thousands of clients all wait exactly 2 seconds, they can retry at almost the same time.

Jitter adds randomness:

```text
Client A → 1.2 seconds
Client B → 1.7 seconds
Client C → 1.4 seconds
Client D → 1.9 seconds
```

One actual experiment produced:

```text
Attempt 1 → wait 1260 ms
Attempt 2 → wait 2436 ms
```

### Key learning

- Backoff reduces retry pressure.
- Jitter reduces retry synchronization.

---

## 5. Circuit Breaker

The next question was:

> If a dependency is clearly unhealthy, why keep calling it?

A circuit breaker changes the behavior after repeated failures.

The circuit has three primary states:

```text
CLOSED
   │
   │ repeated failures
   ▼
OPEN
   │
   │ wait
   ▼
HALF-OPEN
   │
   ├── success ──→ CLOSED
   │
   └── failure ──→ OPEN
```

This project uses Resilience4j.

Example configuration:

```properties
resilience4j.circuitbreaker.instances.paymentService.failure-rate-threshold=50
resilience4j.circuitbreaker.instances.paymentService.minimum-number-of-calls=4
resilience4j.circuitbreaker.instances.paymentService.sliding-window-size=4
resilience4j.circuitbreaker.instances.paymentService.wait-duration-in-open-state=10s
resilience4j.circuitbreaker.instances.paymentService.permitted-number-of-calls-in-half-open-state=2
```

---

## 6. Fail Fast

When the circuit is OPEN, requests are rejected without attempting to contact Service B.

Two different failures were observed during the experiment.

### Dependency timeout

```text
HttpTimeoutException
```

This means Service A actually called Service B and the request timed out.

### Circuit open

```text
CallNotPermittedException
```

This means the circuit was OPEN and the request was rejected before contacting Service B.

The behavior changes from:

```text
Request
   ↓
wait for downstream timeout
   ↓
failure
```

to:

```text
Request
   ↓
Circuit OPEN
   ↓
fail immediately
```

### Key learning

The circuit breaker protects the caller from repeatedly waiting on an unhealthy dependency.

---

## 7. Recovery

Once Service B becomes healthy again, the circuit can test the dependency.

The recovery flow is:

```text
OPEN
  │
  │ wait
  ▼
HALF-OPEN
  │
  │ test request
  ▼
Service B healthy
  │
  ▼
CLOSED
```

During the experiment, Service B was restored to a response time within Service A's timeout.

The request eventually returned:

```text
Payment successful
```

This demonstrated the complete circuit-breaker lifecycle.

---

# Observations

### Retry amplification

```text
20 original requests
        ↓
multiple attempts
        ↓
60 downstream requests observed
```

### Jitter

Actual observed retry delays included:

```text
1260 ms
2436 ms
```

### Circuit breaker

Observed lifecycle:

```text
CLOSED
   ↓
OPEN
   ↓
HALF-OPEN
   ↓
CLOSED
```

### Fail-fast behavior

Once the circuit was OPEN, calls produced:

```text
CallNotPermittedException
```

instead of repeatedly waiting for the downstream timeout.

---

# Key Lessons

### 1. A running service can still be unavailable

A dependency that takes longer than the caller's timeout can be effectively unavailable even if it is healthy from its own perspective.

### 2. Retries can amplify failures

Retries increase downstream traffic during precisely the period when a dependency may already be struggling.

### 3. Backoff reduces pressure

Increasing the delay between attempts gives dependencies time to recover.

### 4. Jitter prevents synchronized retries

Randomized delays reduce the probability of many clients retrying at the same moment.

### 5. Circuit breakers prevent repeated calls

When a dependency is clearly unhealthy, failing fast can protect the caller and the rest of the system.

### 6. Resilience mechanisms interact

Timeouts, retries, backoff, jitter and circuit breakers should not be designed independently.

Their combined behavior determines how the system behaves under failure.

---

# Failure Flow

The complete experiment can be summarized as:

```text
                 Dependency slowdown
                         │
                         ▼
                      Timeout
                         │
                         ▼
                       Retry
                         │
                         ▼
                 Retry amplification
                         │
                         ▼
                 Exponential backoff
                         │
                         ▼
                       Jitter
                         │
                         ▼
                Repeated failures
                         │
                         ▼
                  Circuit OPEN
                         │
                         ▼
                    Fail fast
                         │
                         ▼
                    HALF-OPEN
                         │
                  ┌──────┴──────┐
                  │             │
               Success       Failure
                  │             │
                  ▼             ▼
               CLOSED          OPEN
```

## License

This project is licensed under the MIT License. See the [LICENSE](LICENSE) file for details.
