package com.ynshb.service.impl;

import com.ynshb.dto.BatchCreateRequest;
import com.ynshb.dto.BatchResponse;
import com.ynshb.entity.Medicine;
import com.ynshb.entity.MedicineBatch;
import com.ynshb.exception.BusinessRuleException;
import com.ynshb.exception.DuplicateResourceException;
import com.ynshb.exception.ResourceNotFoundException;
import com.ynshb.mapper.BatchMapper;
import com.ynshb.repository.MedicineBatchRepository;
import com.ynshb.repository.MedicineRepository;
import com.ynshb.service.BatchService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Receipt rules and transactions. The duplicate check gives a clear error in the normal case;
 * the database constraint remains the guard against simultaneous writes.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BatchServiceImpl implements BatchService {

    private final MedicineBatchRepository batchRepository;
    private final MedicineRepository medicineRepository;
    private final BatchMapper batchMapper;
    private final Clock clock;

    /** {@inheritDoc} */
    @Override
    @Transactional
    public BatchResponse create(BatchCreateRequest request) {
        Medicine medicine = findReceivableMedicine(request.medicineId());
        checkNotExpired(request.expiryDate());
        checkBatchNumberIsFree(request);
        return batchMapper.toResponse(batchRepository.save(newBatch(request, medicine)));
    }

    /** {@inheritDoc} */
    @Override
    public BatchResponse get(Long id) {
        return batchRepository.findById(id)
                .map(batchMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Batch %d not found".formatted(id)));
    }

    /** {@inheritDoc} */
    @Override
    public Page<BatchResponse> listExpired(Pageable pageable) {
        return batchRepository
                .findExpired(LocalDate.now(clock), withoutSort(pageable))
                .map(batchMapper::toResponse);
    }

    /** {@inheritDoc} */
    @Override
    public Page<BatchResponse> listNearExpiry(int days, Pageable pageable) {
        LocalDate today = LocalDate.now(clock);
        return batchRepository
                .findExpiringBetween(today, today.plusDays(days), withoutSort(pageable))
                .map(batchMapper::toResponse);
    }

    /**
     * Loads the medicine of a delivery.
     *
     * @param medicineId medicine id
     * @return the medicine
     * @throws BusinessRuleException if the medicine is unknown or inactive
     */
    private Medicine findReceivableMedicine(Long medicineId) {
        Medicine medicine = medicineRepository.findById(medicineId)
                .orElseThrow(() -> new BusinessRuleException("Medicine %d does not exist".formatted(medicineId)));
        if (!medicine.isActive()) {
            throw new BusinessRuleException("Medicine %d is inactive".formatted(medicineId));
        }
        return medicine;
    }

    /**
     * Rejects a delivery that is already expired. A batch expiring today can still be sold.
     *
     * @param expiryDate expiry date of the delivery
     * @throws BusinessRuleException if the date is before today
     */
    private void checkNotExpired(LocalDate expiryDate) {
        if (expiryDate.isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException("The batch expired on %s".formatted(expiryDate));
        }
    }

    /**
     * Rejects a batch number the medicine already has.
     *
     * @param request data of the delivery
     * @throws DuplicateResourceException if the number is already used
     */
    private void checkBatchNumberIsFree(BatchCreateRequest request) {
        if (batchRepository.existsByMedicineIdAndBatchNumber(request.medicineId(), request.batchNumber())) {
            throw new DuplicateResourceException("A batch with number %s already exists for medicine %d"
                    .formatted(request.batchNumber(), request.medicineId()));
        }
    }

    /**
     * Builds the batch to store, with all received packs in stock.
     *
     * @param request  data of the delivery
     * @param medicine medicine delivered
     * @return the unsaved batch
     */
    private MedicineBatch newBatch(BatchCreateRequest request, Medicine medicine) {
        MedicineBatch batch = batchMapper.toEntity(request);
        batch.setMedicine(medicine);
        batch.setQuantityRemaining(request.quantityReceived());
        // The column has two decimals, so the response matches a later read.
        batch.setPurchasePrice(request.purchasePrice().setScale(2));
        // PostgreSQL stores no more than microseconds.
        batch.setReceivedAt(Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
        return batch;
    }

    /**
     * Drops the requested sort, because the order of the lists is fixed.
     *
     * @param pageable requested page
     * @return the same page number and size without sort
     */
    private Pageable withoutSort(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }
}
