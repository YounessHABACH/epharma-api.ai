package com.ynshb.service.impl;

import static com.ynshb.MedicineTestData.medicine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.ynshb.dto.MedicineCreateRequest;
import com.ynshb.dto.MedicineResponse;
import com.ynshb.dto.MedicineUpdateRequest;
import com.ynshb.entity.Category;
import com.ynshb.entity.Medicine;
import com.ynshb.entity.MedicineForm;
import com.ynshb.exception.BusinessRuleException;
import com.ynshb.exception.DuplicateResourceException;
import com.ynshb.exception.InvalidSortPropertyException;
import com.ynshb.exception.ResourceNotFoundException;
import com.ynshb.mapper.MedicineMapper;
import com.ynshb.repository.CategoryRepository;
import com.ynshb.repository.MedicineRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Business rules of the medicine catalogue.
 */
@ExtendWith(MockitoExtension.class)
class MedicineServiceImplTest {

    private final Category category = Category.builder().id(1L).name("Pain Relief").build();

    @Mock
    private MedicineRepository medicineRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Spy
    private MedicineMapper medicineMapper = Mappers.getMapper(MedicineMapper.class);
    @InjectMocks
    private MedicineServiceImpl service;

    private static MedicineCreateRequest createRequest() {
        return new MedicineCreateRequest("Efferalgan", "Paracetamol", "500 mg", MedicineForm.TABLET, 16, null,
                new BigDecimal("2.50"), "PAIN-EFF-500", false, 10, 1L);
    }

    private static MedicineUpdateRequest updateRequest(boolean active) {
        return new MedicineUpdateRequest("Efferalgan", "Paracetamol", "500 mg", MedicineForm.TABLET, 16, null,
                new BigDecimal("2.80"), "PAIN-EFF-500", false, 10, 1L, active);
    }

    private Medicine stored(boolean active) {
        Medicine stored = medicine("PAIN-EFF-500", category).id(5L).active(active).build();
        when(medicineRepository.findById(5L)).thenReturn(Optional.of(stored));
        return stored;
    }

