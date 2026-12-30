package com.ynshb.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import com.ynshb.dto.ErrorResponse;
import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * Messages of database constraint failures, including the unchanged ones of the catalogue.
 */
@ExtendWith(MockitoExtension.class)
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @ParameterizedTest
    @CsvSource({
            "uk_medicines_sku, 409, A medicine with the same SKU or pack already exists",
            "uk_medicines_pack, 409, A medicine with the same SKU or pack already exists",
            "uk_medicine_batches_number, 409, A batch with this number already exists for the medicine",
            "ck_medicine_batches_remaining, 500, An unexpected error occurred"
    })
    void should_chooseStatusAndMessage_when_aConstraintFails(String constraint, int status, String message) {
        // Arrange
        var failure = new DataIntegrityViolationException("failed",
                new ConstraintViolationException("failed", new SQLException(), constraint));

        // Act
        ResponseEntity<ErrorResponse> response =
                handler.handleDataIntegrity(failure, new MockHttpServletRequest("POST", "/api/v1/test"));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(response.getStatusCode().value()).isEqualTo(status);
            assertThat(response.getBody()).isNotNull();
            softly.assertThat(response.getBody().message()).isEqualTo(message);
        });
    }
}
