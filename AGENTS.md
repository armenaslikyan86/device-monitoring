# Working on device monitoring

Read [product context](docs/product-context.md) for behavior and [architecture](docs/architecture.md) for code ownership. The [user guide](docs/user-guide.md) is the manual acceptance path.

- Use Java 21 and the Maven wrapper. Run `./mvnw clean verify` or `docker compose build api`. Run `docker compose run --rm --build demo` for the warehouse scenario.
- Keep HTTP mapping and validation in controllers and DTOs. Use plain Java for domain decisions, services for transactions and repositories for parameterized JDBC calls.
- Derive the device ID from authentication. Keep operator and device permissions separate. Never log or commit tokens, H2 files or local environment settings.
- Keep measurement storage and alert changes in one transaction. Preserve the device lock, the unique open-alert constraint and past trigger values and severities.
- Unit-test domain decisions and cover API behavior with HTTP tests against isolated H2. Keep the Swagger examples and user guide in sync with the API.
