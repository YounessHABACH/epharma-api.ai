# Batches: receive, sellable stock, expired and near-expiry lists (`batches`)

Status: Approved

## Context
The medicine catalogue exists, but the application cannot record deliveries or say how much of a
medicine can be sold. Stock lives in `medicine_batches`, one row per delivery. Sales will build on
this feature. Implementation starts only once the status is `Approved`.

## Business need
Staff need to record each delivery with its expiry date and see how many packs of a medicine can be
sold. They also need to find expired packs to remove, and packs to sell before they expire.

## Scope
In: receive a batch, get a batch, sellable stock of one medicine, expired list, near-expiry list.
Out: correcting or removing batches, sales and FEFO deduction, the list of low-stock medicines,
authentication (no 403 cases).

## Decisions made
- Near expiry: 90 days by default, adjustable per request.
- Sellable stock: its own endpoint; the catalogue API does not change.
- Receiving a batch for an inactive medicine: rejected with 422.

## Pharmacy rules
- Expired means `expiry_date < today`. A batch expiring today can still be sold.
- Sellable stock = sum of `quantity_remaining` over non-expired batches, 0 if there are none.
- `lowStock` = sellable stock `<= medicines.reorder_level`.
- On receipt, `quantity_remaining = quantity_received` and `received_at` = now.
- Stock is never negative: `quantityReceived` must be > 0, and nothing here reduces stock.
- No update or delete of batches, to keep the history.
- FEFO and prescription checks apply when dispensing, so they belong to the sales feature.
- `purchase_price` is `BigDecimal` / `NUMERIC(10,2)`, the cost of one pack.

## API contract

| Method and path | Success | Errors |
|---|---|---|
| `POST /api/v1/batches` | 201, body, `Location` header | 400, 409, 422 |
| `GET /api/v1/batches/{id}` | 200 | 400, 404 |
| `GET /api/v1/batches/expired?page=&size=` | 200, page | none specific |
| `GET /api/v1/batches/near-expiry?days=90&page=&size=` | 200, page | 400 |
| `GET /api/v1/medicines/{id}/stock` | 200 (also for inactive medicines) | 400, 404 |

**Request fields** (all required)

| Field | Rule |
|---|---|
| `medicineId` | existing, active medicine |
| `batchNumber` | not blank, max 50 |
| `expiryDate` | string `YYYY-MM-DD` with a four-digit year, today or later |
| `quantityReceived` | whole number of packs, > 0 |
| `purchasePrice` | >= 0, max 8 integer and 2 decimal digits |

**Batch response:** `id`, `medicineId`, `medicineName`, `batchNumber`, `expiryDate`,
`quantityReceived`, `quantityRemaining`, `purchasePrice`, `receivedAt` (UTC).

**Stock response:** `medicineId`, `sellableQuantity` (64-bit), `reorderLevel`, `lowStock`.

**Lists:** batch responses in the same page format as the catalogue (`content`, `page`).
- Only batches with `quantity_remaining > 0`, always ordered by `expiryDate` then `id`.
- Near expiry covers today to today + `days` inclusive; `days` is 0 to 365.
- Paging works as in the catalogue: pages start at 0, default size 20, maximum 100. A larger size is
  reduced to 100, and an invalid `page` or `size` is read as its default, not rejected.

**Error body:** the existing `ErrorResponse`.

## Edge and error cases
- Checks on receipt run in this order: request validation (400), medicine (422), expiry date (422),
  duplicate (409). The first failure is returned; validation lists all its field errors.
- Unknown or inactive medicine on receipt: 422. Already expired batch on receipt: 422.
- Same batch number for the same medicine: 409, also when two requests arrive together and the
  database constraint `uk_medicine_batches_number` fails. The same number for another medicine is
  accepted.
