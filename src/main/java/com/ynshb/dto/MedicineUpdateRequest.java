package com.ynshb.dto;

import com.ynshb.entity.MedicineForm;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Data that replaces the stored values of an existing medicine.
 *
 * @param name brand name, not blank, at most 200 characters
 * @param genericName active ingredient, not blank, at most 200 characters
 * @param strength strength such as {@code 500 mg}, not blank, at most 50 characters
 * @param form pharmaceutical form
 * @param unitsPerPack tablets, ml, g or doses in one pack, greater than zero
 * @param description optional free text
 * @param price selling price of one pack, zero or more, at most 8 integer and 2 decimal digits
 * @param sku internal product code, not blank, at most 100 characters
 * @param requiresPrescription whether a prescription is needed to dispense it
 * @param reorderLevel number of packs at which to restock, zero or more
 * @param categoryId identifier of an existing category
 * @param active whether the medicine is sold; {@code true} reactivates a withdrawn one
 */
public record MedicineUpdateRequest(
        @NotBlank
        @Size(max = 200)
        String name,

        @NotBlank
        @Size(max = 200)
        String genericName,

        @NotBlank
        @Size(max = 50)
        String strength,

        @NotNull
        MedicineForm form,

        @NotNull
        @Positive
        Integer unitsPerPack,

        String description,

        @NotNull
        @DecimalMin("0")
        @Digits(integer = 8, fraction = 2)
        BigDecimal price,

        @NotBlank
        @Size(max = 100)
        String sku,

        @NotNull
        Boolean requiresPrescription,

        @NotNull
        @PositiveOrZero
        Integer reorderLevel,

        @NotNull
        Long categoryId,

        @NotNull
        Boolean active) {
}
