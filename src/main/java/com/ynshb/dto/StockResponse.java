package com.ynshb.dto;

/**
 * Sellable stock of one medicine.
 *
 * @param medicineId identifier of the medicine
 * @param sellableQuantity packs left in non-expired batches
 * @param reorderLevel number of packs at which to restock
 * @param lowStock {@code true} when the sellable quantity is at or below the reorder level
 */
public record StockResponse(
        Long medicineId,
        long sellableQuantity,
        Integer reorderLevel,
        boolean lowStock) {
}
