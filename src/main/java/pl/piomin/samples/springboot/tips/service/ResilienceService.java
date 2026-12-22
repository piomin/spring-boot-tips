package pl.piomin.samples.springboot.tips.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class ResilienceService {

    private static final Logger LOG = LoggerFactory.getLogger(ResilienceService.class);

    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger maxRunning = new AtomicInteger();

    /**
     * Declarative retry: up to 3 retries with exponential backoff (50ms, 100ms, 200ms).
     */
    @Retryable(includes = IllegalStateException.class, maxRetries = 3, delay = 50, multiplier = 2)
    public String callUnstableService(AtomicInteger attempts, int failures) {
        return unstableCall(attempts, failures);
    }

    /**
     * Only IllegalStateException is retried, any other exception is propagated immediately.
     */
    @Retryable(includes = IllegalStateException.class, maxRetries = 3, delay = 10)
    public String callWithNonRetryableError(AtomicInteger attempts) {
        attempts.incrementAndGet();
        throw new IllegalArgumentException("Bad request - retrying will not help");
    }

    /**
     * Programmatic retry with the RetryTemplate from spring-core.
     */
    public String callWithRetryTemplate(AtomicInteger attempts, int failures) throws Exception {
        RetryPolicy policy = RetryPolicy.builder()
                .includes(IllegalStateException.class)
                .maxRetries(3)
                .delay(Duration.ofMillis(10))
                .build();
        return new RetryTemplate(policy).execute(() -> unstableCall(attempts, failures));
    }

    /**
     * At most 2 concurrent calls, further calls are rejected with InvocationRejectedException.
     */
    @ConcurrencyLimit(value = 2, policy = ConcurrencyLimit.ThrottlePolicy.REJECT)
    public String callWithReject(long millis) {
        return slowCall(millis);
    }

    /**
     * At most 2 concurrent calls, further calls wait until a slot is released.
     */
    @ConcurrencyLimit(2)
    public String callWithBlock(long millis) {
        return slowCall(millis);
    }

    public int maxConcurrentCalls() {
        return maxRunning.get();
    }

    public void resetMaxConcurrentCalls() {
        maxRunning.set(0);
    }

    private String unstableCall(AtomicInteger attempts, int failures) {
        int attempt = attempts.incrementAndGet();
        LOG.info("Calling unstable service: attempt={}", attempt);
        if (attempt <= failures) {
            throw new IllegalStateException("Service unavailable, attempt " + attempt);
        }
        return "OK after " + attempt + " attempt(s)";
    }

    private String slowCall(long millis) {
        int current = running.incrementAndGet();
        maxRunning.accumulateAndGet(current, Math::max);
        try {
            Thread.sleep(millis);
            return "done";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } finally {
            running.decrementAndGet();
        }
    }
}
