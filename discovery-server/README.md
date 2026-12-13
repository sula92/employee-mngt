# Discovery server

The discovery server runs a standalone Eureka registry on port 8761 by default.
Start it from this directory with `mvnw.cmd spring-boot:run` on Windows or
`./mvnw spring-boot:run` on Unix. Set `SERVER_PORT` to change the port.
Set `EUREKA_HOSTNAME` to the server's hostname if it is not `localhost`.

The Eureka dashboard is available at `http://localhost:8761/`, and clients
register at `http://localhost:8761/eureka/`. When using a different port or host,
set `EUREKA_SERVER_URL` on the employee and department services accordingly.
This configuration is for a single server; it does not configure peer
replication or authentication.
