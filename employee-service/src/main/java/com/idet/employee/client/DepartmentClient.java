package com.idet.employee.client;

import feign.FeignException;

import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@FeignClient(name = "department-service")
public interface DepartmentClient {

    @CircuitBreaker(name = "department-service", fallbackMethod = "departmentFallback")
    @RateLimiter(name = "department-service")
    @Bulkhead(name = "department-service")
    @GetMapping("/departments/{departmentId}")
    void getDepartment(@PathVariable("departmentId") String departmentId);

    // Resilience4j picks the fallback with the most specific exception type.
    default void departmentFallback(String departmentId, FeignException.NotFound exception) {
        throw exception;
    }

    default void departmentFallback(String departmentId, RequestNotPermitted exception) {
        throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Too many department requests, try again later", exception);
    }

    default void departmentFallback(String departmentId, Throwable exception) {
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Department service is unavailable", exception);
    }
}
