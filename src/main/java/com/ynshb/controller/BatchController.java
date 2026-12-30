package com.ynshb.controller;

import com.ynshb.dto.BatchCreateRequest;
import com.ynshb.dto.BatchResponse;
import com.ynshb.service.BatchService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints of the medicine batches, documented in {@code docs/api/batches.yaml}.
 */
@RestController
@RequestMapping("/api/v1/batches")
@RequiredArgsConstructor
public class BatchController {

    private final BatchService batchService;

    /**
     * Records a delivery.
     *
     * @param request data of the delivery
     * @return 201 with the stored batch and its address in the {@code Location} header
     */
    @PostMapping
    public ResponseEntity<BatchResponse> create(@Valid @RequestBody BatchCreateRequest request) {
        BatchResponse batch = batchService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}")
                .build(batch.id());
        return ResponseEntity.created(location).body(batch);
    }

    /**
     * Returns one batch.
     *
     * @param id batch id
     * @return 200 with the batch
     */
    @GetMapping("/{id}")
    public ResponseEntity<BatchResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(batchService.get(id));
    }

    /**
     * Returns one page of expired batches that still have packs.
     *
     * @param pageable page number and size (20 by default)
     * @return 200 with the page
     */
    @GetMapping("/expired")
    public ResponseEntity<PagedModel<BatchResponse>> listExpired(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(batchService.listExpired(pageable)));
    }

    /**
     * Returns one page of batches that expire soon.
     *
     * @param days     length of the period after today, 0 to 365, 90 when absent
     * @param pageable page number and size (20 by default)
     * @return 200 with the page
     */
    @GetMapping("/near-expiry")
    public ResponseEntity<PagedModel<BatchResponse>> listNearExpiry(
            @RequestParam(defaultValue = "90") @Min(0) @Max(365) int days,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(batchService.listNearExpiry(days, pageable)));
    }
}
