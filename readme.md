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
 
