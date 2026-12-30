package com.ynshb;

import com.ynshb.entity.Medicine;
import com.ynshb.entity.MedicineBatch;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Test data of the batches feature, dated as the acceptance criteria of docs/specs/batches.md.
 */
public final class BatchTestData {

    /** Time of the fixed clock of the acceptance criteria. */
    public static final Instant NOW = Instant.parse("2001-03-10T12:00:00Z");

    /** Today according to that clock. */
    public static final LocalDate TODAY = LocalDate.parse("2001-03-10");

    private BatchTestData() {
    }

    /**
     * Builds the request body of acceptance criterion 1.
     *
     * @param medicineId medicine delivered
     * @return a mutable JSON body of a receipt request
     */
    public static Map<String, Object> delivery(Long medicineId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("medicineId", medicineId);
        body.put("batchNumber", "TEST-LOT-1");
        body.put("expiryDate", "2002-05-10");
        body.put("quantityReceived", 100);
        body.put("purchasePrice", new BigDecimal("1.45"));
        return body;
    }

    /**
     * Starts an unsaved batch of 10 packs, all in stock.
     *
     * @param medicine    medicine of the batch
     * @param batchNumber batch number
     * @param expiryDate  expiry date as {@code YYYY-MM-DD}
     * @return a builder that tests can adjust
     */
    public static MedicineBatch.MedicineBatchBuilder batch(
            Medicine medicine, String batchNumber, String expiryDate) {
        return MedicineBatch.builder()
                .medicine(medicine)
                .batchNumber(batchNumber)
                .expiryDate(LocalDate.parse(expiryDate))
                .quantityReceived(10)
                .quantityRemaining(10)
                .purchasePrice(new BigDecimal("1.45"))
                .receivedAt(NOW);
    }

    /** A clock that stands still until a test moves it. */
    public static final class SettableClock extends Clock {

        private Instant instant = NOW;
        private ZoneId zone = ZoneOffset.UTC;

        /**
         * Moves the clock.
         *
         * @param newInstant time to show
         * @param newZone    zone that decides the date
         */
        public void set(Instant newInstant, ZoneId newZone) {
            instant = newInstant;
            zone = newZone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId newZone) {
            return Clock.fixed(instant, newZone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