- `batchNumber` is stored and compared exactly as sent, including case and spaces.
- `quantityRemaining` or `receivedAt` in the request is ignored.
- Unknown batch, or unknown medicine on the stock endpoint: 404.
- Malformed JSON, non-numeric id, decimal `quantityReceived`: 400.
- `expiryDate` that does not exist (`2002-02-30`) or is a number, array or date-time: 400.
- `days` outside 0 to 365: 400 with a field error on `days`. Non-numeric `days`: 400. Empty `days`
  is read as 90.
- `sort` on the two lists is ignored, because their order is fixed.
- The lists include batches of inactive medicines, because the packs are still on the shelf.
- Update, delete and `GET /api/v1/batches` are not offered: 405 with an `ErrorResponse` body.

## Acceptance criteria
The database may already hold the rows of `db/demo-data.sql`, and the two lists cannot be filtered by
medicine. Integration tests therefore replace the `Clock` with one fixed at `2001-03-10T12:00:00Z`,
zone UTC. The demo batches expire much later, so they appear in neither list and exact contents can
be checked. Tests create their own medicines. They insert expired, partly used or empty batches
directly in the database, because the API cannot create them. Below, today is `2001-03-10`.

1. Receiving 100 packs expiring on `2002-05-10` (14 months) at `1.45` returns 201, `Location`, and
   `quantityRemaining = 100`, even if the body also contains `quantityRemaining = 5`.
2. The same batch number for the same medicine returns 409; for another medicine, 201.
3. A batch that expired on `2001-03-09` returns 422; one expiring on `2001-03-10` returns 201.
4. An unknown medicine (`999999`) and an inactive medicine each return 422.
5. `quantityReceived = 0`, `purchasePrice = -0.01` and a blank `batchNumber` in one request return 400
   with 3 field errors.
6. With 12 packs left in a batch expired on `2001-03-09` and 100 in one expiring on `2002-05-10`,
   `sellableQuantity` is 100.
7. With reorder level 30: 31 sellable packs give `lowStock = false`; 30 give `true`.
8. A medicine without batches has `sellableQuantity = 0` and `lowStock = true`.
9. Stock of the unknown medicine `999999` returns 404.
10. The expired list contains a batch that expired on `2001-03-09`, not one expiring on `2001-03-10`.
11. Without `days`, the near-expiry list contains batches expiring on `2001-03-10` and `2001-06-08`
    (90 days), not on `2001-06-09` (91 days) or `2001-03-09`.
12. `days=30` includes a batch expiring on `2001-04-09` and leaves out `2001-04-10` (31 days);
    `days=0` returns only batches expiring today; `days=365` returns 200; `days=-1` and `days=366`
    return 400 with one field error on `days`; `days=abc` returns 400.
13. A batch with no packs left appears in neither list.
14. Both lists return the earliest expiry first, and the lower `id` first for the same date. Adding
    `sort=purchasePrice,desc` or `sort=unknownField` returns 200 with the same order.
15. `GET /api/v1/batches/{id}` of the batch from criterion 1 returns 200 with the same values,
    including `receivedAt`; `999999` returns 404; `abc` returns 400.
16. If the duplicate check passes but the database rejects the batch number, the response is 409 and
    its message speaks of a batch, not of a medicine SKU.
17. `quantityReceived = 1.5`, `purchasePrice = 1.455`, a 51-character `batchNumber`, a missing
    `expiryDate`, and `expiryDate` as `"2002-02-30"`, `"2002-05-10T00:00:00"` or `11817` each return
    400. `purchasePrice = 0.00` and a 50-character `batchNumber` are accepted.
18. A batch that is both expired and a duplicate returns 422.
19. Stock of an inactive medicine with 5 valid packs returns 200 with `sellableQuantity = 5`, and its
    batch appears in the near-expiry list if it expires within the period.
20. Two valid batches of 2147483647 packs give `sellableQuantity = 4294967294`.
21. On both lists, `size=500` reports `page.size = 100` and no `size` reports 20. With 3 matching
    batches, `size=2&page=1` returns the third and `page.totalElements = 3`.
