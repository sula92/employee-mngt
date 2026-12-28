package com.idet.employee.client;

import feign.FeignException;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.CompletableFuture;

@Component
public class DepartmentValidator {

    private final DepartmentClient departmentClient;

    public DepartmentValidator(DepartmentClient departmentClient) {
        this.departmentClient = departmentClient;
    }

    // @TimeLimiter only supports asynchronous return types, so the blocking Feign call runs on a virtual thread.
    // A timed-out call keeps its bulkhead permit until Feign itself finishes.
    @CircuitBreaker(name = "department-service", fallbackMethod = "departmentFallback")
    @RateLimiter(name = "department-service")
    @TimeLimiter(name = "department-service")
    @Bulkhead(name = "department-service")
    public CompletableFuture<Void> validate(String departmentId) {
        return CompletableFuture.runAsync(() -> departmentClient.getDepartment(departmentId),
                Thread::startVirtualThread);
    }

    // Resilience4j picks the fallback with the most specific exception type.
    CompletableFuture<Void> departmentFallback(String departmentId, FeignException.NotFound exception) {
        return CompletableFuture.failedFuture(exception);
    }

    CompletableFuture<Void> departmentFallback(String departmentId, RequestNotPermitted exception) {
        return CompletableFuture.failedFuture(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Too many department requests, try again later", exception));
    }

    CompletableFuture<Void> departmentFallback(String departmentId, Throwable exception) {
        return CompletableFuture.failedFuture(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Department service is unavailable", exception));
    }
}
