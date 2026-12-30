# Medicine catalogue REST API (`catalog`)

Status: Approved

## Context
The application has no domain code yet. The medicine catalogue is the first feature, because batches
and sales depend on it. This document is the spec and implementation plan.
Implementation starts only once the status is `Approved`.

## Implementation guide
Implement each layer at a time 
- Entity layer
- Repository layer
- Models Request and response
- Mapping entity to DTO and DTO to entity
- Service Layer
- Controller Layer
- Unit tests
**Important** Between layers ask for approval before you start the next

## Business need
Staff need to register, find, correct and withdraw the medicines the pharmacy sells. Withdrawn
medicines stay in the database, so batches and past sales remain traceable.

## Scope
In: create, get, list, update, deactivate medicines.
Out: category endpoints, batches, stock quantities, low-stock alerts, sales, authentication (no 403 cases).

## Pharmacy rules
- `requires_prescription` is stored here; it is enforced later by the sales feature.
- `reorder_level` is stored here (>= 0); alerts come later.
- No hard delete: `DELETE` sets `active = false`.
- `price` is `BigDecimal` / `NUMERIC(10,2)`, the selling price of one pack.

## API contract (`/api/v1/medicines`)

Paths below are relative to `/api/v1/medicines`; `/` means the base path itself, without a trailing slash.

| Method and path | Success | Errors |
|---|---|---|
| `POST /` | 201, body, `Location` header | 400, 409, 422 |
| `GET /{id}` | 200 (active or inactive) | 400, 404 |
| `GET /?search=&categoryId=&active=&page=&size=&sort=` | 200, page | 400 |
| `PUT /{id}` | 200, updated body | 400, 404, 409, 422 |
| `DELETE /{id}` | 204 (also if already inactive) | 400, 404 |

List: `active` defaults to `true`; `search` matches part of `name` or `genericName`, ignoring case;
default size 20, maximum 100, sorted by `name`.

**Request fields**

| Field | Rule |
|---|---|
| `name`, `genericName` | required, not blank, max 200 |
| `strength` | required, not blank, max 50 |
| `form` | required: `TABLET`, `CAPSULE`, `SYRUP`, `CREAM`, `INHALER` |
| `unitsPerPack` | required, > 0 |
| `description` | optional |
| `price` | required, >= 0, max 8 integer and 2 decimal digits |
| `sku` | required, not blank, max 100 |
| `requiresPrescription` | required |
| `reorderLevel` | required, >= 0 |
| `categoryId` | required, existing category |
| `active` | update only, required (allows reactivation) |

**Response:** `id`, all fields above (including `active`), `categoryName`, `createdAt`, `updatedAt` (UTC).

**Error body (`ErrorResponse`):** `timestamp`, `status`, `error`, `message`, `path`, `fieldErrors[]`
(`field`, `message`).

## Edge and error cases
- Duplicate `sku`, or duplicate `name` + `strength` + `form` + `unitsPerPack`, including against an
  inactive medicine: 409. On update, the medicine itself is excluded.
- Two simultaneous creates that pass the check: the database constraint fails, still 409.
- Unknown `categoryId`: 422.
- Unknown `form`, malformed JSON, non-numeric id: 400.
- Non-numeric `categoryId`, non-boolean `active`, or unknown `sort` property in the list: 400, not 500.
- `search` is literal text: `%` and `_` are not wildcards.
- Unsupported method or content type keeps its standard status (405, 415), with an `ErrorResponse` body.
- Unexpected errors: 500 with a generic message, no stack trace.

## Acceptance criteria
The database may already hold the rows of `db/demo-data.sql`, so tests create medicines that are not
in it and never assume an empty table.

1. Creating Efferalgan (`genericName` `Paracetamol`), `500 mg`, `TABLET`, 16 units, price `2.50`,
   sku `PAIN-EFF-500` returns 201, `Location`, and `active = true`.
2. A second medicine with sku `PAIN-EFF-500` returns 409.
3. The same name, strength, form and 16 units with another sku returns 409; with 8 units and that
   other sku, 201.
4. `price = -0.01`, `unitsPerPack = 0` and a blank `name` in one request return 400 with 3 field
   errors.
5. `price = 0.00` and `reorderLevel = 0` are accepted.
6. `categoryId = 999999` returns 422.
7. `GET /999999` returns 404.
8. `PUT` changing the price from `2.50` to `2.80` returns 200 with `2.80`.
9. `DELETE` returns 204; the row remains; `GET /{id}` shows `active = false`; the default list omits
   it; `active=false` includes it (both lists filtered with `search` on its name).
10. `PUT` with `active = true` reactivates it.
11. `search=para` finds a medicine whose `genericName` is `Paracetamol`.
12. `size=500` is capped: the response reports `page.size = 100`.
13. `PUT` changing a medicine's sku to another medicine's sku returns 409.
14. Creating a medicine with the sku of a deactivated medicine returns 409.
15. `form = "XYZ"` returns 400.
16. `sort=unknownField` returns 400.

## Implementation plan
Base package `com.ynshb`; JavaDoc on every method.

| Layer | Classes |
|---|---|
| `entity` | `Medicine`, `Category`, `MedicineForm` |
| `repository` | `MedicineRepository` (`@EntityGraph` on category, duplicate checks, filtered page), `CategoryRepository` |
| `dto` | `MedicineCreateRequest`, `MedicineUpdateRequest`, `MedicineResponse`, `ErrorResponse` |
| `mapper` | `MedicineMapper` (MapStruct, `unmappedTargetPolicy = ERROR`) |
| `service`, `service.impl` | `MedicineService`, `MedicineServiceImpl` |
| `controller` | `MedicineController` (`ResponseEntity`, returns `PagedModel` for the list) |
| `exception` | `ResourceNotFoundException`, `BusinessRuleException`, `DuplicateResourceException`, `GlobalExceptionHandler` |

- Entities match `db/schema.sql`: Lombok as in the conventions, `LAZY` category, `Instant` with `@CreationTimestamp` / `@UpdateTimestamp`.
- `pom.xml`: add `mapstruct`, `mapstruct-processor` and `lombok-mapstruct-binding` (latest stable, both processor path blocks) and the Failsafe plugin.
- `application.properties`: maximum page size 100.
- API documentation: hand-written `docs/api/medicines.yaml` (OpenAPI), no anotations.
- `DOC.md`: add a `catalog` entry.

## Verification
- `MedicineServiceImplTest` (Mockito), `MedicineControllerTest` (`@WebMvcTest`).
- `MedicineRepositoryIT` (`@DataJpaTest` on PostgreSQL, with `@AutoConfigureTestDatabase(replace = NONE)`) and `MedicineApiIT` (`@SpringBootTest` with MockMvc), both rolled back after each test and creating their own data.
- `mvn clean verify` with the `pharmacy-db` container running.

## Delivery
Branch `feature/catalog` (no ticket number exists), through the pipeline in CLAUDE.md section 7.

## Schema change
None. All fields map to existing columns of `medicines` and `categories`.

## Open questions
Until answered, the behaviour written above applies.

1. CLAUDE.md section 7 names branches `feature/<ticket-number>-<feature-slug>`. Is there a ticket number?
2. Is the list of five `form` values complete? `db/schema.sql` ends it with `...`.
3. Should duplicate checks ignore case and extra spaces (`PAIN-DOL-500` / `pain-dol-500`)? The
   database constraints do not.
4. May `name`, `strength`, `form` or `unitsPerPack` change once a medicine has batches or sales? Past
   sales would then show the new values.
5. May a medicine with remaining stock be deactivated?
6. May any staff member change `requiresPrescription`? There is no authentication or change history.
