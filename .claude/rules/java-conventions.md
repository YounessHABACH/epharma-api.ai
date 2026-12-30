# Java / Spring Boot conventions

Where these differ from `.claude/CLAUDE.md`, the project file wins (for example, errors return `ErrorResponse`, not `ErrorDetail`, and there is no Maven wrapper).

These rules apply to Java projects. If a project's own CLAUDE.md or established structure differs, follow the project.

## Language

- Target Java version 21 or plus but only LTS version.
- Target Spring Boot version is 4.1.0 or later stable version.
- Variables and method named must be in english
- Use its features where they make code clearer: records, sealed types, pattern matching, switch expressions, text blocks.
- Do not use preview features.

## Dependency manager
Dependency manager is Maven all time unless defined in the project CLAUDE.md file explicitely
Always use stable versions do not use other under beta or Snapshot

## Package structure

Organise by layer under the base package:

```
<base.package>
├── controller/     REST endpoints
├── service/        service interfaces
│   └── impl/       service implementations
├── repository/     Spring Data repositories
├── entity/         JPA entities
├── dto/            request and response records
├── mapper/         MapStruct mappers
├── exception/      custom exceptions and the global handler
└── config/         Spring configuration
```

- Dependencies go one way: controller → service → repository.
- Controllers never call repositories, and services never depend on controllers or HTTP types.

## DTOs

- Always write DTOs as `record`s, never classes.
- Separate input from output: `ProductRequest`, `ProductResponse`. Split into `ProductCreateRequest` / `ProductUpdateRequest` only when the fields or validation differ.
- Put Bean Validation annotations on the request record components.
- Never accept or return an entity from a controller.

## Mapping

- Use MapStruct for all entity ↔ DTO mapping. No hand-written mapping in controllers or services.
- One mapper interface per aggregate, with `@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)` so a forgotten field breaks the build.
- For updates, use `void update(Request request, @MappingTarget Result result)`.
- Mappers hold no business logic and make no repository calls. The service resolves relations.
- Build setup: if the compiler plugin sets `annotationProcessorPaths`, `mapstruct-processor` must be listed there. With Lombok, also add `lombok-mapstruct-binding`.

## Entities

- Entities are classes, not records: JPA needs a no-arg constructor and mutable state.
- Annotate with `@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor`.
- Never use `@Data` on an entity: its `equals`, `hashCode` and `toString` break with lazy relations and generated ids.
- Make associations `LAZY` explicitly, including `@ManyToOne` and `@OneToOne`.
- Store enums with `@Enumerated(EnumType.STRING)`.
- Use `BigDecimal` for money and `java.time` types for dates.

## Controllers

- Keep them thin: validate with `@Valid`, call one service method, return the response.
- Controllers must be versionning with number like `/api/v1/path`
- Use plural resource paths and correct status codes (201 on create, 204 on delete).
- Controllers alway return Response entity with the corresponding HttpStatus
- Paginate endpoints that return collections that can grow.

## Services

- Business rules and transactions live here. Put `@Transactional(readOnly = true)` on the class and `@Transactional` on methods that write.
- Take and return DTOs, not entities, at the boundary with controllers.
- Avoid N+1 queries: use a fetch join, `@EntityGraph` or a projection.

## Dependency Injection
- Always use `@RequiredArgsConstructor` with `final` fields.
- Never use `@Autowired`.

## Errors

- Throw specific exceptions such as `ResourceNotFoundException` from services.
- Translate them in a single `@RestControllerAdvice` that returns `ErrorDetail`. No try/catch for this in controllers.
- Never swallow exceptions or expose stack traces and internal messages to clients.

## SOLID and design

- **Single responsibility**: one reason to change per class. Split a service that covers unrelated use cases.
- **Open/closed**: when behaviour varies by type, prefer a strategy or sealed type over a growing `if`/`switch` chain repeated across the code.
- **Liskov**: implementations honour the full interface contract; no `UnsupportedOperationException` stubs.
- **Interface segregation**: small, focused interfaces.
- **Dependency inversion**: depend on abstractions. Inject through the constructor into `final` fields, never with `@Autowired` on fields.
- Apply these to solve a real problem. Don't add layers, patterns or options nobody needs yet.

## General practices

- Document all methods using java doc description, arguments and output
- Use intention-revealing names, short methods and early returns. Comment on why, not what.
- Return `Optional` for a single result that may be absent, and an empty collection rather than `null`. Don't use `Optional` for fields or parameters.
- Log through SLF4J with `{}` placeholders. Never log secrets or personal data.
- Keep secrets out of the repository. Bind grouped settings to `@ConfigurationProperties` records.
- Manage schema changes with migrations (Flyway or Liquibase), not `ddl-auto: update`, outside local experiments.
- Let the Spring Boot parent manage versions. Ask before adding a dependency not mentioned here.

## Tests

- Add or update tests with each behaviour change.
- Services: unit tests with JUnit 5, Mockito and AssertJ. Controllers: `@WebMvcTest`. Repositories: `@DataJpaTest`. Use `@SpringBootTest` only when the full context is needed.
- Cover failure cases, not only the happy path.
- Run the build and tests with the project's wrapper (`./mvnw verify`) before calling work done, and report any failures.

## Communication Style
- Show diffs, not full rewrites.
- Ask before deleting any file.
- Be direct and technical.
