package com.ynshb.api;

import static com.ynshb.MedicineTestData.efferalgan;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.ynshb.MedicineTestData;
import com.ynshb.repository.CategoryRepository;
import com.ynshb.repository.MedicineRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acceptance criteria and edge cases of docs/specs/catalog.md against the whole application.
 * Every test is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MedicineApiIT {

    private static final String BASE = "/api/v1/medicines";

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
    @MockitoSpyBean
    private MedicineRepository medicineRepository;

    private Long categoryId;

    /** Creates the category that the medicines of a test belong to. */
    @BeforeEach
    void createCategory() {
        categoryId = categoryRepository.saveAndFlush(MedicineTestData.category()).getId();
    }

    /** Status, headers and JSON body of one call. */
    private record Reply(int status, String location, JsonNode body) {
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

    private Reply create(Map<String, Object> body) throws Exception {
        return send(post(BASE).contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(body)));
    }

    private long createdId(Map<String, Object> body) throws Exception {
        Reply reply = create(body);
        assertThat(reply.status()).as("arrange: create").isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    private Reply update(long id, Map<String, Object> body) throws Exception {
        return send(put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(body)));
    }

    /** A second medicine that collides with Efferalgan on neither SKU nor pack. */
    private Map<String, Object> other(String sku, String name) {
        Map<String, Object> body = efferalgan(categoryId);
        body.put("sku", sku);
        body.put("name", name);
        return body;
    }

    private Map<String, Object> active(Map<String, Object> body, boolean active) {
        body.put("active", active);
        return body;
    }

    private static List<String> skus(Reply page) {
        return StreamSupport.stream(page.body().get("content").spliterator(), false)
                .map(node -> node.get("sku").asString())
                .toList();
    }

    @Test
    void should_return201WithLocationAndActive_when_medicineIsCreated() throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(categoryId);

        // Act
        Reply reply = create(body);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(201);
            softly.assertThat(reply.location()).endsWith(BASE + "/" + reply.body().get("id").asLong());
            softly.assertThat(reply.body().get("active").asBoolean()).isTrue();
            softly.assertThat(reply.body().propertyNames()).containsExactlyInAnyOrder("id", "name", "genericName",
                    "strength", "form", "unitsPerPack", "description", "price", "sku", "requiresPrescription",
                    "reorderLevel", "categoryId", "categoryName", "active", "createdAt", "updatedAt");
            softly.assertThat(reply.body().get("categoryName").asString()).startsWith("test-");
            softly.assertThat(reply.body().get("createdAt").asString()).endsWith("Z");
            softly.assertThat(reply.body().get("updatedAt").asString()).endsWith("Z");
        });
    }

    @Test
    void should_return409_when_skuIsAlreadyUsed() throws Exception {
        // Arrange
        createdId(efferalgan(categoryId));

        // Act
        Reply reply = create(other("PAIN-EFF-500", "Another name"));

        // Assert
        assertThat(reply.status()).isEqualTo(409);
    }

    @Test
    void should_return409For16UnitsAnd201For8Units_when_packIsRepeatedWithAnotherSku() throws Exception {
        // Arrange
        createdId(efferalgan(categoryId));
        Map<String, Object> samePack = efferalgan(categoryId);
        samePack.put("sku", "PAIN-EFF-500-B");
        Map<String, Object> smallerPack = efferalgan(categoryId);
        smallerPack.put("sku", "PAIN-EFF-500-B");
        smallerPack.put("unitsPerPack", 8);

        // Act
        Reply duplicate = create(samePack);
        Reply distinct = create(smallerPack);

        // Assert
        assertThat(List.of(duplicate.status(), distinct.status())).containsExactly(409, 201);
    }

    @Test
    void should_return400With3FieldErrors_when_priceUnitsAndNameAreInvalid() throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(categoryId);
        body.put("price", -0.01);
        body.put("unitsPerPack", 0);
        body.put("name", "  ");

        // Act
        Reply reply = create(body);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(400);
            softly.assertThat(reply.body().get("fieldErrors").valueStream().map(e -> e.get("field").asString()))
                    .containsExactlyInAnyOrder("price", "unitsPerPack", "name");
        });
    }

    @Test
    void should_return201_when_priceAndReorderLevelAreZero() throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(categoryId);
        body.put("price", 0.00);
        body.put("reorderLevel", 0);

        // Act
        Reply reply = create(body);

        // Assert
        assertThat(reply.status()).isEqualTo(201);
    }

    @Test
    void should_return422_when_categoryIsUnknownOnCreate() throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(999999L);

        // Act
        Reply reply = create(body);

        // Assert
        assertThat(reply.status()).isEqualTo(422);
    }

    @Test
    void should_return404_when_medicineDoesNotExist() throws Exception {
        // Arrange
        var request = get(BASE + "/999999");

        // Act
        Reply reply = send(request);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(404);
            softly.assertThat(reply.body().propertyNames()).containsExactlyInAnyOrder(
                    "timestamp", "status", "error", "message", "path", "fieldErrors");
            softly.assertThat(reply.body().get("path").asString()).isEqualTo(BASE + "/999999");
        });
    }

    @Test
    void should_return200WithNewPrice_when_priceIsChanged() throws Exception {
        // Arrange
        long id = createdId(efferalgan(categoryId));
        Map<String, Object> body = active(efferalgan(categoryId), true);
        body.put("price", 2.80);

        // Act
        Reply reply = update(id, body);
        Reply stored = send(get(BASE + "/" + id));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(200);
            softly.assertThat(reply.body().get("price").asDecimal()).isEqualByComparingTo("2.80");
            softly.assertThat(stored.body().get("price").asDecimal()).isEqualByComparingTo("2.80");
        });
    }

    @Test
    void should_keepRowAndHideItFromDefaultList_when_medicineIsDeleted() throws Exception {
        // Arrange
        long id = createdId(efferalgan(categoryId));

        // Act
        Reply deletion = send(delete(BASE + "/" + id));
        Integer rows = jdbcTemplate.queryForObject("select count(*) from medicines where id = ?", Integer.class, id);
        Reply single = send(get(BASE + "/" + id));
        Reply defaultList = send(get(BASE).param("search", "Efferalgan").param("size", "100"));
        Reply inactiveList = send(get(BASE).param("search", "Efferalgan").param("active", "false")
                .param("size", "100"));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(deletion.status()).isEqualTo(204);
            softly.assertThat(rows).isEqualTo(1);
            softly.assertThat(single.status()).isEqualTo(200);
            softly.assertThat(single.body().get("active").asBoolean()).isFalse();
            softly.assertThat(skus(defaultList)).doesNotContain("PAIN-EFF-500");
            softly.assertThat(skus(inactiveList)).contains("PAIN-EFF-500");
        });
    }

    @Test
    void should_reactivateMedicine_when_updatedWithActiveTrue() throws Exception {
        // Arrange
        long id = createdId(efferalgan(categoryId));
        send(delete(BASE + "/" + id));

        // Act
        Reply reply = update(id, active(efferalgan(categoryId), true));
        Reply list = send(get(BASE).param("search", "Efferalgan").param("size", "100"));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(200);
            softly.assertThat(reply.body().get("active").asBoolean()).isTrue();
            softly.assertThat(skus(list)).contains("PAIN-EFF-500");
        });
    }

    @Test
    void should_findMedicine_when_searchMatchesGenericNameParacetamol() throws Exception {
        // Arrange
        createdId(efferalgan(categoryId));

        // Act
        Reply reply = send(get(BASE).param("search", "para").param("categoryId", categoryId.toString()));

        // Assert
        assertThat(skus(reply)).containsExactly("PAIN-EFF-500");
    }

    @Test
    void should_findMedicine_when_searchMatchesOnlyGenericNameIgnoringCase() throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(categoryId);
        body.put("genericName", "Qxvbetamine");
        createdId(body);

        // Act
        Reply reply = send(get(BASE).param("search", "XVBETA"));

        // Assert
        assertThat(skus(reply)).containsExactly("PAIN-EFF-500");
    }

    @Test
    void should_capPageSizeAt100_when_size500IsRequested() throws Exception {
        // Arrange
        var request = get(BASE).param("size", "500");

        // Act
        Reply reply = send(request);

        // Assert
        assertThat(reply.body().get("page").get("size").asInt()).isEqualTo(100);
    }

    @Test
    void should_return409_when_updateTakesSkuOfAnotherMedicine() throws Exception {
        // Arrange
        createdId(efferalgan(categoryId));
        long id = createdId(other("TEST-OTHER", "Otherbrand"));

        // Act
        Reply reply = update(id, active(other("PAIN-EFF-500", "Otherbrand"), true));

        // Assert
        assertThat(reply.status()).isEqualTo(409);
    }

    @Test
    void should_return409_when_skuBelongsToDeactivatedMedicine() throws Exception {
        // Arrange
        long id = createdId(efferalgan(categoryId));
        send(delete(BASE + "/" + id));

        // Act
        Reply reply = create(other("PAIN-EFF-500", "Another name"));

        // Assert
        assertThat(reply.status()).isEqualTo(409);
    }

    @Test
    void should_return400_when_formIsUnknown() throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(categoryId);
        body.put("form", "XYZ");

        // Act
        Reply reply = create(body);

        // Assert
        assertThat(reply.status()).isEqualTo(400);
    }

    @Test
    void should_return400_when_sortPropertyIsUnknown() throws Exception {
        // Arrange
        var request = get(BASE).param("sort", "unknownField");

        // Act
        Reply reply = send(request);

        // Assert
        assertThat(reply.status()).isEqualTo(400);
    }

    @Test
    void should_return409_when_packBelongsToDeactivatedMedicine() throws Exception {
        // Arrange
        long id = createdId(efferalgan(categoryId));
        send(delete(BASE + "/" + id));
        Map<String, Object> body = efferalgan(categoryId);
        body.put("sku", "TEST-OTHER");

        // Act
        Reply reply = create(body);

        // Assert
        assertThat(reply.status()).isEqualTo(409);
    }

    @Test
    void should_return409_when_updateTakesPackOfAnotherMedicine() throws Exception {
        // Arrange
        createdId(efferalgan(categoryId));
        long id = createdId(other("TEST-OTHER", "Otherbrand"));

        // Act
        Reply reply = update(id, active(other("TEST-OTHER", "Efferalgan"), true));

        // Assert
        assertThat(reply.status()).isEqualTo(409);
    }

    @Test
    void should_return200_when_updateKeepsOwnSkuAndPack() throws Exception {
        // Arrange
        long id = createdId(efferalgan(categoryId));

        // Act
        Reply reply = update(id, active(efferalgan(categoryId), true));

        // Assert
        assertThat(reply.status()).isEqualTo(200);
    }

    @Test
    void should_return409_when_databaseRejectsSkuThatPassedTheCheck() throws Exception {
        // Arrange: the check answers as it would before a simultaneous create commits
        createdId(efferalgan(categoryId));
        doReturn(false).when(medicineRepository).existsBySku(anyString());

        // Act
        Reply reply = create(other("PAIN-EFF-500", "Another name"));

        // Assert
        assertThat(reply.status()).isEqualTo(409);
    }

    @Test
    void should_return409_when_databaseRejectsPackThatPassedTheCheck() throws Exception {
        // Arrange: the check answers as it would before a simultaneous create commits
        createdId(efferalgan(categoryId));
        doReturn(false).when(medicineRepository)
                .existsByNameAndStrengthAndFormAndUnitsPerPack(any(), any(), any(), any());
        Map<String, Object> body = efferalgan(categoryId);
        body.put("sku", "TEST-OTHER");

        // Act
        Reply reply = create(body);

        // Assert
        assertThat(reply.status()).isEqualTo(409);
    }

    @Test
    void should_return422_when_categoryIsUnknownOnUpdate() throws Exception {
        // Arrange
        long id = createdId(efferalgan(categoryId));

        // Act
        Reply reply = update(id, active(efferalgan(999999L), true));

        // Assert
        assertThat(reply.status()).isEqualTo(422);
    }

    @Test
    void should_return404_when_updatingUnknownMedicine() throws Exception {
        // Arrange
        Map<String, Object> body = active(efferalgan(categoryId), true);

        // Act
        Reply reply = update(999999, body);

        // Assert
        assertThat(reply.status()).isEqualTo(404);
    }

    @Test
    void should_return404_when_deletingUnknownMedicine() throws Exception {
        // Arrange
        var request = delete(BASE + "/999999");

        // Act
        Reply reply = send(request);

        // Assert
        assertThat(reply.status()).isEqualTo(404);
    }

    @Test
    void should_return204_when_medicineIsAlreadyInactive() throws Exception {
        // Arrange
        long id = createdId(efferalgan(categoryId));
        send(delete(BASE + "/" + id));

        // Act
        Reply reply = send(delete(BASE + "/" + id));

        // Assert
        assertThat(reply.status()).isEqualTo(204);
    }

    @Test
    void should_listActiveOnlySortedByNameWithSize20_when_noParameterIsGiven() throws Exception {
        // Arrange
        createdId(other("TEST-C", "Ccc"));
        createdId(other("TEST-A", "Aaa"));
        long withdrawn = createdId(other("TEST-B", "Bbb"));
        send(delete(BASE + "/" + withdrawn));

        // Act
        Reply defaults = send(get(BASE));
        Reply own = send(get(BASE).param("categoryId", categoryId.toString()));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(defaults.body().get("page").get("size").asInt()).isEqualTo(20);
            softly.assertThat(skus(own)).containsExactly("TEST-A", "TEST-C");
        });
    }

    @Test
    void should_returnRemainingMedicines_when_secondPageIsRequested() throws Exception {
        // Arrange
        createdId(other("TEST-C", "Ccc"));
        createdId(other("TEST-A", "Aaa"));
        createdId(other("TEST-B", "Bbb"));

        // Act: pages are numbered from 0, so page=1 is the second one
        Reply reply = send(get(BASE).param("categoryId", categoryId.toString())
                .param("size", "2").param("page", "1"));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(skus(reply)).containsExactly("TEST-C");
            softly.assertThat(reply.body().get("page").get("number").asInt()).isEqualTo(1);
            softly.assertThat(reply.body().get("page").get("totalElements").asInt()).isEqualTo(3);
            softly.assertThat(reply.body().get("page").get("totalPages").asInt()).isEqualTo(2);
        });
    }

    @ParameterizedTest
    @CsvSource({"%, TEST-PERCENT", "_, TEST-UNDERSCORE"})
    void should_treatWildcardAsLiteral_when_searchContainsIt(String search, String expectedSku) throws Exception {
        // Arrange
        createdId(other("TEST-PERCENT", "Zinc 1% cream"));
        createdId(other("TEST-UNDERSCORE", "Vita_B"));
        createdId(other("TEST-PLAIN", "Plainbrand"));

        // Act
        Reply reply = send(get(BASE).param("search", search).param("categoryId", categoryId.toString()));

        // Assert
        assertThat(skus(reply)).containsExactly(expectedSku);
    }

    @ParameterizedTest
    @CsvSource({"categoryId, abc", "active, maybe"})
    void should_return400_when_listFilterHasWrongType(String parameter, String value) throws Exception {
        // Arrange
        var request = get(BASE).param(parameter, value);

        // Act
        Reply reply = send(request);

        // Assert
        assertThat(reply.status()).isEqualTo(400);
    }

    @Test
    void should_return400_when_jsonIsMalformed() throws Exception {
        // Arrange
        var request = post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"name\":");

        // Act
        Reply reply = send(request);

        // Assert
        assertThat(reply.status()).isEqualTo(400);
    }

    @Test
    void should_return400_when_idIsNotNumeric() throws Exception {
        // Arrange
        String path = BASE + "/abc";
        String body = jsonMapper.writeValueAsString(active(efferalgan(categoryId), true));

        // Act
        List<Integer> statuses = List.of(
                send(get(path)).status(),
                send(put(path).contentType(MediaType.APPLICATION_JSON).content(body)).status(),
                send(delete(path)).status());

        // Assert
        assertThat(statuses).containsExactly(400, 400, 400);
    }

    @Test
    void should_return405WithErrorBody_when_methodIsNotSupported() throws Exception {
        // Arrange
        var request = patch(BASE + "/1");

        // Act
        Reply reply = send(request);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(405);
            softly.assertThat(reply.body().get("status").asInt()).isEqualTo(405);
            softly.assertThat(reply.body().has("fieldErrors")).isTrue();
        });
    }

    @Test
    void should_return415WithErrorBody_when_contentTypeIsNotSupported() throws Exception {
        // Arrange
        var request = post(BASE).contentType(MediaType.TEXT_PLAIN).content("Efferalgan");

        // Act
        Reply reply = send(request);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(reply.status()).isEqualTo(415);
            softly.assertThat(reply.body().get("status").asInt()).isEqualTo(415);
            softly.assertThat(reply.body().has("fieldErrors")).isTrue();
        });
    }
}
