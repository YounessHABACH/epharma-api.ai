package com.ynshb.service;

import com.ynshb.dto.BatchCreateRequest;
import com.ynshb.dto.BatchResponse;
import com.ynshb.exception.BusinessRuleException;
import com.ynshb.exception.DuplicateResourceException;
import com.ynshb.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Records deliveries and lists batches by expiry. Batches are never corrected or deleted.
 */
public interface BatchService {

    /**
     * Records a delivery. All received packs are in stock.
     *
     * @param request data of the delivery
     * @return the stored batch
     * @throws BusinessRuleException      if the medicine is unknown or inactive, or the batch is expired
     * @throws DuplicateResourceException if the medicine already has this batch number
     */
    BatchResponse create(BatchCreateRequest request);

    /**
     * Returns one batch.
     *
     * @param id batch id
     * @return the batch
     * @throws ResourceNotFoundException if no batch has this id
     */
    BatchResponse get(Long id);

    /**
     * Returns the expired batches that still have packs, earliest expiry first.
     *
     * @param pageable page number and size; any sort is ignored
     * @return the matching page
     */
    Page<BatchResponse> listExpired(Pageable pageable);

    /**
     * Returns the batches with packs that expire from today to a number of days ahead, earliest first.
     *
     * @param days     length of the period after today, zero or more
     * @param pageable page number and size; any sort is ignored
     * @return the matching page
     */
    Page<BatchResponse> listNearExpiry(int days, Pageable pageable);
}
