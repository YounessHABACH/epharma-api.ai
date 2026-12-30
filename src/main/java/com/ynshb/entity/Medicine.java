package com.ynshb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * One sellable pack in the catalogue, mapped to {@code medicines}.
 * Stock is not held here; it is kept per batch.
 */
@Entity
@Table(
    name = "medicines", 
    uniqueConstraints = @UniqueConstraint(
        name = "uk_medicines_pack",
        columnNames = {"name", "strength", "form", "units_per_pack"}
    )
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Medicine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "generic_name", nullable = false, length = 200)
    private String genericName;

    @Column(nullable = false, length = 50)
    private String strength;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MedicineForm form;

    /** Tablets, ml, g or doses in one pack. */
    @Column(name = "units_per_pack", nullable = false)
    private Integer unitsPerPack;

    @Column(columnDefinition = "text")
    private String description;

    /** Selling price of one pack. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(nullable = false, unique = true, length = 100)
    private String sku;

    @Builder.Default
    @Column(name = "requires_prescription", nullable = false)
    private boolean requiresPrescription = false;

    /** Restock when the number of packs falls to this level. */
    @Builder.Default
    @Column(name = "reorder_level", nullable = false)
    private Integer reorderLevel = 0;

    /** Inactive medicines are withdrawn but never deleted. */
    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
