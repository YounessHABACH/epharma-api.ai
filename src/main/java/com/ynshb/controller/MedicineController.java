package com.ynshb.controller;

import com.ynshb.dto.MedicineCreateRequest;
import com.ynshb.dto.MedicineResponse;
import com.ynshb.dto.MedicineUpdateRequest;
import com.ynshb.service.MedicineService;
import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints of the medicine catalogue, documented in {@code docs/api/medicines.yaml}.
 */
@RestController
@RequestMapping("/api/v1/medicines")
@RequiredArgsConstructor
public class MedicineController {

    private final MedicineService medicineService;

    /**
     * Adds a medicine to the catalogue.
     *
     * @param request data of the new medicine
     * @return 201 with the stored medicine and its address in the {@code Location} header
     */
    @PostMapping
    public ResponseEntity<MedicineResponse> create(@Valid @RequestBody MedicineCreateRequest request) {
        MedicineResponse medicine = medicineService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}")
                .build(medicine.id());
        return ResponseEntity.created(location).body(medicine);
    }

    /**
     * Returns one medicine, active or not.
     *
     * @param id medicine id
     * @return 200 with the medicine
     */
    @GetMapping("/{id}")
    public ResponseEntity<MedicineResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(medicineService.get(id));
    }

    /**
     * Returns one page of medicines.
     *
     * @param search     part of the name or generic name, optional
     * @param categoryId category to keep, optional
     * @param active     whether to list active or inactive medicines, active when absent
     * @param pageable   page number, size (20 by default) and sort
     * @return 200 with the page
     */
    @GetMapping
    public ResponseEntity<PagedModel<MedicineResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(medicineService.list(active, categoryId, search, pageable)));
    }

    /**
     * Replaces the values of a medicine.
     *
     * @param id      medicine id
     * @param request new values
     * @return 200 with the updated medicine
     */
    @PutMapping("/{id}")
    public ResponseEntity<MedicineResponse> update(
            @PathVariable Long id, @Valid @RequestBody MedicineUpdateRequest request) {
        return ResponseEntity.ok(medicineService.update(id, request));
    }

    /**
     * Withdraws a medicine. The medicine stays in the database.
     *
     * @param id medicine id
     * @return 204 without a body
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        medicineService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
