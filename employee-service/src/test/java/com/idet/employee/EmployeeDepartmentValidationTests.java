package com.idet.employee;

import com.idet.employee.entity.Employee;
import com.idet.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class EmployeeDepartmentValidationTests {

    private static final DisposableServer departmentService = HttpServer.create().host("127.0.0.1").port(0)
            .handle((request, response) -> {
                if (request.method().name().equals("GET") && request.uri().equals("/departments/engineering")) {
                    return response.header("Content-Type", "application/json")
                            .sendString(Mono.just("{\"id\":\"engineering\",\"departmentName\":\"Engineering\"}"));
                }
                if (request.uri().equals("/departments/empty")) {
                    return response.status(200).send();
                }
                return response.status(request.uri().equals("/departments/missing") ? 404 : 503).send();
            }).bindNow();

    @LocalServerPort
    private int port;

    @Autowired
    private EmployeeRepository employeeRepository;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.enabled", () -> true);
        registry.add("spring.cloud.discovery.client.simple.instances.department-service[0].uri",
                () -> "http://localhost:" + departmentService.port());
    }

    @BeforeEach
    void clearEmployees() {
        employeeRepository.deleteAll();
    }

    @AfterAll
    static void stopDepartmentService() {
        departmentService.disposeNow();
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT"})
    void savesWithAnExistingDepartment(String method) throws Exception {
        prepareUpdate(method);
        HttpResponse<String> response = save(method, " engineering ");
        assertEquals(method.equals("POST") ? 201 : 200, response.statusCode());
        assertEquals(1, employeeRepository.count());
        assertEquals("engineering", employeeRepository.findById("emp-1").orElseThrow().getDepartmentId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT"})
    void rejectsAnUnknownDepartmentWithoutWriting(String method) throws Exception {
        prepareUpdate(method);
        HttpResponse<String> response = save(method, "missing");
        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("Department not found: missing"));
        assertUnchanged(method);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT"})
    void doesNotWriteWhenDepartmentServiceFails(String method) throws Exception {
        prepareUpdate(method);
        assertEquals(500, save(method, "unavailable").statusCode());
        assertUnchanged(method);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT"})
    void rejectsABlankDepartmentWithoutWriting(String method) throws Exception {
        prepareUpdate(method);
        assertEquals(400, save(method, " ").statusCode());
        assertUnchanged(method);
    }

    @Test
    void returnsEmployeeWithDepartmentDetails() throws Exception {
        createEmployee("engineering");
        HttpResponse<String> response = get("/employees/emp-1/details");
        assertEquals(200, response.statusCode());
        assertEquals("{\"employee\":{\"id\":\"emp-1\",\"firstName\":\"Alex\",\"lastName\":\"Taylor\","
                + "\"email\":\"alex@example.com\",\"departmentId\":\"engineering\"},"
                + "\"department\":{\"id\":\"engineering\",\"departmentName\":\"Engineering\"}}", response.body());
    }

    @Test
    void returnsNotFoundForUnknownEmployee() throws Exception {
        assertEquals(404, get("/employees/missing/details").statusCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "unavailable", "empty"})
    void doesNotReturnPartialDetailsWhenDepartmentLookupFails(String departmentId) throws Exception {
        createEmployee(departmentId);
        assertEquals(500, get("/employees/emp-1/details").statusCode());
    }

    @Test
    void keepsExistingEmployeeResponseUnchanged() throws Exception {
        createEmployee("engineering");
        HttpResponse<String> response = get("/employees/emp-1");
        assertEquals(200, response.statusCode());
        assertEquals("{\"id\":\"emp-1\",\"firstName\":\"Alex\",\"lastName\":\"Taylor\","
                + "\"email\":\"alex@example.com\",\"departmentId\":\"engineering\"}", response.body());
    }

    private void createEmployee(String departmentId) {
        employeeRepository.save(Employee.builder().id("emp-1").firstName("Alex").lastName("Taylor")
                .email("alex@example.com").departmentId(departmentId).build());
    }

    private HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private void prepareUpdate(String method) {
        if (method.equals("PUT")) {
            employeeRepository.save(Employee.builder().id("emp-1")
                    .firstName("Original").lastName("Employee").email("original@example.com")
                    .departmentId("original").build());
        }
    }

    private void assertUnchanged(String method) {
        assertEquals(method.equals("POST") ? 0 : 1, employeeRepository.count());
        if (method.equals("PUT")) {
            Employee employee = employeeRepository.findById("emp-1").orElseThrow();
            assertEquals("original", employee.getDepartmentId());
            assertEquals("Original", employee.getFirstName());
            assertEquals("Employee", employee.getLastName());
            assertEquals("original@example.com", employee.getEmail());
        }
    }

    private HttpResponse<String> save(String method, String departmentId) throws Exception {
        String body = "{\"id\":\"emp-1\",\"firstName\":\"Alex\",\"lastName\":\"Taylor\","
                + "\"email\":\"alex@example.com\",\"departmentId\":\"" + departmentId + "\"}";
        String path = method.equals("POST") ? "/employees" : "/employees/emp-1";
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
