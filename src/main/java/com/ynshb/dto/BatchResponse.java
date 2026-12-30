package com.ynshb.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A batch as returned to the client.
 *
 * @param id identifier of the batch
 * @param medicineId identifier of the medicine
 * @param medicineName brand name of the medicine
 * @param batchNumber manufacturer's number
 * @param expiryDate expiry date
 * @param quantityReceived packs delivered
 * @param quantityRemaining packs still in stock
 * @param purchasePrice cost of one pack
 * @param receivedAt time of receipt in UTC
 */
public record BatchResponse(
        Long id,
        Long medicineId,
        String medicineName,
        String batchNumber,
        LocalDate expiryDate,
        Integer quantityReceived,
        Integer quantityRemaining,
        BigDecimal purchasePrice,
        Instant receivedAt) {
}
