package com.ynshb.service.impl;

import com.ynshb.dto.StockResponse;
import com.ynshb.entity.Medicine;
import com.ynshb.exception.ResourceNotFoundException;
import com.ynshb.mapper.BatchMapper;
import com.ynshb.repository.MedicineBatchRepository;
import com.ynshb.repository.MedicineRepository;
import com.ynshb.service.StockService;
import java.time.Clock;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sellable stock and low-stock rules.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockServiceImpl implements StockService {

    private final MedicineRepository medicineRepository;
    private final MedicineBatchRepository batchRepository;
    private final BatchMapper batchMapper;
    private final Clock clock;

    /** {@inheritDoc} */
    @Override
    public StockResponse get(Long medicineId) {
        Medicine medicine = medicineRepository.findById(medicineId)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine %d not found".formatted(medicineId)));
        long sellable = batchRepository.sumSellableQuantity(medicineId, LocalDate.now(clock));
        return batchMapper.toStockResponse(medicine, sellable, sellable <= medicine.getReorderLevel());
    }
}
