package com.idet.employee.client;

import com.idet.employee.dto.DepartmentDTO;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

@Component
public class DepartmentDetailsClient {

    private final WebClient departmentWebClient;

    public DepartmentDetailsClient(WebClient.Builder webClientBuilder) {
        this.departmentWebClient = webClientBuilder.baseUrl("http://department-service").build();
    }

    @CircuitBreaker(name = "department-service", fallbackMethod = "departmentFallback")
    @RateLimiter(name = "department-service")
    @TimeLimiter(name = "department-service")
    @Bulkhead(name = "department-service")
    public Mono<DepartmentDTO> getDepartment(String departmentId) {
        return departmentWebClient.get()
                .uri("/departments/{departmentId}", departmentId)
                .retrieve()
                .bodyToMono(DepartmentDTO.class);
    }

    // Resilience4j picks the fallback with the most specific exception type.
    Mono<DepartmentDTO> departmentFallback(String departmentId, WebClientResponseException.NotFound exception) {
        return Mono.error(exception);
    }

    Mono<DepartmentDTO> departmentFallback(String departmentId, RequestNotPermitted exception) {
        return Mono.error(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Too many department requests, try again later", exception));
    }

    Mono<DepartmentDTO> departmentFallback(String departmentId, Throwable exception) {
        return Mono.error(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Department service is unavailable", exception));
    }
}
