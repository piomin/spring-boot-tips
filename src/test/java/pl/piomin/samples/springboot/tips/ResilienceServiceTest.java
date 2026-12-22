package pl.piomin.samples.springboot.tips;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.resilience.InvocationRejectedException;
import pl.piomin.samples.springboot.tips.service.ResilienceService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ResilienceServiceTest {

    @Autowired
    private ResilienceService service;

    @BeforeEach
    void setUp() {
        service.resetMaxConcurrentCalls();
    }

    @Test
    void retryUntilSuccess() {
        AtomicInteger attempts = new AtomicInteger();
        String result = service.callUnstableService(attempts, 2);
        assertEquals("OK after 3 attempt(s)", result);
        assertEquals(3, attempts.get());
    }

    @Test
    void retryExhausted() {
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(Exception.class, () -> service.callUnstableService(attempts, 10));
        // 1 initial call + 3 retries
        assertEquals(4, attempts.get());
    }

    @Test
    void nonRetryableExceptionIsNotRetried() {
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(IllegalArgumentException.class, () -> service.callWithNonRetryableError(attempts));
        assertEquals(1, attempts.get());
    }

    @Test
    void retryTemplate() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        assertEquals("OK after 2 attempt(s)", service.callWithRetryTemplate(attempts, 1));
        assertEquals(2, attempts.get());
    }

    @Test
    void concurrencyLimitRejects() throws Exception {
        List<Object> results = runConcurrently(5, () -> service.callWithReject(500));
        long rejected = results.stream().filter(InvocationRejectedException.class::isInstance).count();
        long succeeded = results.stream().filter("done"::equals).count();
        assertEquals(2, succeeded);
        assertEquals(3, rejected);
        assertEquals(2, service.maxConcurrentCalls());
    }

    @Test
    void concurrencyLimitBlocks() throws Exception {
        List<Object> results = runConcurrently(5, () -> service.callWithBlock(100));
        assertTrue(results.stream().allMatch("done"::equals));
        assertEquals(2, service.maxConcurrentCalls());
    }

    private List<Object> runConcurrently(int threads, java.util.concurrent.Callable<String> call) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        return call.call();
                    } catch (InvocationRejectedException e) {
                        return e;
                    }
                }));
            }
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> f : futures) {
                try {
                    results.add(f.get());
                } catch (ExecutionException e) {
                    throw new AssertionError(e.getCause());
                }
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }
}
