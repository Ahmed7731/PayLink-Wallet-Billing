# OpenAPI documentation

The brief asks for at least 20 REST endpoints documented with OpenAPI.

## Add it

Add the springdoc starter for Spring MVC to `pom.xml`:

```xml
<dependency>
  <groupId>org.springdoc</groupId>
  <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
  <version><!-- the 2.x release that supports Spring Boot 3.5, check Maven Central --></version>
</dependency>
```

springdoc 2.x is the line for Spring Boot 3; springdoc 3.x is for Spring Boot 4. Pick the exact 2.x version
from the springdoc project page and Maven Central, and run `mvn verify` before you commit it.

Then the application serves:

- `http://localhost:8080/v3/api-docs` (the JSON description)
- `http://localhost:8080/swagger-ui.html` (the interactive page)

## Count the documented endpoints

With the stack running:

```
scripts/count-endpoints.sh
```

It prints how many operations (a path plus a method) the description contains and fails below 20.
Every controller method needs `@Operation(summary = "...")` so the description is readable.
