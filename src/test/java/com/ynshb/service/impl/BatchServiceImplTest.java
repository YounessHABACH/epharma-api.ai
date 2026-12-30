package com.ynshb.service.impl;

import static com.ynshb.BatchTestData.NOW;
import static com.ynshb.BatchTestData.TODAY;
import static com.ynshb.BatchTestData.batch;
import static com.ynshb.MedicineTestData.medicine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ynshb.dto.BatchCreateRequest;
import com.ynshb.dto.BatchResponse;
import com.ynshb.entity.Category;
import com.ynshb.entity.Medicine;
import com.ynshb.entity.MedicineBatch;
import com.ynshb.exception.BusinessRuleException;
import com.ynshb.exception.DuplicateResourceException;
import com.ynshb.exception.ResourceNotFoundException;
import com.ynshb.mapper.BatchMapper;
import com.ynshb.repository.MedicineBatchRepository;
import com.ynshb.repository.MedicineRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * Receipt rules and lists of the batches.
 */
@ExtendWith(MockitoExtension.class)
class BatchServiceImplTest {

    @Mock
    private MedicineBatchRepository batchRepository;
    @Mock
    private MedicineRepository medicineRepository;

    private BatchServiceImpl service;

    /** Builds the service with the clock of the acceptance criteria. */
    @BeforeEach
    void createService() {
        service = serviceAt(NOW, ZoneOffset.UTC);
    }

    private BatchServiceImpl serviceAt(Instant instant, ZoneId zone) {
        return new BatchServiceImpl(batchRepository, medicineRepository,
                Mappers.getMapper(BatchMapper.class), Clock.fixed(instant, zone));
    }

    private static BatchCreateRequest request(String expiryDate) {
        return new BatchCreateRequest(5L, " Test-Lot ", LocalDate.parse(expiryDate), 100, new BigDecimal("1.4"));
    }

    private static Medicine storedMedicine(boolean active) {
        return medicine("TEST-A", new Category()).id(5L).active(active).build();
    }

    private void medicineIs(boolean active) {
        when(medicineRepository.findById(5L)).thenReturn(Optional.of(storedMedicine(active)));
    }

    private void saveReturnsTheBatch() {
        when(batchRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void should_storeAllPacksAndClockTimeInMicroseconds_when_batchIsReceived() {
        // Arrange
        service = serviceAt(Instant.parse("2001-03-10T12:00:00.123456789Z"), ZoneOffset.UTC);
        medicineIs(true);
        saveReturnsTheBatch();

        // Act
        BatchResponse response = service.create(request("2002-05-10"));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(response.medicineId()).isEqualTo(5L);
            softly.assertThat(response.medicineName()).isEqualTo("TEST-A");
            softly.assertThat(response.batchNumber()).isEqualTo(" Test-Lot ");
            softly.assertThat(response.quantityReceived()).isEqualTo(100);
            softly.assertThat(response.quantityRemaining()).isEqualTo(100);
            softly.assertThat(response.purchasePrice()).isEqualTo(new BigDecimal("1.40"));
            softly.assertThat(response.receivedAt()).isEqualTo(Instant.parse("2001-03-10T12:00:00.123456Z"));
        });
    }

    @Test
    void should_acceptBatch_when_itExpiresToday() {
        // Arrange
        medicineIs(true);
        saveReturnsTheBatch();

        // Act
        BatchResponse response = service.create(request("2001-03-10"));

        // Assert
        assertThat(response.expiryDate()).isEqualTo(TODAY);
    }

    @Test
    void should_throwBusinessRule_when_batchExpiredYesterday() {
        // Arrange
        medicineIs(true);

        // Act and Assert
        assertThatThrownBy(() -> service.create(request("2001-03-09")))
                .isInstanceOf(BusinessRuleException.class);
        verify(batchRepository, never()).save(any());
    }

