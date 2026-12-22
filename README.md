# Home Repair Service Hub

A Spring Boot REST API for customer profiles, repair requests, provider quotes, bookings, job tracking, photo uploads, and in-app notifications.

## Requirements

- Java 17 or later
- Docker and Docker Compose for the recommended local run

The included Maven Wrapper downloads the required Maven version automatically.

## Start the application

Start PostgreSQL and the API:

```bash
docker compose up --build
```

The API is available at `http://localhost:8080`. OpenAPI documentation and the interactive API demo are at `http://localhost:8080/swagger-ui.html`; the OpenAPI document is at `http://localhost:8080/v3/api-docs`.

To run tests:

```bash
./mvnw test
```

To build a jar:

```bash
./mvnw package
java -jar target/home-repair-service-hub-1.0.0.jar
```

For local development without Docker Compose, run `docker compose up database -d` first, then start the API with `./mvnw spring-boot:run`. It expects PostgreSQL at `localhost:5432` with database/user/password `home_repair`. Set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` to override it. Set `JWT_SECRET` to a secret of at least 32 bytes and `UPLOAD_DIRECTORY` to a persistent location before deployment. The compose defaults are for local development only. Uploads are saved under `uploads/` locally and mounted into a Docker volume in Compose.

## Authentication and roles

Register using `POST /api/auth/register` with an email, a password of at least 8 characters, and role `CUSTOMER` or `PROVIDER`. Login using `POST /api/auth/login`. Send the returned token on protected requests:

```http
Authorization: Bearer <token>
```

After registering, create a profile with `POST /api/profiles`. A profile is linked to the authenticated account and is required for customers to post repair requests. Each account can own one profile. Profile contact email is unique without regard to case.

Example customer registration:

```json
{
  "email": "sam@example.test",
  "password": "customer-pass-123",
  "role": "CUSTOMER"
}
```

Then create Sam's profile:

```json
{
  "name": "Sam Patel",
  "email": "sam@example.test",
  "description": "Customer in North District",
  "tags": ["north-district"]
}
```

Register two providers as `provider1@example.test` and `provider2@example.test`, using role `PROVIDER`. The sample credentials and profiles are fictional.

## API workflow

### Customer profiles

| Method | Endpoint | Purpose |
| --- | --- | --- |
| POST | `/api/profiles` | Create the authenticated user's profile |
| GET | `/api/profiles` | List profiles |
| GET | `/api/profiles/{id}` | Retrieve a profile |
| PUT | `/api/profiles/{id}` | Replace the profile |
| PATCH | `/api/profiles/{id}` | Update supplied fields |
| GET | `/api/profiles/search?tag=north-district` | Search for an exact tag, case-insensitively |

### Repair requests

| Method | Endpoint | Purpose |
| --- | --- | --- |
| POST | `/api/listings` | Create a repair request owned by the authenticated customer |
| GET | `/api/listings` | Customer's requests or providers' open requests |
| GET | `/api/listings/{id}` | Retrieve an authorized request |
| PUT | `/api/listings/{id}` | Replace an open request |
| PATCH | `/api/listings/{id}` | Update supplied fields on an open request |
| GET | `/api/listings/search?tag=plumbing` | Search exact category tags |
| GET | `/api/listings/by-owner/{ownerId}` | Find requests by existing profile |
| GET | `/api/listings/open?category=plumbing&area=North%20District` | Provider discovery filters |
| POST | `/api/listings/{id}/photo` | Upload a JPEG, PNG, or WebP photo (maximum 10 MB) |
| POST | `/api/listings/{id}/cancel` | Cancel an open request |

Example request:

```json
{
  "title": "Leaking kitchen tap",
  "description": "Kitchen tap leaks at the base",
  "ownerId": 1,
  "tags": ["plumbing"],
  "area": "North District",
  "preferredDate": "2027-01-10",
  "exactAddress": "42 North District Road"
}
```

The customer must own the supplied `ownerId`. The exact address is returned to that customer and only to the provider after their quote is accepted. It is omitted from provider discovery results and is never included in quote responses.

### Quotes, booking, and tracking

| Method | Endpoint | Purpose |
| --- | --- | --- |
| POST | `/api/listings/{requestId}/quotes` | Provider submits an active quote |
| GET | `/api/listings/{requestId}/quotes` | Customer views all quotes for their request; a provider sees only their own |
| POST | `/api/quotes/{quoteId}/withdraw` | Provider withdraws their active quote |
| POST | `/api/quotes/{quoteId}/accept` | Customer accepts a quote and creates the booking |
| GET | `/api/bookings/mine` | List the authenticated user's bookings |
| GET | `/api/bookings/{id}` | Retrieve a booking as its customer or provider |
| PATCH | `/api/bookings/{id}/status` | Booked provider advances job status |
| GET | `/api/notifications` | List the authenticated user's in-app notifications |

Booking status must move from `SCHEDULED` to `IN_PROGRESS` to `COMPLETED`. The API stores the accepted price and date with the booking. Acceptance locks the repair request in a transaction and the database also enforces one booking per request. It closes other active quotes and creates the provider notification in the same transaction.

### End-to-end demo

Use the tokens returned when registering the customer and the two providers. After creating the request, each provider submits their own quote:

```bash
curl -X POST http://localhost:8080/api/listings/1/quotes \
  -H "Authorization: Bearer $PROVIDER_ONE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"price":125.00,"proposedDate":"2027-01-10","message":"Repair and parts"}'

curl -X POST http://localhost:8080/api/listings/1/quotes \
  -H "Authorization: Bearer $PROVIDER_TWO_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"price":140.00,"proposedDate":"2027-01-11","message":"Replacement tap"}'
```

The customer compares quotes with `GET /api/listings/1/quotes` and accepts one using `POST /api/quotes/{quoteId}/accept`. The response contains the new booking ID. The selected provider changes status:

```bash
curl -X PATCH http://localhost:8080/api/bookings/1/status \
  -H "Authorization: Bearer $WINNING_PROVIDER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"IN_PROGRESS"}'

curl -X PATCH http://localhost:8080/api/bookings/1/status \
  -H "Authorization: Bearer $WINNING_PROVIDER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"COMPLETED"}'
```

The customer follows updates at `GET /api/bookings/1` and checks notifications at `GET /api/notifications`. Before acceptance, the provider receives no exact address; after acceptance, only the winning provider can access or update the booking.

## Update semantics and errors

- PUT supplies all editable fields.
- PATCH changes only non-null supplied fields. Omitted fields and explicit `null` values are both treated as unchanged; this preserves fields not included in a partial update.
- Tags match complete tag values, without regard to case. A list or search with no results returns `[]`.
- Invalid input returns `400`; missing records or owners return `404`; duplicate emails and workflow conflicts return `409`; unauthorized and forbidden requests return `401` and `403`.
- A request transitions from `OPEN` to `BOOKED` or `CANCELLED`. Only open requests accept quotes.

## Verification

`./mvnw test` runs the H2-backed integration tests. The tests verify profile and repair-request create/read/replace/patch/search behavior, mixed-case tag lookup, validation and not-found/conflict HTTP statuses, photo upload, exact-address visibility, quote acceptance, booking status updates, notifications, concurrent accept/withdraw/cancel behavior, and persistence across application-context restart.

The tests use an in-memory H2 database. The application uses PostgreSQL in local and Docker runs. Hibernate creates or updates the schema at startup.

## Repository submission

Push this project to your GitHub repository and submit the full 40-character hash from `git rev-parse HEAD` for the final pushed commit. Add your own SST submission details in the submission form; no personal submission credentials are stored in this repository.
