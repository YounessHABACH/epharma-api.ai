package com.ynshb.controller;

import static com.ynshb.BatchTestData.NOW;
import static com.ynshb.BatchTestData.delivery;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ynshb.dto.BatchResponse;
import com.ynshb.exception.BusinessRuleException;
import com.ynshb.exception.DuplicateResourceException;
import com.ynshb.exception.ResourceNotFoundException;
import com.ynshb.service.BatchService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.json.JsonMapper;

/**
 * HTTP contract of the batches: statuses, validation, paging and error bodies.
 */
@WebMvcTest(BatchController.class)
class BatchControllerTest {

    private static final String BASE = "/api/v1/batches";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;
    @MockitoBean
    private BatchService batchService;

    private static BatchResponse response() {
        return new BatchResponse(7L, 5L, "Efferalgan", "TEST-LOT-1", LocalDate.parse("2002-05-10"), 100, 100,
                new BigDecimal("1.45"), NOW);
    }

    private ResultActions receive(Object body) throws Exception {
        return mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(body)));
    }

    /** One value per request field that breaks its rule; null stands for a missing field. */
    private static Stream<Arguments> invalidFields() {
        return Stream.of(
                Arguments.of("medicineId", null),
                Arguments.of("batchNumber", null), Arguments.of("batchNumber", " "),
                Arguments.of("batchNumber", "a".repeat(51)),
                Arguments.of("expiryDate", null),
                Arguments.of("quantityReceived", null), Arguments.of("quantityReceived", 0),
                Arguments.of("quantityReceived", -1),
                Arguments.of("purchasePrice", null), Arguments.of("purchasePrice", new BigDecimal("-0.01")),
                Arguments.of("purchasePrice", new BigDecimal("123456789")),
                Arguments.of("purchasePrice", new BigDecimal("1.455")));
    }

    @ParameterizedTest
    @MethodSource("invalidFields")
    void should_return400NamingTheField_when_requestFieldIsInvalid(String field, Object value) throws Exception {
        // Arrange
        Map<String, Object> body = delivery(5L);
        body.put(field, value);

        // Act
        ResultActions result = receive(body);

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem(field)));
        verifyNoInteractions(batchService);
    }

    @Test
    void should_return201WithLocation_when_batchIsReceived() throws Exception {
        // Arrange
        when(batchService.create(any())).thenReturn(response());

        // Act
        ResultActions result = receive(delivery(5L));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith(BASE + "/7")))
                .andExpect(jsonPath("$.expiryDate").value("2002-05-10"))
                .andExpect(jsonPath("$.receivedAt").value("2001-03-10T12:00:00Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"2002-02-30\"", "\"2002-05-10T00:00:00\"", "11817", "[2002,5,10]", "\"+12002-05-10\""})
    void should_return400_when_expiryDateIsNotAStrictDate(String rawDate) throws Exception {
        // Arrange
        String body = jsonMapper.writeValueAsString(delivery(5L)).replace("\"2002-05-10\"", rawDate);

        // Act
        ResultActions result = mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest());
        verifyNoInteractions(batchService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"medicineId\":", "{\"medicineId\":5,\"quantityReceived\":1.5}"})
    void should_return400_when_bodyCannotBeRead(String body) throws Exception {
        // Arrange
        var request = post(BASE).contentType(MediaType.APPLICATION_JSON).content(body);

        // Act
        ResultActions result = mockMvc.perform(request);

        // Assert
        result.andExpect(status().isBadRequest());
        verifyNoInteractions(batchService);
    }

    private static Stream<Arguments> serviceFailures() {
        return Stream.of(
                Arguments.of(new BusinessRuleException("The batch expired"), 422),
                Arguments.of(new DuplicateResourceException("A batch already exists"), 409));
    }

    @ParameterizedTest
    @MethodSource("serviceFailures")
    void should_returnErrorBody_when_receiptIsRefused(RuntimeException failure, int expected) throws Exception {
        // Arrange
        when(batchService.create(any())).thenThrow(failure);

        // Act
        ResultActions result = receive(delivery(5L));

        // Assert
        result.andExpect(status().is(expected))
                .andExpect(jsonPath("$.status").value(expected))
                .andExpect(jsonPath("$.message").value(failure.getMessage()));
    }

    @Test
    void should_return404_when_batchDoesNotExist() throws Exception {
        // Arrange
        when(batchService.get(999999L)).thenThrow(new ResourceNotFoundException("Batch 999999 not found"));

        // Act
        ResultActions result = mockMvc.perform(get(BASE + "/999999"));

        // Assert
        result.andExpect(status().isNotFound()).andExpect(jsonPath("$.path").value(BASE + "/999999"));
    }

    @Test
    void should_return400_when_idIsNotNumeric() throws Exception {
        // Arrange
        var request = get(BASE + "/abc");

        // Act
        ResultActions result = mockMvc.perform(request);

        // Assert
        result.andExpect(status().isBadRequest());
        verifyNoInteractions(batchService);
    }

    @ParameterizedTest
    @CsvSource({"'', 90", "?days=, 90", "?days=0, 0", "?days=365, 365"})
    void should_passThePeriodToTheService_when_daysIsAccepted(String query, int days) throws Exception {
        // Arrange
        when(batchService.listNearExpiry(anyInt(), any()))
                .thenReturn(new PageImpl<>(List.of(response()), PageRequest.of(0, 20), 1));

        // Act
        ResultActions result = mockMvc.perform(get(BASE + "/near-expiry" + query));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].batchNumber").value("TEST-LOT-1"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        verify(batchService).listNearExpiry(eq(days), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "366"})
    void should_return400WithDaysFieldError_when_daysIsOutOfRange(String days) throws Exception {
        // Arrange
        var request = get(BASE + "/near-expiry").param("days", days);

        // Act
        ResultActions result = mockMvc.perform(request);

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", contains("days")));
        verifyNoInteractions(batchService);
    }

    @Test
    void should_return400_when_daysIsNotNumeric() throws Exception {
        // Arrange
        var request = get(BASE + "/near-expiry").param("days", "abc");

        // Act
        ResultActions result = mockMvc.perform(request);

        // Assert
        result.andExpect(status().isBadRequest());
        verifyNoInteractions(batchService);
    }

    @ParameterizedTest
    @CsvSource({"'', 0, 20", "?size=500, 0, 100", "?page=2&size=5, 2, 5", "?page=abc&size=abc, 0, 20"})
    void should_passThePageToTheService_when_listingExpired(String query, int number, int size) throws Exception {
        // Arrange
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(batchService.listExpired(pageable.capture())).thenReturn(new PageImpl<>(List.of()));

        // Act
        mockMvc.perform(get(BASE + "/expired" + query)).andExpect(status().isOk());

        // Assert
        assertThat(List.of(pageable.getValue().getPageNumber(), pageable.getValue().getPageSize()))
                .containsExactly(number, size);
    }

    @ParameterizedTest
    @CsvSource({"GET, ''", "PUT, /7", "DELETE, /7", "PATCH, /7"})
    void should_return405WithErrorBody_when_operationIsNotOffered(String method, String path) throws Exception {
        // Arrange
        var request = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), BASE + path);

        // Act
        ResultActions result = mockMvc.perform(request);

        // Assert
        result.andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.fieldErrors").isArray());
        verifyNoInteractions(batchService);
    }
}
