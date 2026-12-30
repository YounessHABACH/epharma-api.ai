package com.ynshb.repository;

import static com.ynshb.MedicineTestData.medicine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ynshb.MedicineTestData;
import com.ynshb.entity.Category;
import com.ynshb.entity.Medicine;
import com.ynshb.entity.MedicineForm;
import java.util.List;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * Queries and constraints of the medicine catalogue on PostgreSQL. Every test is rolled back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class MedicineRepositoryIT {

    @Autowired
    private MedicineRepository repository;
    @Autowired
    private TestEntityManager entityManager;

    private Category category;

    /** Creates the category that the medicines of a test belong to. */
    @BeforeEach
    void createCategory() {
        category = entityManager.persist(MedicineTestData.category());
    }

    private Medicine store(Medicine.MedicineBuilder builder) {
        Medicine stored = entityManager.persistAndFlush(builder.build());
        entityManager.clear();
        return stored;
    }

    private List<String> search(boolean active, Long categoryId, String text) {
        return repository.search(active, categoryId, text, PageRequest.of(0, 100, Sort.by("name", "id")))
                .map(Medicine::getSku)
                .getContent();
    }

    @Test
    void should_loadCategory_when_findingById() {
        // Arrange
        Long id = store(medicine("TEST-A", category)).getId();

        // Act
        Medicine found = repository.findById(id).orElseThrow();

        // Assert
        assertThat(Hibernate.isInitialized(found.getCategory())).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"true, TEST-ON", "false, TEST-OFF"})
    void should_filterOnActiveFlag_when_searching(boolean active, String expectedSku) {
        // Arrange
        store(medicine("TEST-ON", category));
        store(medicine("TEST-OFF", category).active(false));

        // Act
        List<String> skus = search(active, category.getId(), null);

        // Assert
        assertThat(skus).containsExactly(expectedSku);
    }

    @Test
    void should_keepOnlyTheCategory_when_categoryIsGiven() {
        // Arrange
        Category otherCategory = entityManager.persist(MedicineTestData.category());
        store(medicine("TEST-MINE", category));
        store(medicine("TEST-OTHER", otherCategory));

        // Act
        List<String> skus = search(true, category.getId(), null);

        // Assert
        assertThat(skus).containsExactly("TEST-MINE");
    }

    @Test
    void should_matchPartOfName_when_caseDiffers() {
        // Arrange
        store(medicine("TEST-A", category).name("Qzvbrand"));

        // Act
        List<String> skus = search(true, null, "ZVBR");

        // Assert
        assertThat(skus).containsExactly("TEST-A");
    }

    @Test
    void should_matchPartOfGenericName_when_nameDoesNotMatch() {
        // Arrange
        store(medicine("TEST-A", category).genericName("Qxvbetamine"));

        // Act
        List<String> skus = search(true, null, "xvbeta");

        // Assert
        assertThat(skus).containsExactly("TEST-A");
    }

    @ParameterizedTest
    @CsvSource({"%, TEST-PERCENT", "_, TEST-UNDERSCORE"})
    void should_treatWildcardAsLiteral_when_searchContainsIt(String text, String expectedSku) {
        // Arrange
        store(medicine("TEST-PERCENT", category).name("Zinc 1%"));
        store(medicine("TEST-UNDERSCORE", category).name("Vita_B"));
        store(medicine("TEST-PLAIN", category).name("Plainbrand"));

        // Act
        List<String> skus = search(true, category.getId(), text);

        // Assert
        assertThat(skus).containsExactly(expectedSku);
    }

    @Test
    void should_returnRemainingRows_when_secondPageIsRequested() {
        // Arrange
        store(medicine("TEST-C", category));
        store(medicine("TEST-A", category));
        store(medicine("TEST-B", category));

        // Act
        Page<Medicine> page = repository.search(true, category.getId(), null, PageRequest.of(1, 2, Sort.by("name")));

        // Assert
        assertThat(page).extracting(Medicine::getSku).containsExactly("TEST-C");
    }

    @Test
    void should_seeSkuOfInactiveMedicine_when_checkingDuplicates() {
        // Arrange
        store(medicine("TEST-A", category).active(false));

        // Act
        boolean exists = repository.existsBySku("TEST-A");

        // Assert
        assertThat(exists).isTrue();
    }

    @Test
    void should_seePackOfInactiveMedicine_when_checkingDuplicates() {
        // Arrange
        store(medicine("TEST-A", category).active(false));

        // Act
        boolean exists = repository.existsByNameAndStrengthAndFormAndUnitsPerPack(
                "TEST-A", "500 mg", MedicineForm.TABLET, 16);

        // Assert
        assertThat(exists).isTrue();
    }

    @Test
    void should_ignoreOwnRowOnly_when_checkingSkuForUpdate() {
        // Arrange
        Long own = store(medicine("TEST-A", category)).getId();
        Long other = store(medicine("TEST-B", category)).getId();

        // Act
        List<Boolean> results = List.of(
                repository.existsBySkuAndIdNot("TEST-A", own),
                repository.existsBySkuAndIdNot("TEST-A", other));

        // Assert
        assertThat(results).containsExactly(false, true);
    }

    @Test
    void should_ignoreOwnRowOnly_when_checkingPackForUpdate() {
        // Arrange
        Long own = store(medicine("TEST-A", category)).getId();
        Long other = store(medicine("TEST-B", category)).getId();

        // Act
        List<Boolean> results = List.of(
                repository.existsByNameAndStrengthAndFormAndUnitsPerPackAndIdNot(
                        "TEST-A", "500 mg", MedicineForm.TABLET, 16, own),
                repository.existsByNameAndStrengthAndFormAndUnitsPerPackAndIdNot(
                        "TEST-A", "500 mg", MedicineForm.TABLET, 16, other));

        // Assert
        assertThat(results).containsExactly(false, true);
    }

    @Test
    void should_rejectRow_when_skuIsAlreadyUsed() {
        // Arrange
        store(medicine("TEST-A", category));
        Medicine duplicate = medicine("TEST-A", category).name("Otherbrand").build();

        // Act and Assert
        assertThatThrownBy(() -> repository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_medicines_sku");
    }

    @Test
    void should_rejectRow_when_packAlreadyExists() {
        // Arrange
        store(medicine("TEST-A", category));
        Medicine duplicate = medicine("TEST-B", category).name("TEST-A").build();

        // Act and Assert
        assertThatThrownBy(() -> repository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_medicines_pack");
    }
}
