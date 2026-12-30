package com.ynshb;

import com.ynshb.entity.Category;
import com.ynshb.entity.Medicine;
import com.ynshb.entity.MedicineForm;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Test data of the medicine catalogue. Every value is unlike the rows of db/demo-data.sql.
 */
public final class MedicineTestData {

    private MedicineTestData() {
    }

    /**
     * Builds the request body of the Efferalgan medicine of acceptance criterion 1.
     *
     * @param categoryId category of the medicine
     * @return a mutable JSON body of a create request
     */
    public static Map<String, Object> efferalgan(Long categoryId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "Efferalgan");
        body.put("genericName", "Paracetamol");
        body.put("strength", "500 mg");
        body.put("form", "TABLET");
        body.put("unitsPerPack", 16);
        body.put("description", "Pain and fever relief");
        body.put("price", new BigDecimal("2.50"));
        body.put("sku", "PAIN-EFF-500");
        body.put("requiresPrescription", false);
        body.put("reorderLevel", 10);
        body.put("categoryId", categoryId);
        return body;
    }

    /**
     * Builds an unsaved category with a unique name and slug.
     *
     * @return the category
     */
    public static Category category() {
        String unique = "test-" + UUID.randomUUID();
        return Category.builder().name(unique).slug(unique).build();
    }

    /**
     * Starts an unsaved medicine; the SKU also makes the pack unique.
     *
     * @param sku      SKU, also used as the name
     * @param category category of the medicine
     * @return a builder that tests can adjust
     */
    public static Medicine.MedicineBuilder medicine(String sku, Category category) {
        return Medicine.builder()
                .name(sku)
                .genericName("Testgeneric")
                .strength("500 mg")
                .form(MedicineForm.TABLET)
                .unitsPerPack(16)
                .price(new BigDecimal("2.50"))
                .sku(sku)
                .reorderLevel(10)
                .category(category);
    }
}
