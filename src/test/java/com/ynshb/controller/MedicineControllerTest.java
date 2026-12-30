package com.ynshb.controller;

import static com.ynshb.MedicineTestData.efferalgan;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ynshb.dto.MedicineResponse;
import com.ynshb.entity.MedicineForm;
import com.ynshb.exception.BusinessRuleException;
import com.ynshb.exception.DuplicateResourceException;
import com.ynshb.exception.ResourceNotFoundException;
import com.ynshb.service.MedicineService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/**
 * HTTP contract of the medicine catalogue: statuses, validation and error bodies.
 */
@WebMvcTest(MedicineController.class)
class MedicineControllerTest {

    private static final String BASE = "/api/v1/medicines";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;
    @MockitoBean
    private MedicineService medicineService;

    private static MedicineResponse response() {
        return new MedicineResponse(5L, "Efferalgan", "Paracetamol", "500 mg", MedicineForm.TABLET, 16, null,
                new BigDecimal("2.50"), "PAIN-EFF-500", false, 10, 1L, "Pain Relief", true,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z"));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(jsonMapper.writeValueAsString(body));
    }

    /** One value per request field that breaks its rule; null stands for a missing field. */
    private static Stream<Arguments> invalidFields() {
        return Stream.of(
                Arguments.of("name", null), Arguments.of("name", " "), Arguments.of("name", "a".repeat(201)),
                Arguments.of("genericName", null), Arguments.of("genericName", " "),
                Arguments.of("genericName", "a".repeat(201)),
                Arguments.of("strength", null), Arguments.of("strength", " "),
                Arguments.of("strength", "a".repeat(51)),
                Arguments.of("form", null),
                Arguments.of("unitsPerPack", null), Arguments.of("unitsPerPack", 0),
                Arguments.of("price", null), Arguments.of("price", new BigDecimal("-0.01")),
                Arguments.of("price", new BigDecimal("123456789")), Arguments.of("price", new BigDecimal("1.001")),
                Arguments.of("sku", null), Arguments.of("sku", " "), Arguments.of("sku", "a".repeat(101)),
                Arguments.of("requiresPrescription", null),
                Arguments.of("reorderLevel", null), Arguments.of("reorderLevel", -1),
                Arguments.of("categoryId", null));
    }

    @ParameterizedTest
    @MethodSource("invalidFields")
    void should_return400NamingTheField_when_createFieldIsInvalid(String field, Object value) throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(1L);
        body.put(field, value);

        // Act
        ResultActions result = mockMvc.perform(json(post(BASE), body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem(field)));
        verifyNoInteractions(medicineService);
    }

    @ParameterizedTest
    @MethodSource("invalidFields")
    void should_return400NamingTheField_when_updateFieldIsInvalid(String field, Object value) throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(1L);
        body.put("active", true);
        body.put(field, value);

