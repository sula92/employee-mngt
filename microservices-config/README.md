# microservices-config

Centralized configuration served by the config server on port 8888.

```text
microservices-config/
  application.yml                  shared by every service
  api-gateway/
    api-gateway.yml
  department-service/
    department-service.yml
  employee-service/
    employee-service.yml           shared by all employee-service profiles
    employee-service-dev.yml
    employee-service-qa.yml
    employee-service-prod.yml
```

Each folder and file name must match the service's `spring.application.name`.
Profile files are named `{application}-{profile}.yml`. Profile-specific values
override the service's common values, which override the shared `application.yml`.

Placeholders such as `${DB_PASSWORD}` are resolved by each service, from real
environment variables first and then from the `.env` file in the project root.
Copy `.env.example` to `.env` to set them. `.env` is ignored by Git.

The config server reads these files from the `main` branch of
https://github.com/sula92/microservices-config, so changes take effect only
after they are pushed there. Set `CONFIG_GIT_URI` to use a different repository.

Check what a service receives at `http://localhost:8888/{application}/{profile}`,
for example `http://localhost:8888/employee-service/dev`.
