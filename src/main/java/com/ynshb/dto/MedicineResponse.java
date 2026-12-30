package com.ynshb.dto;

import com.ynshb.entity.MedicineForm;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A medicine of the catalogue as returned to the client.
 *
 * @param id identifier of the medicine
 * @param name brand name
 * @param genericName active ingredient
 * @param strength strength such as {@code 500 mg}
 * @param form pharmaceutical form
 * @param unitsPerPack tablets, ml, g or doses in one pack
 * @param description free text, {@code null} when none
 * @param price selling price of one pack
 * @param sku internal product code
 * @param requiresPrescription whether a prescription is needed to dispense it
 * @param reorderLevel number of packs at which to restock
 * @param categoryId identifier of the category
 * @param categoryName name of the category
 * @param active {@code false} when the medicine is withdrawn
 * @param createdAt creation time in UTC
 * @param updatedAt last modification time in UTC
 */
public record MedicineResponse(
        Long id,
        String name,
        String genericName,
        String strength,
        MedicineForm form,
        Integer unitsPerPack,
        String description,
        BigDecimal price,
        String sku,
        boolean requiresPrescription,
        Integer reorderLevel,
        Long categoryId,
        String categoryName,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {
}
