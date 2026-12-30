package com.ynshb.repository;

import static com.ynshb.BatchTestData.TODAY;
import static com.ynshb.BatchTestData.batch;
import static com.ynshb.MedicineTestData.medicine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import com.ynshb.MedicineTestData;
import com.ynshb.entity.Category;
import com.ynshb.entity.Medicine;
import com.ynshb.entity.MedicineBatch;
import java.util.List;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

/**
 * Queries and constraints of the batches on PostgreSQL. The dates are far before those of the demo
 * data. Every test is rolled back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class MedicineBatchRepositoryIT {

    @Autowired
    private MedicineBatchRepository repository;
    @Autowired
    private TestEntityManager entityManager;

    private Category category;
    private Medicine medicine;

    /** Creates the medicine that the batches of a test belong to. */
    @BeforeEach
    void createMedicine() {
        category = entityManager.persist(MedicineTestData.category());
        medicine = entityManager.persist(medicine("TEST-BATCH-A", category).build());
    }

    private MedicineBatch store(MedicineBatch.MedicineBatchBuilder builder) {
        MedicineBatch stored = entityManager.persistAndFlush(builder.build());
        entityManager.clear();
        return stored;
    }

    private static List<String> numbers(Page<MedicineBatch> page) {
        return page.map(MedicineBatch::getBatchNumber).getContent();
    }

    @Test
    void should_loadMedicine_when_findingById() {
        // Arrange
        Long id = store(batch(medicine, "TEST-LOT", "2002-05-10")).getId();

        // Act
        MedicineBatch found = repository.findById(id).orElseThrow();

        // Assert
        assertThat(Hibernate.isInitialized(found.getMedicine())).isTrue();
    }

    @Test
    void should_compareNumberExactlyPerMedicine_when_checkingDuplicates() {
        // Arrange
        Medicine other = entityManager.persist(medicine("TEST-BATCH-B", category).build());
        store(batch(medicine, "Test-Lot", "2002-05-10"));

        // Act
        List<Boolean> results = List.of(
                repository.existsByMedicineIdAndBatchNumber(medicine.getId(), "Test-Lot"),
                repository.existsByMedicineIdAndBatchNumber(medicine.getId(), "test-lot"),
                repository.existsByMedicineIdAndBatchNumber(medicine.getId(), "Test-Lot "),
                repository.existsByMedicineIdAndBatchNumber(other.getId(), "Test-Lot"));

        // Assert
        assertThat(results).containsExactly(true, false, false, false);
    }

    @Test
    void should_returnExpiredBatchesWithPacksInOrder_when_findingExpired() {
        // Arrange
        store(batch(medicine, "TEST-B", "2001-03-09"));
        store(batch(medicine, "TEST-C", "2001-03-09"));
        store(batch(medicine, "TEST-A", "2001-03-01"));
        store(batch(medicine, "TEST-EMPTY", "2001-03-01").quantityRemaining(0));
        store(batch(medicine, "TEST-TODAY", "2001-03-10"));

        // Act
        Page<MedicineBatch> page = repository.findExpired(TODAY, PageRequest.of(0, 100));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(numbers(page)).containsExactly("TEST-A", "TEST-B", "TEST-C");
            softly.assertThat(page.getContent())
                    .allMatch(found -> Hibernate.isInitialized(found.getMedicine()));
        });
    }

    @Test
    void should_includeBothEnds_when_findingBatchesExpiringBetween() {
        // Arrange
        store(batch(medicine, "TEST-LAST", "2001-06-08"));
        store(batch(medicine, "TEST-FIRST", "2001-03-10"));
        store(batch(medicine, "TEST-BEFORE", "2001-03-09"));
        store(batch(medicine, "TEST-AFTER", "2001-06-09"));
        store(batch(medicine, "TEST-EMPTY", "2001-04-01").quantityRemaining(0));

        // Act
        Page<MedicineBatch> page = repository.findExpiringBetween(TODAY, TODAY.plusDays(90), PageRequest.of(0, 100));

        // Assert
        assertSoftly(softly -> {
            softly.assertThat(numbers(page)).containsExactly("TEST-FIRST", "TEST-LAST");
            softly.assertThat(page.getContent())
                    .allMatch(found -> Hibernate.isInitialized(found.getMedicine()));
        });
    }

    @Test
    void should_sumNonExpiredPacksOfTheMedicine_when_summingSellableQuantity() {
        // Arrange
        Medicine other = entityManager.persist(medicine("TEST-BATCH-B", category).build());
        store(batch(medicine, "TEST-OLD", "2001-03-09").quantityRemaining(7));
        store(batch(medicine, "TEST-TODAY", "2001-03-10").quantityRemaining(4));
        store(batch(medicine, "TEST-NEW", "2002-05-10").quantityRemaining(3));
        store(batch(other, "TEST-OTHER", "2002-05-10"));

        // Act
        Long sum = repository.sumSellableQuantity(medicine.getId(), TODAY);

        // Assert
        assertThat(sum).isEqualTo(7L);
    }

    @Test
    void should_returnZero_when_summingAMedicineWithoutBatches() {
        // Arrange
        Long id = medicine.getId();

        // Act
        Long sum = repository.sumSellableQuantity(id, TODAY);

        // Assert
        assertThat(sum).isZero();
    }

    @Test
    void should_rejectRow_when_medicineAlreadyHasTheBatchNumber() {
        // Arrange
        store(batch(medicine, "TEST-LOT", "2002-05-10"));
        MedicineBatch duplicate = batch(medicine, "TEST-LOT", "2002-06-10").build();

        // Act and Assert
        assertThatThrownBy(() -> repository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_medicine_batches_number");
    }
}
