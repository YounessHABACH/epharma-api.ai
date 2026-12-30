package com.ynshb.repository;

import com.ynshb.entity.MedicineBatch;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link MedicineBatch}. Today is always a parameter, never {@code CURRENT_DATE},
 * so that the application clock decides what is expired.
 */
public interface MedicineBatchRepository extends JpaRepository<MedicineBatch, Long> {

    /**
     * Finds a batch and loads its medicine in the same query.
     *
     * @param id batch id
     * @return the batch, or empty if none has this id
     */
    @Override
    @EntityGraph(attributePaths = "medicine")
    Optional<MedicineBatch> findById(Long id);

    /**
     * Checks whether a medicine already has a batch with this number, compared exactly.
     *
     * @param medicineId  medicine id
     * @param batchNumber manufacturer's batch number
     * @return true if the number is already used for this medicine
     */
    boolean existsByMedicineIdAndBatchNumber(Long medicineId, String batchNumber);

    /**
     * Returns one page of expired batches that still have packs, earliest expiry first.
     *
     * @param today    first day that is not expired
     * @param pageable page number and size, without sort
     * @return the matching page with medicines loaded
     */
    @EntityGraph(attributePaths = "medicine")
    @Query("""
            select b from MedicineBatch b
            where b.quantityRemaining > 0
              and b.expiryDate < :today
            order by b.expiryDate, b.id
            """)
    Page<MedicineBatch> findExpired(@Param("today") LocalDate today, Pageable pageable);

    /**
     * Returns one page of batches that still have packs and expire in a period, earliest first.
     *
     * @param from     first expiry date of the period, included
     * @param to       last expiry date of the period, included
     * @param pageable page number and size, without sort
     * @return the matching page with medicines loaded
     */
    @EntityGraph(attributePaths = "medicine")
    @Query("""
            select b from MedicineBatch b
            where b.quantityRemaining > 0
              and b.expiryDate between :from and :to
            order by b.expiryDate, b.id
            """)
    Page<MedicineBatch> findExpiringBetween(
            @Param("from") LocalDate from, @Param("to") LocalDate to, Pageable pageable);

    /**
     * Adds up the packs of a medicine that can still be sold.
     *
     * @param medicineId medicine id
     * @param today      first day that is not expired
     * @return the packs left in non-expired batches, 0 if there are none
     */
    @Query("""
            select coalesce(sum(b.quantityRemaining), 0L) from MedicineBatch b
            where b.medicine.id = :medicineId
              and b.expiryDate >= :today
            """)
    Long sumSellableQuantity(@Param("medicineId") Long medicineId, @Param("today") LocalDate today);
}
