package com.idet.discovery;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DiscoveryServerApplicationTests {

	@LocalServerPort
	private int port;

	@Test
	void registersAndFindsInstances() throws Exception {
		HttpClient client = HttpClient.newHttpClient();
		String base = "http://localhost:" + port + "/eureka/apps/TEST-SERVICE";
		String instance = base + "/test-instance";
		String json = """
				{"instance":{"instanceId":"test-instance","hostName":"localhost",
				"app":"TEST-SERVICE","ipAddr":"127.0.0.1","status":"UP",
				"port":{"$":8080,"@enabled":true},
				"dataCenterInfo":{"@class":"com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo","name":"MyOwn"}}}
				""";

		HttpResponse<String> registration = client.send(HttpRequest.newBuilder(URI.create(base))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
		assertEquals(204, registration.statusCode());

		HttpResponse<String> lookup = client.send(HttpRequest.newBuilder(URI.create(instance))
				.header("Accept", "application/json").GET().build(), HttpResponse.BodyHandlers.ofString());
		assertEquals(200, lookup.statusCode());
		assertTrue(lookup.body().contains("test-instance"));

		HttpResponse<String> deletion = client.send(HttpRequest.newBuilder(URI.create(instance))
				.DELETE().build(), HttpResponse.BodyHandlers.ofString());
		assertEquals(200, deletion.statusCode());

		HttpResponse<String> deletedLookup = client.send(HttpRequest.newBuilder(URI.create(instance))
				.header("Accept", "application/json").GET().build(), HttpResponse.BodyHandlers.ofString());
		assertEquals(404, deletedLookup.statusCode());
	}

}
