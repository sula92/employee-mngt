package com.idet.gateway;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiGatewayApplicationTests {

	private static final DisposableServer employee = backend("employee");
	private static final DisposableServer department = backend("department");

	@LocalServerPort
	private int port;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("eureka.client.enabled", () -> false);
		registry.add("spring.cloud.discovery.client.simple.instances.employee-service[0].uri",
				() -> "http://localhost:" + employee.port());
		registry.add("spring.cloud.discovery.client.simple.instances.department-service[0].uri",
				() -> "http://localhost:" + department.port());
	}

	private static DisposableServer backend(String name) {
		return HttpServer.create().host("127.0.0.1").port(0)
				.handle((request, response) -> request.receive().aggregate().asString().defaultIfEmpty("")
						.flatMap(body -> response.status(201)
								.sendString(reactor.core.publisher.Mono.just(
										name + " " + request.method().name() + " " + request.uri() + " " + body))
								.then()))
				.bindNow();
	}

	@AfterAll
	static void stopBackends() {
		employee.disposeNow();
		department.disposeNow();
	}

	@Test
	void forwardsRequestsToTheirRegisteredServices() throws Exception {
		HttpClient client = HttpClient.newHttpClient();
		HttpResponse<String> employees = client.send(HttpRequest.newBuilder(uri("/employees"))
				.GET().build(), HttpResponse.BodyHandlers.ofString());
		assertEquals(201, employees.statusCode());
		assertEquals("employee GET /employees ", employees.body());

		HttpResponse<String> departments = client.send(HttpRequest.newBuilder(uri("/departments/123?detail=true"))
				.POST(HttpRequest.BodyPublishers.ofString("payload")).build(), HttpResponse.BodyHandlers.ofString());
		assertEquals(201, departments.statusCode());
		assertEquals("department POST /departments/123?detail=true payload", departments.body());

		HttpResponse<String> nested = client.send(HttpRequest.newBuilder(uri("/employees/department/123"))
				.GET().build(), HttpResponse.BodyHandlers.ofString());
		assertEquals("employee GET /employees/department/123 ", nested.body());
	}

	@Test
	void doesNotRouteUnrelatedPaths() throws Exception {
		HttpResponse<String> response = HttpClient.newHttpClient().send(
				HttpRequest.newBuilder(uri("/employees-other")).GET().build(), HttpResponse.BodyHandlers.ofString());
		assertEquals(404, response.statusCode());
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}
}
