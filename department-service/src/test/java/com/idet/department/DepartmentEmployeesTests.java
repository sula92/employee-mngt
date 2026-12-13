package com.idet.department;

import com.idet.department.entity.Department;
import com.idet.department.repository.DepartmentRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DepartmentEmployeesTests {

    private static final DisposableServer employeeService = HttpServer.create().host("127.0.0.1").port(0)
            .handle((request, response) -> {
                String path = request.uri();
                if (path.equals("/employees/department/engineering")) {
                    return response.header("Content-Type", "application/json")
                            .sendString(Mono.just("[{\"id\":\"emp-1\",\"firstName\":\"Alex\","
                                    + "\"lastName\":\"Taylor\",\"email\":\"alex@example.com\","
                                    + "\"departmentId\":\"engineering\"},"
                                    + "{\"id\":\"emp-2\",\"firstName\":\"Sam\","
                                    + "\"lastName\":\"Lee\",\"email\":\"sam@example.com\","
                                    + "\"departmentId\":\"engineering\"}]"));
                }
                if (path.equals("/employees/department/empty")) {
                    return response.header("Content-Type", "application/json").sendString(Mono.just("[]"));
                }
                return response.status(503).send();
            }).bindNow();

    @LocalServerPort
    private int port;

    @Autowired
    private DepartmentRepository departmentRepository;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.enabled", () -> true);
        registry.add("spring.cloud.discovery.client.simple.instances.employee-service[0].uri",
                () -> "http://localhost:" + employeeService.port());
    }

    @BeforeEach
    void createDepartments() {
        departmentRepository.deleteAll();
        departmentRepository.save(Department.builder().id("engineering").departmentName("Engineering").build());
        departmentRepository.save(Department.builder().id("empty").departmentName("Empty").build());
        departmentRepository.save(Department.builder().id("unavailable").departmentName("Unavailable").build());
    }

    @AfterAll
    static void stopEmployeeService() {
        employeeService.disposeNow();
    }

    @Test
    void returnsEmployeesFromEmployeeService() throws Exception {
        HttpResponse<String> response = get("/departments/engineering/employees");
        assertEquals(200, response.statusCode());
        assertEquals("[{\"id\":\"emp-1\",\"firstName\":\"Alex\",\"lastName\":\"Taylor\","
                + "\"email\":\"alex@example.com\",\"departmentId\":\"engineering\"},"
                + "{\"id\":\"emp-2\",\"firstName\":\"Sam\",\"lastName\":\"Lee\","
                + "\"email\":\"sam@example.com\",\"departmentId\":\"engineering\"}]", response.body());
    }

    @Test
    void returnsEmptyListForDepartmentWithoutEmployees() throws Exception {
        HttpResponse<String> response = get("/departments/empty/employees");
        assertEquals(200, response.statusCode());
        assertEquals("[]", response.body());
    }

    @Test
    void returnsNotFoundForUnknownDepartment() throws Exception {
        assertEquals(404, get("/departments/missing/employees").statusCode());
    }

    @Test
    void doesNotHideEmployeeServiceFailure() throws Exception {
        assertEquals(500, get("/departments/unavailable/employees").statusCode());
    }

    private HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