    private void categoryExists() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
    }

    @Test
    void should_saveActiveMedicineInCategory_when_requestIsValid() {
        // Arrange
        categoryExists();
        when(medicineRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        // Act
        MedicineResponse response = service.create(createRequest());

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(response.active()).isTrue();
            softly.assertThat(response.categoryName()).isEqualTo("Pain Relief");
            softly.assertThat(response.price()).isEqualByComparingTo("2.50");
        });
    }

    @Test
    void should_throwBusinessRule_when_categoryIsUnknownOnCreate() {
        // Arrange
        when(categoryRepository.findById(1L)).thenReturn(Optional.empty());

        // Act and Assert
        assertThatThrownBy(() -> service.create(createRequest())).isInstanceOf(BusinessRuleException.class);
        verify(medicineRepository, never()).save(any());
    }

    @Test
    void should_throwDuplicate_when_skuIsUsedOnCreate() {
        // Arrange
        categoryExists();
        when(medicineRepository.existsBySku("PAIN-EFF-500")).thenReturn(true);

        // Act and Assert
        assertThatThrownBy(() -> service.create(createRequest())).isInstanceOf(DuplicateResourceException.class);
        verify(medicineRepository, never()).save(any());
    }

    @Test
    void should_throwDuplicate_when_packExistsOnCreate() {
        // Arrange
        categoryExists();
        when(medicineRepository.existsByNameAndStrengthAndFormAndUnitsPerPack(
                "Efferalgan", "500 mg", MedicineForm.TABLET, 16)).thenReturn(true);

        // Act and Assert
        assertThatThrownBy(() -> service.create(createRequest())).isInstanceOf(DuplicateResourceException.class);
        verify(medicineRepository, never()).save(any());
    }

    @Test
    void should_returnInactiveMedicine_when_gettingWithdrawnOne() {
        // Arrange
        stored(false);

        // Act
        MedicineResponse response = service.get(5L);

        // Assert
        assertThat(response.active()).isFalse();
    }

    @Test
    void should_throwNotFound_when_gettingUnknownMedicine() {
        // Arrange
        when(medicineRepository.findById(9L)).thenReturn(Optional.empty());

        // Act and Assert
        assertThatThrownBy(() -> service.get(9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void should_replaceValuesAndReactivate_when_updatingInactiveMedicine() {
        // Arrange
        Medicine stored = stored(false);
        categoryExists();
        when(medicineRepository.saveAndFlush(stored)).thenReturn(stored);

        // Act
        MedicineResponse response = service.update(5L, updateRequest(true));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(response.price()).isEqualByComparingTo("2.80");
            softly.assertThat(response.active()).isTrue();
        });
    }

    @Test
    void should_throwDuplicateWithoutChangingEntity_when_updateTakesAnotherSku() {
        // Arrange
        Medicine stored = stored(true);
        categoryExists();
        when(medicineRepository.existsBySkuAndIdNot("PAIN-EFF-500", 5L)).thenReturn(true);

        // Act and Assert
        assertThatThrownBy(() -> service.update(5L, updateRequest(true)))
                .isInstanceOf(DuplicateResourceException.class);
        assertThat(stored.getPrice()).isEqualByComparingTo("2.50");
    }

    @Test
    void should_throwDuplicate_when_updateTakesAnotherPack() {
        // Arrange
        stored(true);
        categoryExists();
        when(medicineRepository.existsByNameAndStrengthAndFormAndUnitsPerPackAndIdNot(
                "Efferalgan", "500 mg", MedicineForm.TABLET, 16, 5L)).thenReturn(true);

        // Act and Assert
        assertThatThrownBy(() -> service.update(5L, updateRequest(true)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(medicineRepository, never()).saveAndFlush(any());
    }

    @Test
    void should_throwBusinessRule_when_categoryIsUnknownOnUpdate() {
        // Arrange
        stored(true);
        when(categoryRepository.findById(1L)).thenReturn(Optional.empty());

        // Act and Assert
        assertThatThrownBy(() -> service.update(5L, updateRequest(true))).isInstanceOf(BusinessRuleException.class);
        verify(medicineRepository, never()).saveAndFlush(any());
    }

    @Test
    void should_throwNotFound_when_updatingUnknownMedicine() {
        // Arrange
        when(medicineRepository.findById(9L)).thenReturn(Optional.empty());

        // Act and Assert
        assertThatThrownBy(() -> service.update(9L, updateRequest(true)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void should_setInactiveWithoutDeleting_when_deactivating() {
        // Arrange
        Medicine stored = stored(true);

        // Act
        service.deactivate(5L);

        // Assert
        assertThat(stored.isActive()).isFalse();
        verify(medicineRepository).findById(5L);
        verifyNoMoreInteractions(medicineRepository);
    }

    @Test
    void should_succeed_when_deactivatingInactiveMedicine() {
        // Arrange
        Medicine stored = stored(false);

        // Act
        service.deactivate(5L);

        // Assert
        assertThat(stored.isActive()).isFalse();
    }

    @Test
    void should_throwNotFound_when_deactivatingUnknownMedicine() {
        // Arrange
        when(medicineRepository.findById(9L)).thenReturn(Optional.empty());

        // Act and Assert
        assertThatThrownBy(() -> service.deactivate(9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void should_listActiveSortedByNameWithoutSearch_when_filtersAreAbsentOrBlank() {
        // Arrange
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(medicineRepository.search(eq(true), isNull(), isNull(), pageable.capture())).thenReturn(Page.empty());

        // Act
        service.list(null, null, "  ", PageRequest.of(0, 20));

        // Assert
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by("name").and(Sort.by("id")));
    }

    @Test
    void should_passFiltersToRepository_when_filtersAreGiven() {
        // Arrange
        Page<Medicine> page = new org.springframework.data.domain.PageImpl<>(
                List.of(medicine("PAIN-EFF-500", category).active(false).build()));
        when(medicineRepository.search(eq(false), eq(1L), eq("para"), any())).thenReturn(page);

        // Act
        Page<MedicineResponse> result = service.list(false, 1L, "para", PageRequest.of(0, 20));

        // Assert
        assertThat(result).extracting(MedicineResponse::sku).containsExactly("PAIN-EFF-500");
    }

    @Test
    void should_throwInvalidSort_when_sortPropertyIsUnknown() {
        // Arrange
        PageRequest pageable = PageRequest.of(0, 20, Sort.by("unknownField"));

        // Act and Assert
        assertThatThrownBy(() -> service.list(null, null, null, pageable))
                .isInstanceOf(InvalidSortPropertyException.class);
    }
}
