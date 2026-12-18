# OpenAPI

The springdoc starter is already installed. With Compose running, open
[Swagger UI](http://localhost:8080/swagger-ui.html) or the [live OpenAPI description](http://localhost:8080/v3/api-docs).
The live description is the full API. `docs/api/openapi-accounts-wallet-config.yaml` is a partial static reference.

The hosted Compose job runs `python3 scripts/smoke.py`; it checks there are at least 20 application operations,
excluding `/mock` controls. To save the actual API spec for the report from your verified stack:

```sh
curl --fail --silent --show-error http://localhost:8080/v3/api-docs -o docs/api/openapi.json
```
