package com.ynshb.controller;

import com.ynshb.dto.StockResponse;
import com.ynshb.service.StockService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoint of the sellable stock, documented in {@code docs/api/batches.yaml}.
 */
@RestController
@RequestMapping("/api/v1/medicines/{id}/stock")
@RequiredArgsConstructor
public class StockController {

    private final StockService stockService;

    /**
     * Returns the sellable stock of a medicine.
     *
     * @param id medicine id
     * @return 200 with the stock
     */
    @GetMapping
    public ResponseEntity<StockResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(stockService.get(id));
    }
}
