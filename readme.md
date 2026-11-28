## Database Setup (PostgreSQL with Docker)
 
The application uses PostgreSQL. The simplest way to run it locally is in a Docker container.
 
### 1. Start PostgreSQL
 
```bash
docker run --name app-pg \
  -e POSTGRES_USER=app_user \
  -e POSTGRES_PASSWORD=secret \
  -e POSTGRES_DB=app_db \
  -p 5432:5432 \
  -d postgres:16
```
 
On Windows PowerShell, put the command on a single line (or replace `\` with a backtick `` ` ``).
 
| Option | Description |
|---|---|
| `--name app-pg` | Container name, used in later commands |
| `-e POSTGRES_USER / POSTGRES_PASSWORD / POSTGRES_DB` | Creates the user, password and database on first start |
| `-p 5432:5432` | Maps host port to container port (`host:container`) |
| `-d` | Runs in the background |
 
Check that it is ready:
 
```bash
docker logs app-pg
```
 
Look for `database system is ready to accept connections`.
 
### 2. Configure the connection
 
Spring Boot connects to the database through `src/main/resources/application.properties`. This file holds the database settings (host, port, database name, credentials) and the Spring/JPA configuration.
 
```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/app_db
spring.datasource.username=app_user
spring.datasource.password=secret
spring.datasource.driver-class-name=org.postgresql.Driver

spring.jpa.hibernate.ddl-auto=validate
spring.jpa.open-in-view=false
spring.flyway.enabled=true
spring.flyway.locations=classpath:db/migration
```
 
These values must match the options passed to `docker run`. `ddl-auto=update` lets Hibernate create and update tables from the `@Entity` classes on startup (development only; use a migration tool such as Flyway for production).
 
### 3. Run the application (first run creates the schema)
 
```powershell
.\mvnw.cmd spring-boot:run
```
 
On Linux/macOS: `./mvnw spring-boot:run`
 
On the first start, Hibernate creates the tables from the entities. The logs should show `create table ...` statements followed by `Started ... Application`.
 
### 4. Verify the tables
 
Open a `psql` session inside the container:
 
```bash
docker exec -it app-pg psql -U app_user -d app_db
```
 
This runs `psql` interactively inside the running container, connected to `app_db`.
 
| Command | Purpose |
|---|---|
| `\dt` | List tables |
| `\d table_name` | Show a table's structure |
| `SELECT * FROM table_name;` | View rows |
| `\q` | Quit |
 
### Container management
 
```bash
docker stop app-pg      # stop
docker start app-pg     # restart (data is kept)
docker rm -f app-pg     # remove the container (data kept in the volume)
```

## Tenant user management

Tenant administrators can create users for their tenant with `POST /api/users`.
The tenant is taken from the authenticated access-token JWT; the request cannot
choose another tenant. Send the `access_token` cookie and the CSRF token returned
by `GET /api/auth/csrf` (`XSRF-TOKEN` cookie and `X-XSRF-TOKEN` header).

```json
{
  "email": "member@example.com",
  "password": "secure-password",
  "role": "TENANT_MANAGER"
}
```

New users may be assigned `TENANT_MANAGER` or `TENANT_ACCOUNTANT`. The route
returns `403 Forbidden` when the access-token roles do not include
`TENANT_ADMIN`; tenant admins cannot create other tenant admins.

## Plan and price management

Authenticated workspace users can view their tenant's plans from the Plans
page. Only users with the `TENANT_MANAGER` role can create, edit, or deactivate
plans and add prices. The API supports `GET` and `POST /api/plans`,
`PUT /api/plans/{planId}`, `PATCH /api/plans/{planId}/deactivate`, and
`POST /api/plans/{planId}/prices`. Mutating requests use the access-token cookie
and CSRF header described above; non-manager mutations receive `403 Forbidden`.

Plan prices are added as new versions and cannot be edited in place. Amounts
are entered in major currency units and converted to minor units using the
currency's ISO 4217 precision. Effective dates are ISO-8601 instants; a price
must start after the plan's latest price. The latest price whose start time is
at or before the requested instant is selected; its end time, when present, is
exclusive. Older price records are not rewritten or reactivated. A selected
price can be checked for an instant with
`GET /api/plans/{planId}/prices/{priceId}/validate?at=<instant>`.

## Customer management

Authenticated workspace users can list and view customers in their own tenant
with `GET /api/customers` and `GET /api/customers/{customerId}`. Only users with
the `TENANT_MANAGER` role can create, edit, or archive customers:
`POST /api/customers`, `PUT /api/customers/{customerId}`, and
`PATCH /api/customers/{customerId}/archive`. The tenant is always derived from
the access-token JWT; customer requests cannot select a tenant. Mutations
require the CSRF cookie and header described above. Non-manager mutations
receive `403 Forbidden`, and customer IDs outside the current tenant are
treated as not found.

Create and update requests accept `firstName`, `lastName`, `email`, and optional
`phone` and `companyName` fields. Email addresses are normalized to lowercase
and must be unique within the tenant. Archiving is a soft status change that
preserves customer billing history.

## Customer subscriptions

Authenticated workspace users can list and view their tenant's subscriptions
with `GET /api/subscriptions` and `GET /api/subscriptions/{subscriptionId}`.
Only `TENANT_MANAGER` users can create subscriptions, schedule price changes,
or cancel them. The mutation routes are `POST /api/subscriptions`,
`PATCH /api/subscriptions/{subscriptionId}/price`,
`PATCH /api/subscriptions/{subscriptionId}/cancel-at-period-end`, and
`POST /api/subscriptions/{subscriptionId}/cancel`. Mutations require the CSRF
cookie and header described above. Tenant scope is derived from the JWT, and
cross-tenant customer, plan, price, or subscription IDs are not found.

Creating a subscription requires `customerId`, `planId`, and `planPriceId`.
The customer must be active, the plan must be active, and the selected price
must be the effective price for that plan at the subscription start time.
New subscriptions enter `PENDING` and become `ACTIVE` only after a confirmed
first payment. The service also supports `ACTIVE` to `PAST_DUE` and payment
recovery back to `ACTIVE`; those payment-driven transitions are service-level
operations for the billing/webhook layer, not public endpoints.

Price changes are scheduled for the next billing boundary and do not rewrite
the current period or its price. The selected price must be effective at that
boundary. At period end, the service applies the scheduled price or transitions
a subscription with `cancelAtPeriodEnd` to `CANCELED`. Immediate cancellation
is also supported for active and past-due subscriptions. Canceled subscriptions
are terminal. The billing interval is snapshotted when the subscription is
created so later plan edits do not change its billing cadence.

## Password reset

The sign-in dialog has a **Forgot your password?** flow. It asks for the
workspace slug and account email, then sends a single-use link when the account
matches. The request returns the same generic response for unknown accounts.
Reset tokens are stored as hashes, expire after 30 minutes by default, and
only one email can be requested per account per minute. Completing a reset
changes the password, invalidates other reset links, revokes refresh tokens,
and records an audit event.

Configure `APP_PUBLIC_URL` to the public origin of the deployed app and
`PASSWORD_RESET_TOKEN_TTL` to override the token lifetime (for example,
`PT30M`). Email sending requires `EMAIL_ENABLED=true` and the SMTP settings
documented above. Both reset endpoints are public but require the CSRF token
from `GET /api/auth/csrf`.

- `POST /api/auth/password-reset/request` with `{"tenantSlug":"workspace","email":"user@example.com"}`
- `POST /api/auth/password-reset/complete` with `{"token":"...","newPassword":"at-least-8-characters"}`
 