        // Act
        ResultActions result = mockMvc.perform(json(put(BASE + "/5"), body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem(field)));
        verifyNoInteractions(medicineService);
    }

    @Test
    void should_return400_when_activeIsMissingOnUpdate() throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(1L);

        // Act
        ResultActions result = mockMvc.perform(json(put(BASE + "/5"), body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder("active")));
    }

    @Test
    void should_return201_when_valuesAreAtTheirLimitsAndDescriptionIsAbsent() throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(1L);
        body.put("name", "a".repeat(200));
        body.put("genericName", "a".repeat(200));
        body.put("strength", "a".repeat(50));
        body.put("sku", "a".repeat(100));
        body.put("price", new BigDecimal("99999999.99"));
        body.remove("description");
        when(medicineService.create(any())).thenReturn(response());

        // Act
        ResultActions result = mockMvc.perform(json(post(BASE), body));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith(BASE + "/5")))
                .andExpect(jsonPath("$.id").value(5));
    }

    /** Requests that cannot be read; the service must not be reached. */
    private static Stream<Arguments> unreadableRequests() {
        String unknownForm = """
                {"name":"A","genericName":"B","strength":"C","form":"XYZ","unitsPerPack":1,"price":1,
                 "sku":"D","requiresPrescription":false,"reorderLevel":0,"categoryId":1}""";
        return Stream.of(
                Arguments.of("unknown form", post(BASE).contentType(MediaType.APPLICATION_JSON).content(unknownForm)),
                Arguments.of("malformed JSON", post(BASE).contentType(MediaType.APPLICATION_JSON).content("{")),
                Arguments.of("non-numeric id on get", get(BASE + "/abc")),
                Arguments.of("non-numeric id on delete", delete(BASE + "/abc")),
                Arguments.of("non-numeric categoryId", get(BASE).param("categoryId", "abc")),
                Arguments.of("non-boolean active", get(BASE).param("active", "maybe")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unreadableRequests")
    void should_return400_when_requestCannotBeRead(String description, MockHttpServletRequestBuilder request)
            throws Exception {
        // Arrange: the request comes from the method source

        // Act
        ResultActions result = mockMvc.perform(request);

        // Assert
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(medicineService);
    }

    /** Exceptions of the service and the status each one means. */
    private static Stream<Arguments> serviceFailures() {
        return Stream.of(
                Arguments.of(new ResourceNotFoundException("not found"), 404),
                Arguments.of(new BusinessRuleException("no category"), 422),
                Arguments.of(new DuplicateResourceException("duplicate"), 409));
    }

    @ParameterizedTest
    @MethodSource("serviceFailures")
    void should_returnMappedStatusWithErrorBody_when_serviceFails(RuntimeException failure, int expected)
            throws Exception {
        // Arrange
        Map<String, Object> body = efferalgan(1L);
        body.put("active", true);
        when(medicineService.update(anyLong(), any())).thenThrow(failure);

        // Act
        ResultActions result = mockMvc.perform(json(put(BASE + "/5"), body));

        // Assert
        result.andExpect(status().is(expected))
                .andExpect(jsonPath("$.status").value(expected))
                .andExpect(jsonPath("$.message").value(failure.getMessage()))
                .andExpect(jsonPath("$.path").value(BASE + "/5"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.error").exists())
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void should_return500WithGenericMessage_when_errorIsUnexpected() throws Exception {
        // Arrange
        when(medicineService.get(5L)).thenThrow(new IllegalStateException("secret internal detail"));

        // Act
        ResultActions result = mockMvc.perform(get(BASE + "/5"));

        // Assert
        result.andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.anyOf(
                        org.hamcrest.Matchers.containsString("secret"),
                        org.hamcrest.Matchers.containsString("IllegalStateException"),
                        org.hamcrest.Matchers.containsString("\tat ")))));
    }

    @Test
    void should_capPageSizeAt100_when_size500IsRequested() throws Exception {
        // Arrange
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(medicineService.list(isNull(), isNull(), isNull(), any())).thenReturn(Page.empty());

        // Act
        mockMvc.perform(get(BASE).param("size", "500"));

        // Assert
        verify(medicineService).list(isNull(), isNull(), isNull(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void should_askForFirstPageOf20_when_noPagingIsGiven() throws Exception {
        // Arrange
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(medicineService.list(isNull(), isNull(), isNull(), any())).thenReturn(Page.empty());

        // Act
        mockMvc.perform(get(BASE));

        // Assert
        verify(medicineService).list(isNull(), isNull(), isNull(), pageable.capture());
        assertThat(List.of(pageable.getValue().getPageNumber(), pageable.getValue().getPageSize()))
                .containsExactly(0, 20);
    }

    @Test
    void should_return204WithoutBody_when_medicineIsDeleted() throws Exception {
        // Arrange
        var request = delete(BASE + "/5");

        // Act
        ResultActions result = mockMvc.perform(request);

        // Assert
        result.andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(medicineService).deactivate(5L);
    }

    @Test
    void should_return404_when_deletingUnknownMedicine() throws Exception {
        // Arrange
        doThrow(new ResourceNotFoundException("not found")).when(medicineService).deactivate(9L);

        // Act
        ResultActions result = mockMvc.perform(delete(BASE + "/9"));

        // Assert
        result.andExpect(status().isNotFound());
    }

    /** Requests that the web layer rejects with its standard status. */
    private static Stream<Arguments> unsupportedRequests() {
        return Stream.of(
                Arguments.of(patch(BASE + "/5"), 405),
                Arguments.of(post(BASE).contentType(MediaType.TEXT_PLAIN).content("x"), 415));
    }

    @ParameterizedTest
    @MethodSource("unsupportedRequests")
    void should_keepStandardStatusWithErrorBody_when_requestIsNotSupported(
            MockHttpServletRequestBuilder request, int expected) throws Exception {
        // Arrange: the request comes from the method source

        // Act
        ResultActions result = mockMvc.perform(request);

        // Assert
        result.andExpect(status().is(expected))
                .andExpect(jsonPath("$.status").value(expected))
                .andExpect(jsonPath("$.path").exists())
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }
}