22. `PUT` and `DELETE` on `/api/v1/batches/{id}` return 405, and the row is unchanged.
23. With the clock at `2001-03-10T23:30:00Z` in zone `+02:00`, today is `2001-03-11`: a batch expiring
    on `2001-03-10` returns 422.

## Implementation outline
Base package `com.ynshb`; JavaDoc on every method.

| Layer | Classes |
|---|---|
| `entity` | `MedicineBatch` (`LAZY` medicine) |
| `repository` | `MedicineBatchRepository` (duplicate check, both lists, stock sum) |
| `dto` | `BatchCreateRequest`, `BatchResponse`, `StockResponse` |
| `mapper` | `BatchMapper` (MapStruct, `unmappedTargetPolicy = ERROR`), also for `StockResponse` |
| `service`, `service.impl` | `BatchService`, `StockService` and their implementations |
| `controller` | `BatchController`, `StockController` |
| `config` | a `Clock` bean using the server's zone |

- Reuse `MedicineRepository`, the exceptions, `ErrorResponse`, `PagedModel`, and the structure of
  `MedicineServiceImpl` and `MedicineController`.
- Services read today once per request from the `Clock` and pass it to the queries. No query uses
  `CURRENT_DATE`, which would ignore the `Clock`.
- `receivedAt` comes from the same `Clock`, cut to microseconds: PostgreSQL stores no more, so the
  `POST` and `GET` responses match.
- `GlobalExceptionHandler`, two changes: map `uk_medicine_batches_number` to 409 with a message for
  batches, and list invalid request parameters (`HandlerMethodValidationException`) in `fieldErrors`.
- Do not put `@Validated` on the controllers: `days` would then fail with another exception and
  return 500.
- The default date parsing also accepts numbers, arrays and date-times, so `expiryDate` needs strict
  parsing.
- Avoid N+1 with an entity graph on the medicine. Calculate the stock sum in the database, as `Long`.
- Documentation: hand-written `docs/api/batches.yaml` (OpenAPI) for all five endpoints, and a
  `batches` entry in `DOC.md`.
- No new dependency.

## Verification
- `BatchServiceImplTest` and `StockServiceImplTest` (Mockito, fixed `Clock`).
- `BatchControllerTest` and `StockControllerTest` (`@WebMvcTest`).
- `MedicineBatchRepositoryIT` and `BatchApiIT` on PostgreSQL, rolled back after each test and creating
  their own data.
- `mvn clean verify` with the `pharmacy-db` container running; all existing tests must still pass.

## Delivery
Branch `feature/batches`, started from `feature/medicine-code-base` because it needs the catalogue
code, through the pipeline in CLAUDE.md section 7. After approval it runs straight through, and stops
only if a problem comes up.

## Schema change
None. All fields map to existing columns of `medicine_batches` and `medicines`. The lists search all
medicines, which `idx_medicine_batches_expiry` (`medicine_id` first) does not help much; this is
acceptable for a small pharmacy.

## Open questions
Until answered, the default applies.

1. Which time zone decides "today"? Default: the server's zone, which must then match the pharmacy's.
2. Is there a ticket number? CLAUDE.md section 7 expects one in the branch name. Default: none, so
   `feature/batches`.
3. Can the same manufacturer batch arrive in two deliveries? `db/schema.sql` describes one row per
   delivery, but its unique constraint allows a batch number only once per medicine. Default: the
   second delivery returns 409. Accepting it needs a schema change or a way to add packs to a batch.
4. How is a typing mistake in a received batch corrected? Default: not possible through the API; a
   correction with history would be a separate feature.
5. Should batch numbers ignore case and surrounding spaces (`DOL-A2` / `dol-a2`)? Default: no, like
   the database constraint.
6. Should a very distant expiry date, such as `2072` typed for `2027`, be rejected? Default: accepted.
7. Should inactive medicines count in stock and in the lists? Default: yes, calculated like any other.
