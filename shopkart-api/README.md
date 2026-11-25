# ShopKart API

A small Spring Boot 3 REST API for products and orders. It is the sample codebase for
**Phase 2 (RAG over a repo)** of the Code Q&A project, and also a complete runnable app.

## Tech stack

| Concern | Choice |
|---|---|
| Framework | Spring Boot 3.5, Java 21 |
| Persistence | Spring Data JPA + H2 in-memory database |
| Security | Spring Security, stateless JWT (jjwt 0.12), BCrypt passwords, role-based access |
| Validation | Jakarta Bean Validation on request DTOs |
| Errors | One `@RestControllerAdvice` + JSON 401/403 handlers in the security chain |
| API docs | springdoc-openapi (OpenAPI 3 spec + Swagger UI) |
| Tests | `@SpringBootTest` + MockMvc integration tests |

## Run

```bash
mvn spring-boot:run          # or run ShopkartApiApplication from IntelliJ
mvn test                     # integration tests
```

| URL | What |
|---|---|
| http://localhost:8080/swagger-ui.html | Swagger UI (click **Authorize**, paste the `accessToken`) |
| http://localhost:8080/v3/api-docs | OpenAPI 3 spec (JSON) |
| http://localhost:8080/h2-console | DB console. JDBC URL `jdbc:h2:mem:shopkart`, user `sa`, empty password |

Demo users (seeded at startup, local use only):

| Username | Password | Role |
|---|---|---|
| admin | Admin@123 | ADMIN |
| user | User@1234 | USER |

## Endpoints

| Method | Path | Access | Description |
|---|---|---|---|
| POST | /api/auth/login | Public | Log in, returns JWT |
| POST | /api/auth/register | Public | Create USER account, returns JWT |
| GET | /api/products?name=&page=&size=&sort= | Public | List active products |
| GET | /api/products/{id} | Public | Get one product |
| POST | /api/products | ADMIN | Create product |
| PUT | /api/products/{id} | ADMIN | Update product |
| DELETE | /api/products/{id} | ADMIN | Soft-delete product |
| POST | /api/orders | USER/ADMIN | Place order for current user |
| GET | /api/orders | USER/ADMIN | My orders |
| GET | /api/orders/all | ADMIN | All orders |
| GET | /api/orders/{id} | Owner/ADMIN | Get one order |
| POST | /api/orders/{id}/cancel | Owner/ADMIN | Cancel a PLACED order, returns stock |
| PATCH | /api/orders/{id}/status | ADMIN | Move to SHIPPED / DELIVERED |

## Try it with curl

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"user","password":"User@1234"}' | jq -r .accessToken)

curl -s localhost:8080/api/products | jq

curl -s -X POST localhost:8080/api/orders \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"items":[{"productId":1,"quantity":2},{"productId":2,"quantity":1}]}' | jq
```

## Error format

Every error, whether from a controller, validation or the security filter, has this shape:

```json
{
  "timestamp": "2026-11-25T18:30:00Z",
  "status": 422,
  "error": "Unprocessable Entity",
  "message": "Insufficient stock for DK-606: requested 5, available 3",
  "path": "/api/orders",
  "fieldErrors": [ { "field": "items[0].quantity", "message": "must be greater than or equal to 1" } ]
}
```

| Status | When |
|---|---|
| 400 | Validation failure, malformed JSON, wrong parameter type |
| 401 | Missing, invalid or expired token; wrong login |
| 403 | Authenticated but missing the ADMIN role |
| 404 | Unknown id, or another customer's order |
| 409 | Duplicate SKU/username, concurrent update (optimistic lock) |
| 422 | Business rule broken (stock, order status change) |
| 500 | Anything unexpected (details logged, not returned) |

## Project layout

```
src/main/java/com/shopkart/api
├── config/       SecurityConfig, OpenApiConfig, JwtProperties, DataSeeder
├── controller/   AuthController, ProductController, OrderController
├── dto/          Request/response records (auth, product, order, common)
├── entity/       AppUser, Product, Order, OrderItem, Role, OrderStatus
├── exception/    Custom exceptions + GlobalExceptionHandler (@RestControllerAdvice)
├── repository/   Spring Data JPA repositories
├── security/     JwtService, JwtAuthenticationFilter, entry point, access-denied handler, UserDetailsService
├── service/      AuthService, ProductService, OrderService
└── util/         DtoMapper, SecurityUtils, OrderNumberGenerator, JsonResponseWriter
```

## Questions to ask your Code Q&A app about this repo

- How does a request get authenticated? Trace it from the `Authorization` header to the controller.
- What happens when a JWT expires? Which class decides the error message?
- Why are there two places that produce 401/403 responses?
- What prevents two customers from buying the last unit of a product at the same time?
- Why does a customer get 404 instead of 403 for someone else's order?
- Which order status changes are allowed, and where is that enforced?
- Why can't an admin cancel an order through PATCH /status?
- What happens to past orders when a product is deleted?
- Where would I add a new role, e.g. SUPPORT, that can view all orders but not change them?

## Not production-ready (on purpose)

- The JWT secret has a default in application.yml. Set `APP_JWT_SECRET` in any real environment.
- There are no refresh tokens or token revocation (logout only happens when the token expires).
- H2 in-memory data is lost on restart.
