# API gateway

Start the discovery server and the employee and department services, then run
`mvnw.cmd spring-boot:run` from this directory on Windows (or
`./mvnw spring-boot:run` on Unix). The gateway listens on port 8080 by default;
set `SERVER_PORT` to change it. Use this top-level `api-gateway` project rather
than the separate nested `api-gateway\api-gateway` copy.

Requests to `/employees` and `/employees/**` are forwarded unchanged to
`employee-service`; `/departments` and `/departments/**` go to
`department-service`. Targets are resolved through Eureka and load-balanced
among registered instances. Set `EUREKA_SERVER_URL` if Eureka is not available
at `http://localhost:8761/eureka/`.

The gateway does not provide authentication or authorization. Secure it before
exposing it to untrusted networks.
