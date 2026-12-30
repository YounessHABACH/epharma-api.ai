package com.ynshb.service.impl;

import com.ynshb.dto.MedicineCreateRequest;
import com.ynshb.dto.MedicineResponse;
import com.ynshb.dto.MedicineUpdateRequest;
import com.ynshb.entity.Category;
import com.ynshb.entity.Medicine;
import com.ynshb.exception.BusinessRuleException;
import com.ynshb.exception.DuplicateResourceException;
import com.ynshb.exception.InvalidSortPropertyException;
import com.ynshb.exception.ResourceNotFoundException;
import com.ynshb.mapper.MedicineMapper;
import com.ynshb.repository.CategoryRepository;
import com.ynshb.repository.MedicineRepository;
import com.ynshb.service.MedicineService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catalogue rules and transactions. The duplicate checks give a clear error in the normal case;
 * the database constraints remain the guard against simultaneous writes.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MedicineServiceImpl implements MedicineService {

    private static final String DEFAULT_SORT_PROPERTY = "name";

    /** Sortable fields of {@link MedicineResponse}, each with the entity path it sorts on. */
    private static final Map<String, String> SORT_PATHS = Map.ofEntries(
            Map.entry("id", "id"),
            Map.entry("name", "name"),
            Map.entry("genericName", "genericName"),
            Map.entry("strength", "strength"),
            Map.entry("form", "form"),
            Map.entry("unitsPerPack", "unitsPerPack"),
            Map.entry("description", "description"),
            Map.entry("price", "price"),
            Map.entry("sku", "sku"),
            Map.entry("requiresPrescription", "requiresPrescription"),
            Map.entry("reorderLevel", "reorderLevel"),
            Map.entry("categoryId", "category.id"),
            Map.entry("categoryName", "category.name"),
            Map.entry("active", "active"),
            Map.entry("createdAt", "createdAt"),
            Map.entry("updatedAt", "updatedAt"));

    private final MedicineRepository medicineRepository;
    private final CategoryRepository categoryRepository;
    private final MedicineMapper medicineMapper;

    /** {@inheritDoc} */
    @Override
    @Transactional
    public MedicineResponse create(MedicineCreateRequest request) {
        Category category = findCategory(request.categoryId());
        checkNewMedicineIsUnique(request);
        Medicine medicine = medicineMapper.toEntity(request);
        medicine.setCategory(category);
        return medicineMapper.toResponse(medicineRepository.save(medicine));
    }

    /** {@inheritDoc} */
    @Override
    public MedicineResponse get(Long id) {
        return medicineMapper.toResponse(findMedicine(id));
    }

    /** {@inheritDoc} */
    @Override
    public Page<MedicineResponse> list(Boolean active, Long categoryId, String search, Pageable pageable) {
        boolean activeFilter = active == null || active;
        String searchFilter = search == null || search.isBlank() ? null : search;
        return medicineRepository
                .search(activeFilter, categoryId, searchFilter, toEntityPageable(pageable))
                .map(medicineMapper::toResponse);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public MedicineResponse update(Long id, MedicineUpdateRequest request) {
        Medicine medicine = findMedicine(id);
        Category category = findCategory(request.categoryId());
        // Checked before the entity changes: a query would otherwise flush the duplicate values first.
        checkUpdatedMedicineIsUnique(id, request);
        medicineMapper.update(request, medicine);
        medicine.setCategory(category);
        // Flush now so that the response carries the new updatedAt.
        return medicineMapper.toResponse(medicineRepository.saveAndFlush(medicine));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void deactivate(Long id) {
        findMedicine(id).setActive(false);
    }

    /**
     * Loads a medicine with its category.
     *
     * @param id medicine id
     * @return the medicine
     * @throws ResourceNotFoundException if no medicine has this id
     */
    private Medicine findMedicine(Long id) {
        return medicineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine %d not found".formatted(id)));
    }

    /**
     * Loads the category named by a request.
     *
     * @param categoryId category id
     * @return the category
     * @throws BusinessRuleException if no category has this id
     */
    private Category findCategory(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new BusinessRuleException("Category %d does not exist".formatted(categoryId)));
    }

    /**
     * Rejects a new medicine whose SKU or pack is already used.
     *
     * @param request data of the new medicine
     * @throws DuplicateResourceException if the SKU or the pack is already used
     */
    private void checkNewMedicineIsUnique(MedicineCreateRequest request) {
        if (medicineRepository.existsBySku(request.sku())) {
            throw duplicateSku(request.sku());
        }
        if (medicineRepository.existsByNameAndStrengthAndFormAndUnitsPerPack(
                request.name(), request.strength(), request.form(), request.unitsPerPack())) {
            throw duplicatePack();
        }
    }

    /**
     * Rejects an update that would take the SKU or pack of another medicine.
     *
     * @param id      medicine being updated
     * @param request new values
     * @throws DuplicateResourceException if another medicine uses the SKU or the pack
     */
    private void checkUpdatedMedicineIsUnique(Long id, MedicineUpdateRequest request) {
        if (medicineRepository.existsBySkuAndIdNot(request.sku(), id)) {
            throw duplicateSku(request.sku());
        }
        if (medicineRepository.existsByNameAndStrengthAndFormAndUnitsPerPackAndIdNot(
                request.name(), request.strength(), request.form(), request.unitsPerPack(), id)) {
            throw duplicatePack();
        }
    }

    /**
     * Builds the error for a SKU that is already used.
     *
     * @param sku the SKU
     * @return the exception to throw
     */
    private DuplicateResourceException duplicateSku(String sku) {
        return new DuplicateResourceException("A medicine with SKU %s already exists".formatted(sku));
    }

    /**
     * Builds the error for a pack that already exists.
     *
     * @return the exception to throw
     */
    private DuplicateResourceException duplicatePack() {
        return new DuplicateResourceException(
                "A medicine with the same name, strength, form and units per pack already exists");
    }

    /**
     * Translates the sort of a page request from response fields to entity paths.
     *
     * @param pageable page request using response field names
     * @return the same page with a sort the repository understands
     * @throws InvalidSortPropertyException if a sort property is not supported
     */
    private Pageable toEntityPageable(Pageable pageable) {
        Sort sort = toEntitySort(pageable.getSort());
        return pageable.isPaged()
                ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort)
                : Pageable.unpaged(sort);
    }

    /**
     * Applies the default sort and adds the id, so that pages stay stable when values are equal.
     *
     * @param requested sort on response field names, possibly unsorted
     * @return the sort on entity paths
     * @throws InvalidSortPropertyException if a sort property is not supported
     */
    private Sort toEntitySort(Sort requested) {
        List<Sort.Order> orders = requested.stream().map(this::toEntityOrder).toList();
        Sort sort = orders.isEmpty() ? Sort.by(DEFAULT_SORT_PROPERTY) : Sort.by(orders);
        return sort.and(Sort.by("id"));
    }

    /**
     * Translates one sort order. Only property and direction are kept, because ignoring case
     * would fail on fields that are not text.
     *
     * @param order order on a response field
     * @return the order on the matching entity path
     * @throws InvalidSortPropertyException if the property is not supported
     */
    private Sort.Order toEntityOrder(Sort.Order order) {
        String path = SORT_PATHS.get(order.getProperty());
        if (path == null) {
            throw new InvalidSortPropertyException("Unknown sort property: " + order.getProperty());
        }
        return new Sort.Order(order.getDirection(), path);
    }
}
