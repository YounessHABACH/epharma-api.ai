package com.ynshb.api;

import static com.ynshb.BatchTestData.NOW;
import static com.ynshb.BatchTestData.delivery;
import static com.ynshb.MedicineTestData.medicine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.ynshb.BatchTestData.SettableClock;
import com.ynshb.MedicineTestData;
import com.ynshb.entity.Category;
import com.ynshb.entity.Medicine;
import com.ynshb.repository.CategoryRepository;
import com.ynshb.repository.MedicineBatchRepository;
import com.ynshb.repository.MedicineRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acceptance criteria and edge cases of docs/specs/batches.md against the whole application.
 * The clock is fixed, so the demo batches appear in neither list. Every test is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BatchApiIT {

    private static final String BASE = "/api/v1/batches";
    private static final String EXPIRED = BASE + "/expired";
    private static final String NEAR = BASE + "/near-expiry";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private MedicineRepository medicineRepository;
    @MockitoSpyBean
    private MedicineBatchRepository batchRepository;
    @TestBean
    private Clock clock;

    private Category category;
    private Medicine medicine;

    static Clock clock() {
        return new SettableClock();
    }

    /** Resets the clock and creates the medicine of a test. */
    @BeforeEach
    void createMedicine() {
        ((SettableClock) clock).set(NOW, ZoneOffset.UTC);
        category = categoryRepository.saveAndFlush(MedicineTestData.category());
        medicine = newMedicine("TEST-BATCH-A", true);
    }

    /** Status, location and JSON body of one call. */
    private record Reply(int status, String location, JsonNode body) {
    }

    private Medicine newMedicine(String sku, boolean active) {
        return medicineRepository.saveAndFlush(medicine(sku, category).active(active).reorderLevel(30).build());
    }

    /** Sends a request, then empties the persistence context so that later calls read the database. */
    private Reply send(MockHttpServletRequestBuilder request) throws Exception {
        var response = mockMvc.perform(request).andReturn().getResponse();
        if (response.getStatus() < 300) {
            entityManager.flush();
            entityManager.clear();
        }
        String content = response.getContentAsString();
        return new Reply(response.getStatus(), response.getHeader("Location"),
                content.isEmpty() ? null : jsonMapper.readTree(content));
    }

    private Reply receive(String json) throws Exception {
        return send(post(BASE).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private Reply receive(Map<String, Object> body) throws Exception {
        return receive(jsonMapper.writeValueAsString(body));
    }

    private Map<String, Object> with(String field, Object value) {
        Map<String, Object> body = delivery(medicine.getId());
        body.put(field, value);
        return body;
    }

    /** The delivery of criterion 1 with one field written as raw JSON. */
    private String rawDelivery(String field, String rawValue) {
        String marker = "__RAW__";
        return jsonMapper.writeValueAsString(with(field, marker)).replace("\"" + marker + "\"", rawValue);
    }

    /** Inserts a batch directly, because the API cannot create expired or used ones. */
    private long insert(Medicine owner, String number, String expiryDate, int received, int remaining,
            String price) {
        return jdbcTemplate.queryForObject("""
                insert into medicine_batches (medicine_id, batch_number, expiry_date, quantity_received,
                    quantity_remaining, purchase_price)
                values (?, ?, ?::date, ?, ?, ?) returning id
                """, Long.class, owner.getId(), number, expiryDate, received, remaining, new BigDecimal(price));
    }

    private long insert(String number, String expiryDate) {
        return insert(medicine, number, expiryDate, 10, 10, "1.45");
    }

    private Reply stockOf(Object medicineId) throws Exception {
        return send(get("/api/v1/medicines/" + medicineId + "/stock"));
    }

    private int batchCount() {
        return jdbcTemplate.queryForObject("select count(*) from medicine_batches where medicine_id = ?",
                Integer.class, medicine.getId());
    }

    private Map<String, Object> row(long id) {
        return jdbcTemplate.queryForMap("select * from medicine_batches where id = ?", id);
    }

    private static List<String> numbers(Reply page) {
        return page.body().get("content").valueStream().map(node -> node.get("batchNumber").asString()).toList();
    }

    private static List<String> errorFields(Reply reply) {
        return reply.body().get("fieldErrors").valueStream().map(node -> node.get("field").asString()).toList();
    }

    // Criterion 1

    @Test
    void should_return201WithLocationAndFullRemaining_when_batchIsReceived() throws Exception {
        // Arrange
        Map<String, Object> body = with("quantityRemaining", 5);

        // Act
        Reply reply = receive(body);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(201);
            softly.assertThat(reply.location()).endsWith(BASE + "/" + reply.body().get("id").asLong());
            softly.assertThat(reply.body().propertyNames()).containsExactlyInAnyOrder("id", "medicineId",
                    "medicineName", "batchNumber", "expiryDate", "quantityReceived", "quantityRemaining",
                    "purchasePrice", "receivedAt");
            softly.assertThat(reply.body().get("medicineId").asLong()).isEqualTo(medicine.getId());
            softly.assertThat(reply.body().get("medicineName").asString()).isEqualTo("TEST-BATCH-A");
            softly.assertThat(reply.body().get("batchNumber").asString()).isEqualTo("TEST-LOT-1");
            softly.assertThat(reply.body().get("expiryDate").asString()).isEqualTo("2002-05-10");
            softly.assertThat(reply.body().get("quantityReceived").asInt()).isEqualTo(100);
            softly.assertThat(reply.body().get("quantityRemaining").asInt()).isEqualTo(100);
            softly.assertThat(reply.body().get("purchasePrice").asDecimal()).isEqualByComparingTo("1.45");
            softly.assertThat(reply.body().get("receivedAt").asString()).isEqualTo("2001-03-10T12:00:00Z");
        });
    }

    // Edge case: receivedAt in the request is ignored

    @Test
    void should_useClockTime_when_requestContainsReceivedAt() throws Exception {
        // Arrange
        Map<String, Object> body = with("receivedAt", "1999-01-01T00:00:00Z");

        // Act
        Reply reply = receive(body);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(201);
            softly.assertThat(reply.body().get("receivedAt").asString()).isEqualTo("2001-03-10T12:00:00Z");
        });
    }

    // Criterion 2

    @Test
    void should_return409ForSameMedicineAnd201ForAnother_when_batchNumberIsRepeated() throws Exception {
        // Arrange
        receive(delivery(medicine.getId()));
        Medicine other = newMedicine("TEST-BATCH-B", true);

        // Act
        Reply same = receive(delivery(medicine.getId()));
        Reply another = receive(delivery(other.getId()));

        // Assert
        assertThat(List.of(same.status(), another.status())).containsExactly(409, 201);
    }

    // Edge case: batch numbers are stored and compared exactly as sent

    @Test
    void should_keepBatchNumbersDistinct_when_theyDifferInCaseOrSpaces() throws Exception {
        // Arrange
        receive(with("batchNumber", "Test-Lot"));

        // Act
        List<Reply> replies = List.of(
                receive(with("batchNumber", "test-lot")),
                receive(with("batchNumber", " Test-Lot")),
                receive(with("batchNumber", "Test-Lot ")));
        List<String> stored = jdbcTemplate.queryForList(
                "select batch_number from medicine_batches where medicine_id = ? order by id",
                String.class, medicine.getId());

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(replies).extracting(Reply::status).containsExactly(201, 201, 201);
            softly.assertThat(stored).containsExactly("Test-Lot", "test-lot", " Test-Lot", "Test-Lot ");
        });
    }

    // Criterion 3

    @Test
    void should_return422ForYesterdayAnd201ForToday_when_expiryDateIsAtTheBoundary() throws Exception {
        // Arrange
        Map<String, Object> yesterday = with("expiryDate", "2001-03-09");
        Map<String, Object> today = with("expiryDate", "2001-03-10");

        // Act
        Reply expired = receive(yesterday);
        Reply lastDay = receive(today);

        // Assert
        assertThat(List.of(expired.status(), lastDay.status())).containsExactly(422, 201);
    }

    // Criterion 4

    @Test
    void should_return422_when_medicineIsUnknownOrInactive() throws Exception {
        // Arrange
        Medicine inactive = newMedicine("TEST-BATCH-OFF", false);

        // Act
        Reply unknown = receive(delivery(999999L));
        Reply withdrawn = receive(delivery(inactive.getId()));

        // Assert
        assertThat(List.of(unknown.status(), withdrawn.status())).containsExactly(422, 422);
    }

    // Criterion 5

    @Test
    void should_return400With3FieldErrors_when_quantityPriceAndNumberAreInvalid() throws Exception {
        // Arrange
        Map<String, Object> body = with("quantityReceived", 0);
        body.put("purchasePrice", new BigDecimal("-0.01"));
        body.put("batchNumber", "  ");

        // Act
        Reply reply = receive(body);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(400);
            softly.assertThat(errorFields(reply))
                    .containsExactlyInAnyOrder("quantityReceived", "purchasePrice", "batchNumber");
        });
    }

    // Edge case: order of checks

    @Test
    void should_return400_when_requestIsInvalidAndMedicineIsUnknownAndBatchExpired() throws Exception {
        // Arrange
        Map<String, Object> body = delivery(999999L);
        body.put("expiryDate", "2001-03-09");
        body.put("quantityReceived", 0);

        // Act
        Reply reply = receive(body);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(400);
            softly.assertThat(errorFields(reply)).containsExactly("quantityReceived");
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void should_reportMedicine_when_medicineCannotReceiveAndBatchIsExpired(boolean unknown) throws Exception {
        // Arrange
        long id = unknown ? 999999L : newMedicine("TEST-BATCH-OFF", false).getId();
        Map<String, Object> body = delivery(id);
        body.put("expiryDate", "2001-03-09");

        // Act
        Reply reply = receive(body);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(422);
            softly.assertThat(reply.body().get("message").asString())
                    .contains("Medicine " + id)
                    .doesNotContain("expired");
        });
    }

    @Test
    void should_return422NotConflict_when_medicineIsInactiveAndBatchNumberIsTaken() throws Exception {
        // Arrange
        Medicine inactive = newMedicine("TEST-BATCH-OFF", false);
        insert(inactive, "TEST-LOT-1", "2002-05-10", 10, 10, "1.45");

        // Act
        Reply reply = receive(delivery(inactive.getId()));

        // Assert
        assertThat(reply.status()).isEqualTo(422);
    }

    // Criterion 6

    @Test
    void should_countOnlyNonExpiredPacks_when_readingStock() throws Exception {
        // Arrange
        insert(medicine, "TEST-OLD", "2001-03-09", 20, 12, "1.45");
        insert(medicine, "TEST-NEW", "2002-05-10", 100, 100, "1.45");

        // Act
        Reply reply = stockOf(medicine.getId());

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(200);
            softly.assertThat(reply.body().propertyNames())
                    .containsExactlyInAnyOrder("medicineId", "sellableQuantity", "reorderLevel", "lowStock");
            softly.assertThat(reply.body().get("medicineId").asLong()).isEqualTo(medicine.getId());
            softly.assertThat(reply.body().get("sellableQuantity").asLong()).isEqualTo(100);
            softly.assertThat(reply.body().get("reorderLevel").asInt()).isEqualTo(30);
        });
    }

    // Criterion 7

    @ParameterizedTest
    @ValueSource(ints = {31, 30})
    void should_flagLowStock_when_sellablePacksReachTheReorderLevel(int packs) throws Exception {
        // Arrange
        insert(medicine, "TEST-LOT", "2002-05-10", packs, packs, "1.45");

        // Act
        Reply reply = stockOf(medicine.getId());

        // Assert
        assertThat(reply.body().get("lowStock").booleanValue()).isEqualTo(packs <= 30);
    }

    // Criterion 8

    @Test
    void should_returnZeroAndLowStock_when_medicineHasNoBatches() throws Exception {
        // Arrange
        Long id = medicine.getId();

        // Act
        Reply reply = stockOf(id);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(200);
            softly.assertThat(reply.body().get("sellableQuantity").asLong()).isZero();
            softly.assertThat(reply.body().get("lowStock").booleanValue()).isTrue();
        });
    }

    // Criterion 9

    @Test
    void should_return404_when_readingStockOfUnknownMedicine() throws Exception {
        // Arrange
        long id = 999999L;

        // Act
        Reply reply = stockOf(id);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(404);
            softly.assertThat(reply.body().get("path").asString()).isEqualTo("/api/v1/medicines/999999/stock");
        });
    }

    // Criterion 10

    @Test
    void should_listOnlyYesterdayAsExpired_when_batchesAreAtTheBoundary() throws Exception {
        // Arrange
        insert("TEST-YESTERDAY", "2001-03-09");
        insert("TEST-TODAY", "2001-03-10");

        // Act
        Reply reply = send(get(EXPIRED));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(200);
            softly.assertThat(numbers(reply)).containsExactly("TEST-YESTERDAY");
        });
    }

    // Criterion 11

    @ParameterizedTest
    @ValueSource(strings = {"", "?days="})
    void should_cover90Days_when_daysIsAbsentOrEmpty(String query) throws Exception {
        // Arrange
        insert("TEST-D-1", "2001-03-09");
        insert("TEST-D0", "2001-03-10");
        insert("TEST-D90", "2001-06-08");
        insert("TEST-D91", "2001-06-09");

        // Act
        Reply reply = send(get(NEAR + query));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(200);
            softly.assertThat(numbers(reply)).containsExactly("TEST-D0", "TEST-D90");
        });
    }

    // Criterion 12

    @Test
    void should_applyThePeriod_when_daysIsGiven() throws Exception {
        // Arrange
        insert("TEST-D-1", "2001-03-09");
        insert("TEST-D0", "2001-03-10");
        insert("TEST-D1", "2001-03-11");
        insert("TEST-D30", "2001-04-09");
        insert("TEST-D31", "2001-04-10");
        insert("TEST-D365", "2002-03-10");
        insert("TEST-D366", "2002-03-11");

        // Act
        Reply thirty = send(get(NEAR).param("days", "30"));
        Reply zero = send(get(NEAR).param("days", "0"));
        Reply year = send(get(NEAR).param("days", "365"));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(numbers(thirty)).containsExactly("TEST-D0", "TEST-D1", "TEST-D30");
            softly.assertThat(numbers(zero)).containsExactly("TEST-D0");
            softly.assertThat(year.status()).isEqualTo(200);
            softly.assertThat(numbers(year))
                    .containsExactly("TEST-D0", "TEST-D1", "TEST-D30", "TEST-D31", "TEST-D365");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "366"})
    void should_return400WithOneDaysFieldError_when_daysIsOutOfRange(String days) throws Exception {
        // Arrange
        var request = get(NEAR).param("days", days);

        // Act
        Reply reply = send(request);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(400);
            softly.assertThat(errorFields(reply)).containsExactly("days");
        });
    }

    @Test
    void should_return400_when_daysIsNotNumeric() throws Exception {
        // Arrange
        var request = get(NEAR).param("days", "abc");

        // Act
        Reply reply = send(request);

        // Assert
        assertThat(reply.status()).isEqualTo(400);
    }

    // Criterion 13

    @Test
    void should_hideEmptyBatchFromBothLists_when_noPacksAreLeft() throws Exception {
        // Arrange
        insert(medicine, "TEST-EMPTY-OLD", "2001-03-09", 10, 0, "1.45");
        insert(medicine, "TEST-EMPTY-NEAR", "2001-03-20", 10, 0, "1.45");
        insert(medicine, "TEST-LAST-OLD", "2001-03-09", 10, 1, "1.45");
        insert(medicine, "TEST-LAST-NEAR", "2001-03-20", 10, 1, "1.45");

        // Act
        Reply expired = send(get(EXPIRED));
        Reply near = send(get(NEAR));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(numbers(expired)).containsExactly("TEST-LAST-OLD");
            softly.assertThat(numbers(near)).containsExactly("TEST-LAST-NEAR");
        });
    }

    // Criterion 14 and edge case: sort is ignored

    @ParameterizedTest
    @ValueSource(strings = {"", "?sort=purchasePrice,desc", "?sort=unknownField"})
    void should_orderByExpiryThenId_when_listingWithAnySort(String query) throws Exception {
        // Arrange: inserted out of date order, and prices would reverse the order
        long oldLow = insert(medicine, "TEST-OLD-LOW-ID", "2001-03-05", 10, 10, "1.00");
        insert(medicine, "TEST-OLD-HIGH-ID", "2001-03-05", 10, 10, "9.00");
        insert(medicine, "TEST-OLD-EARLIEST", "2001-03-01", 10, 10, "0.50");
        long nearLow = insert(medicine, "TEST-NEAR-LOW-ID", "2001-04-05", 10, 10, "1.00");
        insert(medicine, "TEST-NEAR-HIGH-ID", "2001-04-05", 10, 10, "9.00");
        insert(medicine, "TEST-NEAR-EARLIEST", "2001-04-01", 10, 10, "0.50");
        // Rewriting the rows moves them on disk, so the order cannot come from storage
        jdbcTemplate.update("update medicine_batches set quantity_remaining = 9 where id in (?, ?)",
                oldLow, nearLow);

        // Act
        Reply expired = send(get(EXPIRED + query));
        Reply near = send(get(NEAR + query));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(expired.status()).isEqualTo(200);
            softly.assertThat(near.status()).isEqualTo(200);
            softly.assertThat(numbers(expired))
                    .containsExactly("TEST-OLD-EARLIEST", "TEST-OLD-LOW-ID", "TEST-OLD-HIGH-ID");
            softly.assertThat(numbers(near))
                    .containsExactly("TEST-NEAR-EARLIEST", "TEST-NEAR-LOW-ID", "TEST-NEAR-HIGH-ID");
        });
    }

    // Criterion 15

    @Test
    void should_returnSameValues_when_receivedBatchIsRead() throws Exception {
        // Arrange: a clock finer than the database can store
        ((SettableClock) clock).set(Instant.parse("2001-03-10T12:00:00.123456789Z"), ZoneOffset.UTC);
        Reply created = receive(with("purchasePrice", new BigDecimal("1.4")));

        // Act
        Reply read = send(get(BASE + "/" + created.body().get("id").asLong()));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(read.status()).isEqualTo(200);
            softly.assertThat(read.body()).isEqualTo(created.body());
            softly.assertThat(read.body().get("receivedAt").asString())
                    .isEqualTo("2001-03-10T12:00:00.123456Z");
        });
    }

    @Test
    void should_return404ForUnknownAnd400ForText_when_readingABatch() throws Exception {
        // Arrange
        var unknownRequest = get(BASE + "/999999");
        var textRequest = get(BASE + "/abc");

        // Act
        Reply unknown = send(unknownRequest);
        Reply text = send(textRequest);

        // Assert
        assertThat(List.of(unknown.status(), text.status())).containsExactly(404, 400);
    }

    // Criterion 16

    @Test
    void should_return409SpeakingOfABatch_when_databaseRejectsNumberThatPassedTheCheck() throws Exception {
        // Arrange: the check answers as it would before a simultaneous receipt commits
        insert("TEST-LOT-1", "2002-05-10");
        doReturn(false).when(batchRepository).existsByMedicineIdAndBatchNumber(anyLong(), anyString());

        // Act
        Reply reply = receive(delivery(medicine.getId()));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(409);
            softly.assertThat(reply.body().get("message").asString())
                    .containsIgnoringCase("batch")
                    .doesNotContain("SKU");
        });
    }

    // Criterion 17 and edge cases: strict values

    @ParameterizedTest
    @ValueSource(strings = {"\"2002-02-30\"", "\"2002-05-10T00:00:00\"", "11817", "[2002,5,10]",
            "\"2002-05-10Z\"", "\"2002-5-10\"", "\"02-05-10\"", "\"+12002-05-10\"", "\"-2002-05-10\"",
            "\" 2002-05-10\"", "\"\"", "null", "true"})
    void should_return400AndStoreNothing_when_expiryDateIsNotAStrictDate(String rawDate) throws Exception {
        // Arrange
        String body = rawDelivery("expiryDate", rawDate);

        // Act
        Reply reply = receive(body);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(400);
            softly.assertThat(batchCount()).isZero();
        });
    }

    @Test
    void should_return400_when_expiryDateIsMissing() throws Exception {
        // Arrange
        Map<String, Object> body = delivery(medicine.getId());
        body.remove("expiryDate");

        // Act
        Reply reply = receive(body);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(400);
            softly.assertThat(errorFields(reply)).containsExactly("expiryDate");
        });
    }

    @Test
    void should_return400_when_quantityOrPriceOrNumberBreaksItsFormat() throws Exception {
        // Arrange
        String decimalQuantity = rawDelivery("quantityReceived", "1.5");
        String threeDecimals = rawDelivery("purchasePrice", "1.455");
        Map<String, Object> longNumber = with("batchNumber", "x".repeat(51));

        // Act
        List<Integer> statuses = new ArrayList<>();
        statuses.add(receive(decimalQuantity).status());
        statuses.add(receive(threeDecimals).status());
        statuses.add(receive(longNumber).status());

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(statuses).containsExactly(400, 400, 400);
            softly.assertThat(batchCount()).isZero();
        });
    }

    @Test
    void should_return201_when_priceIsZeroAndNumberHas50Characters() throws Exception {
        // Arrange
        Map<String, Object> body = with("batchNumber", "x".repeat(50));
        body.put("purchasePrice", new BigDecimal("0.00"));

        // Act
        Reply reply = receive(body);

        // Assert
        assertThat(reply.status()).isEqualTo(201);
    }

    @Test
    void should_return201_when_quantityAndPriceAreTheLargestAllowed() throws Exception {
        // Arrange
        Map<String, Object> body = with("quantityReceived", Integer.MAX_VALUE);
        body.put("purchasePrice", new BigDecimal("99999999.99"));

        // Act
        Reply reply = receive(body);

        // Assert
        assertThat(reply.status()).isEqualTo(201);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2147483648", "-1", "\"abc\""})
    void should_return400_when_quantityIsNotAPositivePackCount(String rawQuantity) throws Exception {
        // Arrange
        String body = rawDelivery("quantityReceived", rawQuantity);

        // Act
        Reply reply = receive(body);

        // Assert
        assertThat(reply.status()).isEqualTo(400);
    }

    @Test
    void should_return400_when_jsonIsMalformed() throws Exception {
        // Arrange
        String body = "{\"medicineId\":";

        // Act
        Reply reply = receive(body);

        // Assert
        assertThat(reply.status()).isEqualTo(400);
    }

    @Test
    void should_return400_when_medicineIdOnStockIsNotNumeric() throws Exception {
        // Arrange
        String id = "abc";

        // Act
        Reply reply = stockOf(id);

        // Assert
        assertThat(reply.status()).isEqualTo(400);
    }

    // Criterion 18

    @Test
    void should_return422_when_batchIsExpiredAndDuplicate() throws Exception {
        // Arrange
        insert("TEST-LOT-1", "2001-03-09");

        // Act
        Reply reply = receive(with("expiryDate", "2001-03-09"));

        // Assert
        assertThat(reply.status()).isEqualTo(422);
    }

    // Criterion 19 and edge case: lists include batches of inactive medicines

    @Test
    void should_countAndListPacks_when_medicineIsInactive() throws Exception {
        // Arrange
        Medicine inactive = newMedicine("TEST-BATCH-OFF", false);
        insert(inactive, "TEST-OFF-NEAR", "2001-03-20", 5, 5, "1.45");
        insert(inactive, "TEST-OFF-OLD", "2001-03-09", 5, 5, "1.45");

        // Act
        Reply stock = stockOf(inactive.getId());
        Reply near = send(get(NEAR));
        Reply expired = send(get(EXPIRED));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(stock.status()).isEqualTo(200);
            softly.assertThat(stock.body().get("sellableQuantity").asLong()).isEqualTo(5);
            softly.assertThat(numbers(near)).containsExactly("TEST-OFF-NEAR");
            softly.assertThat(numbers(expired)).containsExactly("TEST-OFF-OLD");
        });
    }

    // Criterion 20

    @Test
    void should_returnA64BitSum_when_batchesExceedTheIntegerRange() throws Exception {
        // Arrange
        insert(medicine, "TEST-BIG-1", "2002-05-10", Integer.MAX_VALUE, Integer.MAX_VALUE, "1.45");
        insert(medicine, "TEST-BIG-2", "2002-05-10", Integer.MAX_VALUE, Integer.MAX_VALUE, "1.45");

        // Act
        Reply reply = stockOf(medicine.getId());

        // Assert
        assertThat(reply.body().get("sellableQuantity").asLong()).isEqualTo(4294967294L);
    }

    // Criterion 21

    @ParameterizedTest
    @ValueSource(strings = {EXPIRED, NEAR})
    void should_capAndDefaultThePageSize_when_listing(String path) throws Exception {
        // Arrange
        var largeRequest = get(path).param("size", "500");
        var defaultRequest = get(path);

        // Act
        Reply large = send(largeRequest);
        Reply defaults = send(defaultRequest);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(large.body().get("page").get("size").asInt()).isEqualTo(100);
            softly.assertThat(defaults.body().get("page").get("size").asInt()).isEqualTo(20);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {EXPIRED, NEAR})
    void should_returnTheThirdBatch_when_secondPageOfTwoIsRequested(String path) throws Exception {
        // Arrange
        String month = path.equals(EXPIRED) ? "2001-02-" : "2001-04-";
        insert("TEST-3", month + "03");
        insert("TEST-1", month + "01");
        insert("TEST-2", month + "02");

        // Act
        Reply reply = send(get(path).param("size", "2").param("page", "1"));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(numbers(reply)).containsExactly("TEST-3");
            softly.assertThat(reply.body().get("page").get("totalElements").asInt()).isEqualTo(3);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"?page=abc&size=abc", "?page=-1&size=0", "?page=&size=-5"})
    void should_useDefaults_when_pageOrSizeIsInvalid(String query) throws Exception {
        // Arrange
        insert("TEST-OLD", "2001-03-09");
        insert("TEST-NEAR", "2001-03-20");

        // Act
        Reply expired = send(get(EXPIRED + query));
        Reply near = send(get(NEAR + query));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(expired.status()).isEqualTo(200);
            softly.assertThat(near.status()).isEqualTo(200);
            softly.assertThat(numbers(expired)).containsExactly("TEST-OLD");
            softly.assertThat(numbers(near)).containsExactly("TEST-NEAR");
            softly.assertThat(expired.body().get("page").get("number").asInt()).isZero();
            softly.assertThat(expired.body().get("page").get("size").asInt()).isEqualTo(20);
            softly.assertThat(near.body().get("page").get("size").asInt()).isEqualTo(20);
        });
    }

    // Criterion 22

    @Test
    void should_return405AndKeepTheRow_when_batchIsUpdatedOrDeleted() throws Exception {
        // Arrange
        long id = insert("TEST-LOT-1", "2002-05-10");
        Map<String, Object> before = row(id);
        String body = jsonMapper.writeValueAsString(with("quantityReceived", 1));

        // Act
        Reply update = send(put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body));
        Reply deletion = send(delete(BASE + "/" + id));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(List.of(update.status(), deletion.status())).containsExactly(405, 405);
            softly.assertThat(row(id)).isEqualTo(before);
        });
    }

    // Edge case: update, delete and GET /api/v1/batches are not offered

    @Test
    void should_return405WithErrorBody_when_operationIsNotOffered() throws Exception {
        // Arrange
        long id = insert("TEST-LOT-1", "2002-05-10");
        List<MockHttpServletRequestBuilder> requests = List.of(
                get(BASE), put(BASE), delete(BASE), patch(BASE + "/" + id), put(BASE + "/" + id),
                delete(BASE + "/" + id));

        // Act
        List<Reply> replies = new ArrayList<>();
        for (MockHttpServletRequestBuilder request : requests) {
            replies.add(send(request));
        }

        // Assert
        assertSoftly(softly -> replies.forEach(reply -> {
            softly.assertThat(reply.status()).isEqualTo(405);
            softly.assertThat(reply.body().propertyNames()).containsExactlyInAnyOrder(
                    "timestamp", "status", "error", "message", "path", "fieldErrors");
        }));
    }

    // Criterion 23

    @Test
    void should_return422_when_theZoneHasAlreadyReachedTheNextDay() throws Exception {
        // Arrange
        ((SettableClock) clock).set(Instant.parse("2001-03-10T23:30:00Z"), ZoneOffset.ofHours(2));

        // Act
        Reply reply = receive(with("expiryDate", "2001-03-10"));

        // Assert
        assertThat(reply.status()).isEqualTo(422);
    }

    @Test
    void should_treatTheLocalDateAsToday_when_theZoneHasAlreadyReachedTheNextDay() throws Exception {
        // Arrange
        ((SettableClock) clock).set(Instant.parse("2001-03-10T23:30:00Z"), ZoneOffset.ofHours(2));
        insert("TEST-UTC-DAY", "2001-03-10");
        insert("TEST-LOCAL-DAY", "2001-03-11");

        // Act
        Reply stock = stockOf(medicine.getId());
        Reply expired = send(get(EXPIRED));
        Reply near = send(get(NEAR).param("days", "0"));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(stock.body().get("sellableQuantity").asLong()).isEqualTo(10);
            softly.assertThat(numbers(expired)).containsExactly("TEST-UTC-DAY");
            softly.assertThat(numbers(near)).containsExactly("TEST-LOCAL-DAY");
        });
    }
}
