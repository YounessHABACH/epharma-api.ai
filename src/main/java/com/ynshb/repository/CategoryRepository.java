package com.ynshb.repository;

import com.ynshb.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Data access for {@link Category}. The inherited methods cover what the catalogue needs.
 */
public interface CategoryRepository extends JpaRepository<Category, Long> {
}
