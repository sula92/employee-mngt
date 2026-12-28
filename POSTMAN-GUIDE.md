# Postman testing guide

This guide exercises the department and employee APIs through the API gateway.
Responses are examples: generated IDs, timestamps, list contents and ordering
will vary.

## Before you start

1. Make sure PostgreSQL is running and the `departmentdb` and `employeedb`
   databases exist. Configure the datasource URL, username and password for
   each service as needed.
2. Start the discovery server, department service, employee service and the
   **top-level** API gateway. Their default ports are 8761, 8081, 8082 and
   8080 respectively.
3. Open `http://localhost:8761/` and wait for both services to appear in
   Eureka. Registration and gateway discovery can take a short time.
4. In Postman, create and select an environment with these variables:

   | Variable | Initial value | Purpose |
   | --- | --- | --- |
   | `baseUrl` | `http://localhost:8080` | Gateway address |
   | `departmentId` | empty | Saved after creating a department |
   | `employeeId` | empty | Saved after creating an employee |

Use **No Auth**. For requests with a body, select **Body > raw > JSON** and
send `Content-Type: application/json`. Use `Accept: application/json` for
requests expecting JSON. The examples below use `{{baseUrl}}` and environment
variables; Postman substitutes them when sending requests.

For direct service testing, temporarily set `baseUrl` to
`http://localhost:8081` for departments or `http://localhost:8082` for
employees. Gateway routing and discovery are bypassed in this mode.

## Department API

### Create a department

**POST** `{{baseUrl}}/departments`

```json
{
  "departmentName": "Engineering"
}
```

Expected: **201 Created**

```json
{
  "id": "8e68048d-3488-4e1b-afb4-9c437f235ba4",
  "departmentName": "Engineering"
}
```

In the request's **Scripts > Post-response** tab, add the following to save the
returned ID for later requests:

```javascript
pm.test("Department created", () => pm.response.to.have.status(201));
if (pm.response.code === 201) {
    pm.environment.set("departmentId", pm.response.json().id);
}
```

### List departments

**GET** `{{baseUrl}}/departments`  
Body: none.

Expected: **200 OK**, for example:

```json
[
  {
    "id": "8e68048d-3488-4e1b-afb4-9c437f235ba4",
    "departmentName": "Engineering"
  }
]
```

An empty collection returns `[]`.

### Get a department

**GET** `{{baseUrl}}/departments/{{departmentId}}`  
Body: none.

Expected: **200 OK** with the department object returned at creation.

### List a department's employees

**GET** `{{baseUrl}}/departments/{{departmentId}}/employees`  
Body: none.

Expected: **200 OK** and an array of matching employee objects, or `[]` if the
department has no employees. An unknown department returns **404 Not Found**.
The department service calls the employee service using Eureka discovery, so
both services must be running.

### Update a department

**PUT** `{{baseUrl}}/departments/{{departmentId}}`

```json
{
  "departmentName": "Platform Engineering"
}
```

Expected: **200 OK**

```json
{
  "id": "8e68048d-3488-4e1b-afb4-9c437f235ba4",
  "departmentName": "Platform Engineering"
}
```

### Delete a department

Run this after the employee examples if you want to use the same department.

**DELETE** `{{baseUrl}}/departments/{{departmentId}}`  
Body: none.

Expected: **204 No Content**, with no response body. A subsequent GET for
the same ID returns 404.

## Employee API

Create a department first and save its ID as `departmentId`.

When creating or updating an employee, the employee service validates the
department ID by calling the department service through load-balanced Feign
and Eureka discovery. An unknown department returns **400 Bad Request** with
`Department not found: <id>`. If the department service call fails, the employee
is not saved or updated. Both services must be running and registered in Eureka.

Department validation uses `@CircuitBreaker`, `@RateLimiter`, `@TimeLimiter` and
`@Bulkhead` on `DepartmentValidator`; limits apply per employee-service instance.
Connection and read timeouts are two seconds each, and the time limiter caps the
whole call at three seconds. Five or more
recent calls with at least 50% failures open the circuit for ten seconds; two
successful trial calls close it again. A missing department does not count as a
failure. When the call fails or times out, the circuit is open or ten
validations are already running, create and update return
**503 Service Unavailable** without writing. After 20 validation attempts per
second per instance, additional attempts return **429 Too Many Requests**
without waiting or writing. The settings are under `resilience4j` in
employee-service's `application.yml`.
The employee details endpoint has the same protections on
`DepartmentDetailsClient`. Both use the `department-service` instances, so they
share the circuit, rate limit and concurrency limit.

### Create an employee

**POST** `{{baseUrl}}/employees`