    @Test
    void should_useTheDateOfTheZone_when_itIsAlreadyTomorrowThere() {
        // Arrange
        service = serviceAt(Instant.parse("2001-03-10T23:30:00Z"), ZoneOffset.ofHours(2));
        medicineIs(true);

        // Act and Assert
        assertThatThrownBy(() -> service.create(request("2001-03-10")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void should_throwBusinessRuleBeforeOtherChecks_when_medicineIsUnknown() {
        // Arrange
        when(medicineRepository.findById(5L)).thenReturn(Optional.empty());

        // Act and Assert
        assertThatThrownBy(() -> service.create(request("2001-03-09")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Medicine 5");
        verifyNoInteractions(batchRepository);
    }

    @Test
    void should_throwBusinessRuleBeforeOtherChecks_when_medicineIsInactive() {
        // Arrange
        medicineIs(false);

        // Act and Assert
        assertThatThrownBy(() -> service.create(request("2001-03-09")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
        verifyNoInteractions(batchRepository);
    }

    @Test
    void should_throwDuplicate_when_medicineAlreadyHasTheNumber() {
        // Arrange
        medicineIs(true);
        when(batchRepository.existsByMedicineIdAndBatchNumber(5L, " Test-Lot ")).thenReturn(true);

        // Act and Assert
        assertThatThrownBy(() -> service.create(request("2002-05-10")))
                .isInstanceOf(DuplicateResourceException.class);
        verify(batchRepository, never()).save(any());
    }

    @Test
    void should_returnBatch_when_itExists() {
        // Arrange
        MedicineBatch stored = batch(storedMedicine(true), "TEST-LOT", "2002-05-10").id(7L).build();
        when(batchRepository.findById(7L)).thenReturn(Optional.of(stored));

        // Act
        BatchResponse response = service.get(7L);

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(response.id()).isEqualTo(7L);
            softly.assertThat(response.medicineName()).isEqualTo("TEST-A");
            softly.assertThat(response.receivedAt()).isEqualTo(NOW);
        });
    }

    @Test
    void should_throwNotFound_when_batchDoesNotExist() {
        // Arrange
        when(batchRepository.findById(999999L)).thenReturn(Optional.empty());

        // Act and Assert
        assertThatThrownBy(() -> service.get(999999L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void should_queryFromTodayWithoutSort_when_listingExpired() {
        // Arrange
        PageRequest unsorted = PageRequest.of(1, 2);
        when(batchRepository.findExpired(TODAY, unsorted)).thenReturn(new PageImpl<>(
                List.of(batch(storedMedicine(true), "TEST-LOT", "2001-03-09").build()), unsorted, 3));

        // Act
        Page<BatchResponse> page = service.listExpired(PageRequest.of(1, 2, Sort.by("purchasePrice")));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(page.getContent()).extracting(BatchResponse::batchNumber)
                    .containsExactly("TEST-LOT");
            softly.assertThat(page.getTotalElements()).isEqualTo(3);
        });
    }

    @Test
    void should_queryUpToTodayPlusDaysWithoutSort_when_listingNearExpiry() {
        // Arrange
        PageRequest unsorted = PageRequest.of(0, 20);
        when(batchRepository.findExpiringBetween(TODAY, LocalDate.parse("2001-04-09"), unsorted))
                .thenReturn(Page.empty(unsorted));

        // Act
        service.listNearExpiry(30, PageRequest.of(0, 20, Sort.by("unknownField")));

        // Assert
        verify(batchRepository).findExpiringBetween(TODAY, LocalDate.parse("2001-04-09"), unsorted);
    }

    @Test
    void should_startNearExpiryOnTheDateOfTheZone_when_itIsAlreadyTomorrowThere() {
        // Arrange
        service = serviceAt(Instant.parse("2001-03-10T23:30:00Z"), ZoneOffset.ofHours(2));
        ArgumentCaptor<LocalDate> from = ArgumentCaptor.forClass(LocalDate.class);
        when(batchRepository.findExpiringBetween(from.capture(), any(), any())).thenReturn(Page.empty());

        // Act
        service.listNearExpiry(0, PageRequest.of(0, 20));

        // Assert
        assertThat(from.getValue()).isEqualTo(LocalDate.parse("2001-03-11"));
    }
}
