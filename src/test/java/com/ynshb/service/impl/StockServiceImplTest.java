package com.ynshb.service.impl;

import static com.ynshb.BatchTestData.NOW;
import static com.ynshb.BatchTestData.TODAY;
import static com.ynshb.MedicineTestData.medicine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ynshb.dto.StockResponse;
import com.ynshb.entity.Category;
import com.ynshb.exception.ResourceNotFoundException;
import com.ynshb.mapper.BatchMapper;
import com.ynshb.repository.MedicineBatchRepository;
import com.ynshb.repository.MedicineRepository;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Sellable stock and low-stock rules.
 */
@ExtendWith(MockitoExtension.class)
class StockServiceImplTest {

    @Mock
    private MedicineRepository medicineRepository;
    @Mock
    private MedicineBatchRepository batchRepository;

    private StockServiceImpl service;

    /** Builds the service with the clock of the acceptance criteria. */
    @BeforeEach
    void createService() {
        service = new StockServiceImpl(medicineRepository, batchRepository,
                Mappers.getMapper(BatchMapper.class), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @ParameterizedTest
    @CsvSource({
            "31, 30, true, false",
            "30, 30, true, true",
            "0, 30, true, true",
            "0, 0, true, true",
            "5, 0, false, false",
            "4294967294, 30, true, false"
    })
    void should_returnStockAndFlag_when_medicineExists(
            long sellable, int reorderLevel, boolean active, boolean lowStock) {
        // Arrange
        when(medicineRepository.findById(5L)).thenReturn(Optional.of(
                medicine("TEST-A", new Category()).id(5L).active(active).reorderLevel(reorderLevel).build()));
        when(batchRepository.sumSellableQuantity(5L, TODAY)).thenReturn(sellable);

        // Act
        StockResponse response = service.get(5L);

        // Assert
        assertThat(response).isEqualTo(new StockResponse(5L, sellable, reorderLevel, lowStock));
    }

    @Test
    void should_throwNotFound_when_medicineDoesNotExist() {
        // Arrange
        when(medicineRepository.findById(999999L)).thenReturn(Optional.empty());

        // Act and Assert
        assertThatThrownBy(() -> service.get(999999L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(batchRepository);
    }
}
