package com.ynshb.service;

import com.ynshb.dto.MedicineCreateRequest;
import com.ynshb.dto.MedicineResponse;
import com.ynshb.dto.MedicineUpdateRequest;
import com.ynshb.exception.BusinessRuleException;
import com.ynshb.exception.DuplicateResourceException;
import com.ynshb.exception.InvalidSortPropertyException;
import com.ynshb.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Manages the medicine catalogue. Medicines are withdrawn, never deleted.
 */
public interface MedicineService {

    /**
     * Adds an active medicine to the catalogue.
     *
     * @param request data of the new medicine
     * @return the stored medicine
     * @throws BusinessRuleException      if the category does not exist
     * @throws DuplicateResourceException if the SKU or the pack is already used
     */
    MedicineResponse create(MedicineCreateRequest request);

    /**
     * Returns one medicine, active or not.
     *
     * @param id medicine id
     * @return the medicine
     * @throws ResourceNotFoundException if no medicine has this id
     */
    MedicineResponse get(Long id);

    /**
     * Returns one page of medicines, sorted by name unless the page request says otherwise.
     *
     * @param active     whether to list active or inactive medicines, or null for active
     * @param categoryId category to keep, or null for all categories
     * @param search     part of the name or generic name, ignoring case; null or blank for no search
     * @param pageable   page number, size and sort on fields of {@link MedicineResponse}
     * @return the matching page
     * @throws InvalidSortPropertyException if a sort property is not supported
     */
    Page<MedicineResponse> list(Boolean active, Long categoryId, String search, Pageable pageable);

    /**
     * Replaces the values of a medicine, which can also reactivate or withdraw it.
     *
     * @param id      medicine id
     * @param request new values
     * @return the updated medicine
     * @throws ResourceNotFoundException  if no medicine has this id
     * @throws BusinessRuleException      if the category does not exist
     * @throws DuplicateResourceException if another medicine uses the SKU or the pack
     */
    MedicineResponse update(Long id, MedicineUpdateRequest request);

    /**
     * Withdraws a medicine. Has no effect if it is already inactive.
     *
     * @param id medicine id
     * @throws ResourceNotFoundException if no medicine has this id
     */
    void deactivate(Long id);
}
