package pl.piomin.samples.springboot.tips.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.web.bind.annotation.*;
import pl.piomin.samples.springboot.tips.service.ResilienceService;

import java.util.concurrent.atomic.AtomicInteger;

@RestController
@RequestMapping("/resilience")
public class ResilienceController {

    private final ResilienceService service;

    public ResilienceController(ResilienceService service) {
        this.service = service;
    }

    @GetMapping("/retry")
    public String retry(@RequestParam(defaultValue = "2") int failures) {
        return service.callUnstableService(new AtomicInteger(), failures);
    }

    @GetMapping("/limit")
    public String limit(@RequestParam(defaultValue = "500") long millis) {
        return service.callWithReject(millis);
    }

    @ExceptionHandler(InvocationRejectedException.class)
    public ProblemDetail handleRejected(InvocationRejectedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
    }
}
