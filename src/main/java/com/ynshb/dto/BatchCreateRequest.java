package com.ynshb.dto;

import com.ynshb.config.StrictLocalDateDeserializer;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * Data of one delivery to record.
 *
 * @param medicineId identifier of an existing, active medicine
 * @param batchNumber manufacturer's number, not blank, at most 50 characters, kept as sent
 * @param expiryDate expiry date as {@code YYYY-MM-DD}, today or later
 * @param quantityReceived number of packs, greater than zero
 * @param purchasePrice cost of one pack, zero or more, at most 8 integer and 2 decimal digits
 */
public record BatchCreateRequest(
        @NotNull
        Long medicineId,

        @NotBlank
        @Size(max = 50)
        String batchNumber,

        @NotNull
        @JsonDeserialize(using = StrictLocalDateDeserializer.class)
        LocalDate expiryDate,

        @NotNull
        @Positive
        Integer quantityReceived,

        @NotNull
        @DecimalMin("0")
        @Digits(integer = 8, fraction = 2)
        BigDecimal purchasePrice) {
}
