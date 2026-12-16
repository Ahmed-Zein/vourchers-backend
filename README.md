# market-and-educational-hub-web

Backend for Custiva's market and educational hub. Spring Boot 4.2, Java 25, PostgreSQL 18.

## Run locally

Needs JDK 25 and Docker.

```sh
./mvnw spring-boot:run
```

This uses the `local` profile: it starts PostgreSQL from `compose.yaml`, applies the migrations, and needs no Google or SMS setup. Sign in with email and password, or use the phone flow and read the code from `GET /v1/auth/otp/codes/{phone}` (also in the log). These endpoints do not exist in other profiles. The API is at `http://localhost:8080/v1`.

Swagger UI is at `http://localhost:8080/swagger-ui.html`, in the `local` profile only. To call protected endpoints:

1. `POST /auth/password/sign-up` with an email and a password of 8+ characters.
2. Copy `tokens.accessToken` from the response and paste it into **Authorize**.

```sh
./mvnw verify   # build and all tests; starts its own PostgreSQL
```

## Outside local

| Setting | Purpose |
|---|---|
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | PostgreSQL |
| `CUSTIVA_JWT_SECRET` | Signs access tokens; 32+ characters |
| `CUSTIVA_OTP_SECRET` | Keys the stored code hashes; 32+ characters |
| `CUSTIVA_GOOGLE_CLIENT_IDS` | Comma-separated; empty disables Google sign-in |

Two things must be added before any real deployment:

- An `OtpSender` for a real SMS/voice provider. Without one the app does not start outside `local`.
- The real Seller Terms and Privacy Policy, as a migration into `legal_document`. Without them nobody can sign up.

## API

The contract is [`docs/api/openapi.yaml`](docs/api/openapi.yaml). The screen map and open design questions are in [`docs/api/README.md`](docs/api/README.md).
