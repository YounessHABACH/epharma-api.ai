package com.ynshb.repository;

import com.ynshb.entity.Medicine;
import com.ynshb.entity.MedicineForm;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link Medicine}. The duplicate checks cover active and inactive medicines.
 */
public interface MedicineRepository extends JpaRepository<Medicine, Long> {

    /**
     * Finds a medicine, active or not, and loads its category in the same query.
     *
     * @param id medicine id
     * @return the medicine, or empty if none has this id
     */
    @Override
    @EntityGraph(attributePaths = "category")
    Optional<Medicine> findById(Long id);

    /**
     * Returns one page of medicines with their categories.
     * The search uses {@code locate} rather than {@code like}, so {@code %} and {@code _} are
     * literal. The casts give PostgreSQL the type of a parameter that is null.
     *
     * @param active     whether to list active or inactive medicines
     * @param categoryId category to keep, or null for all categories
     * @param search     part of the name or generic name, ignoring case, or null for no search
     * @param pageable   page number, size and sort
     * @return the matching page
     */
    @EntityGraph(attributePaths = "category")
    @Query("""
            select m from Medicine m
            where m.active = :active
              and (cast(:categoryId as Long) is null or m.category.id = :categoryId)
              and (cast(:search as String) is null
                   or locate(lower(cast(:search as String)), lower(m.name)) > 0
                   or locate(lower(cast(:search as String)), lower(m.genericName)) > 0)
            """)
    Page<Medicine> search(@Param("active") boolean active,
                          @Param("categoryId") Long categoryId,
                          @Param("search") String search,
                          Pageable pageable);

    /**
     * Checks whether a SKU is already used, for a new medicine.
     *
     * @param sku internal product code
     * @return true if a medicine has this SKU
     */
    boolean existsBySku(String sku);

    /**
     * Checks whether a SKU is used by another medicine, for an update.
     *
     * @param sku internal product code
     * @param id  id of the medicine being updated, which is ignored
     * @return true if another medicine has this SKU
     */
    boolean existsBySkuAndIdNot(String sku, Long id);

    /**
     * Checks whether a pack already exists, for a new medicine.
     *
     * @param name         brand name
     * @param strength     strength, for example {@code 500 mg}
     * @param form         pharmaceutical form
     * @param unitsPerPack units in one pack
     * @return true if a medicine has the same four values
     */
    boolean existsByNameAndStrengthAndFormAndUnitsPerPack(
            String name, String strength, MedicineForm form, Integer unitsPerPack);

    /**
     * Checks whether another medicine is the same pack, for an update.
     *
     * @param name         brand name
     * @param strength     strength, for example {@code 500 mg}
     * @param form         pharmaceutical form
     * @param unitsPerPack units in one pack
     * @param id           id of the medicine being updated, which is ignored
     * @return true if another medicine has the same four values
     */
    boolean existsByNameAndStrengthAndFormAndUnitsPerPackAndIdNot(
            String name, String strength, MedicineForm form, Integer unitsPerPack, Long id);
}