```json
{
  "firstName": "Alex",
  "lastName": "Taylor",
  "email": "alex.taylor@example.com",
  "departmentId": "{{departmentId}}"
}
```

Expected: **201 Created**

```json
{
  "id": "3e3df5cb-03d7-4959-b9d9-165583b249ee",
  "firstName": "Alex",
  "lastName": "Taylor",
  "email": "alex.taylor@example.com",
  "departmentId": "8e68048d-3488-4e1b-afb4-9c437f235ba4"
}
```

Save the returned ID using **Scripts > Post-response**:

```javascript
pm.test("Employee created", () => pm.response.to.have.status(201));
if (pm.response.code === 201) {
    pm.environment.set("employeeId", pm.response.json().id);
}
```

### List employees

**GET** `{{baseUrl}}/employees`  
Body: none.

Expected: **200 OK** and a JSON array of employee objects, or `[]` if none
exist.

### Get an employee

**GET** `{{baseUrl}}/employees/{{employeeId}}`  
Body: none.

Expected: **200 OK** with the employee object returned at creation.

### Get an employee with department details

**GET** `{{baseUrl}}/employees/{{employeeId}}/details`

Body: none. Expected: **200 OK**, for example:

```json
{
  "employee": {
    "id": "3e3df5cb-03d7-4959-b9d9-165583b249ee",
    "firstName": "Alex",
    "lastName": "Taylor",
    "email": "alex.taylor@example.com",
    "departmentId": "8e68048d-3488-4e1b-afb4-9c437f235ba4"
  },
  "department": {
    "id": "8e68048d-3488-4e1b-afb4-9c437f235ba4",
    "departmentName": "Engineering"
  }
}
```

The employee service fetches department details using a load-balanced WebClient
and Eureka discovery. An unknown employee returns **404 Not Found**. A failed
department lookup returns an error, not a partial employee response: **503 Service
Unavailable** if the call fails, times out, or is blocked by the circuit or
concurrency limit, and **429 Too Many Requests** over the rate limit.

### List employees in a department

**GET** `{{baseUrl}}/employees/department/{{departmentId}}`  
Body: none.

Expected: **200 OK** and an array of matching employee objects. If there are no
matches, the response is `[]`.

### Update an employee

**PUT** `{{baseUrl}}/employees/{{employeeId}}`

```json
{
  "firstName": "Alex",
  "lastName": "Morgan",
  "email": "alex.morgan@example.com",
  "departmentId": "{{departmentId}}"
}
```

Expected: **200 OK**

```json
{
  "id": "3e3df5cb-03d7-4959-b9d9-165583b249ee",
  "firstName": "Alex",
  "lastName": "Morgan",
  "email": "alex.morgan@example.com",
  "departmentId": "8e68048d-3488-4e1b-afb4-9c437f235ba4"
}
```

### Delete an employee

**DELETE** `{{baseUrl}}/employees/{{employeeId}}`  
Body: none.

Expected: **204 No Content**, with no response body. A subsequent GET for
the same ID returns 404.

## Validation and error examples

For error requests with JSON bodies, keep the same `Content-Type` and `Accept`
headers described above.

### Missing required field

**POST** `{{baseUrl}}/departments`

```json
{
  "departmentName": ""
}
```

Expected: **400 Bad Request**

```json
{
  "timestamp": "2026-01-01T00:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Department name is required"
}
```

Employee creation and update also require nonblank `firstName`, `lastName`,
`email` and `departmentId`; email must be valid. If multiple fields are
invalid, the service returns one validation message.

### Duplicate name or email

Create a department named `Engineering`, then send the same create request
again. Expected: **409 Conflict**

```json
{
  "timestamp": "2026-01-01T00:00:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "Department already exists with name: Engineering"
}
```

Creating or updating an employee with an email already used by another
employee likewise returns 409. Employee emails are stored in lowercase.
Use fresh names and email addresses when repeating the examples.

### Missing resource

**GET** `{{baseUrl}}/employees/nonexistent-id`  
Body: none.

Expected: **404 Not Found**

```json
{
  "timestamp": "2026-01-01T00:00:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Employee not found with id: nonexistent-id"
}
```

Department lookup, update and deletion return a similar 404 for a missing ID.
If the gateway has no registered instance of the requested service, it returns
**503 Service Unavailable**; check service startup and Eureka registration.

## Important behavior

- IDs are generated when omitted on creation; an `id` can also be supplied.
  Update requests use the ID in the URL.
- The employee service stores `departmentId` as a string and validates the
  department on create and update. Deleting a department does not delete or
  update its employees. Delete test employees before deleting their department.
- These endpoints do not implement authentication or authorization. Use a
  trusted development environment.
