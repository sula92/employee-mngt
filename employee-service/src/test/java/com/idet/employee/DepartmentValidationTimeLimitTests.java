package com.idet.employee;

import com.idet.employee.entity.Employee;
import com.idet.employee.repository.EmployeeRepository;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"resilience4j.timelimiter.instances.department-service.timeout-duration=500ms",
                "spring.cloud.openfeign.client.config.department-service.readTimeout=10000"})
@ActiveProfiles("test")
class DepartmentValidationTimeLimitTests {

    // Responds successfully within the read timeout, so only the time limiter can fail the call.
    private static final DisposableServer departmentService = HttpServer.create().host("127.0.0.1").port(0)
            .handle((request, response) -> response.sendString(
                    Mono.delay(Duration.ofSeconds(3)).thenReturn("{}")))
            .bindNow();

    @LocalServerPort
    private int port;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private CircuitBreakerRegistry circuitBreakers;

    @Autowired
    private BulkheadRegistry bulkheads;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.enabled", () -> true);
        registry.add("spring.cloud.discovery.client.simple.instances.department-service[0].uri",
                () -> "http://localhost:" + departmentService.port());
    }

    @AfterAll
    static void stopDepartmentService() {
        departmentService.disposeNow();
    }

    @BeforeEach
    void reset() {
        employeeRepository.deleteAll();
        circuitBreakers.circuitBreaker("department-service").reset();
    }

    @Test
    void failsDetailsLookupThatExceedsTheTimeLimitAndReleasesTheBulkhead() throws Exception {
        employeeRepository.save(Employee.builder().id("emp-1").firstName("Alex").lastName("Taylor")
                .email("alex@example.com").departmentId("engineering").build());
        Bulkhead bulkhead = bulkheads.bulkhead("department-service");
        int availableBefore = bulkhead.getMetrics().getAvailableConcurrentCalls();

        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/employees/emp-1/details"))
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertEquals(503, response.statusCode());
        assertTrue(response.body().contains("Department service is unavailable"));
        assertEquals(1, circuitBreakers.circuitBreaker("department-service").getMetrics().getNumberOfFailedCalls());
        assertTrue(bulkhead.getMetrics().getAvailableConcurrentCalls() >= availableBefore);
    }

    @Test
    void failsValidationThatExceedsTheTimeLimitWithoutSaving() throws Exception {
        String body = "{\"id\":\"emp-1\",\"firstName\":\"Alex\",\"lastName\":\"Taylor\","
                + "\"email\":\"alex@example.com\",\"departmentId\":\"engineering\"}";
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/employees"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());

        assertEquals(503, response.statusCode());
        assertTrue(response.body().contains("Department service is unavailable"));
        assertEquals(1, circuitBreakers.circuitBreaker("department-service").getMetrics().getNumberOfFailedCalls());
        assertEquals(0, employeeRepository.count());
    }
}
