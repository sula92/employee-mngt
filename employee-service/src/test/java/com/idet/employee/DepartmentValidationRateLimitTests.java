package com.idet.employee;

import com.idet.employee.entity.Employee;
import com.idet.employee.repository.EmployeeRepository;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"resilience4j.ratelimiter.instances.department-service.limit-for-period=3",
                "resilience4j.ratelimiter.instances.department-service.limit-refresh-period=1m"})
@ActiveProfiles("test")
class DepartmentValidationRateLimitTests {

    private static final AtomicInteger departmentRequests = new AtomicInteger();
    private static final DisposableServer departmentService = HttpServer.create().host("127.0.0.1").port(0)
            .handle((request, response) -> {
                departmentRequests.incrementAndGet();
                return response.status(404).send();
            }).bindNow();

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

    @Test
    void rejectsExcessValidationCallsWithoutSavingOrCallingDepartmentService() throws Exception {
        employeeRepository.deleteAll();
        employeeRepository.save(Employee.builder().id("existing").firstName("Original").lastName("Employee")
                .email("original@example.com").departmentId("original").build());

        assertEquals(400, save("POST").statusCode());
        assertEquals(400, save("POST").statusCode());

        Bulkhead bulkhead = bulkheads.bulkhead("department-service");
        for (int i = 0; i < 10; i++) {
            bulkhead.acquirePermission();
        }
        assertEquals(503, save("POST").statusCode());
        for (int i = 0; i < 10; i++) {
            bulkhead.releasePermission();
        }

        HttpResponse<String> create = save("POST");
        HttpResponse<String> update = save("PUT");
        assertEquals(429, create.statusCode());
        assertEquals(429, update.statusCode());
        assertTrue(create.body().contains("Too many department requests"));
        HttpResponse<String> details = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/employees/existing/details"))
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(429, details.statusCode());
        assertEquals(2, departmentRequests.get());
        assertEquals(0, circuitBreakers.circuitBreaker("department-service").getMetrics().getNumberOfBufferedCalls());
        assertEquals(1, employeeRepository.count());
        Employee existing = employeeRepository.findById("existing").orElseThrow();
        assertEquals("Original", existing.getFirstName());
        assertEquals("original", existing.getDepartmentId());
    }

    private HttpResponse<String> save(String method) throws Exception {
        String path = method.equals("POST") ? "/employees" : "/employees/existing";
        String body = "{\"id\":\"new\",\"firstName\":\"Alex\",\"lastName\":\"Taylor\","
                + "\"email\":\"alex@example.com\",\"departmentId\":\"missing\"}";
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
