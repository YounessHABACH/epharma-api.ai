package com.ynshb.mapper;

import com.ynshb.dto.MedicineCreateRequest;
import com.ynshb.dto.MedicineResponse;
import com.ynshb.dto.MedicineUpdateRequest;
import com.ynshb.entity.Medicine;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

/**
 * Converts between {@link Medicine} and its request and response records.
 * The category is never resolved here; the caller sets it on the entity.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface MedicineMapper {

    /**
     * Builds a new active medicine from a create request.
     *
     * @param request data of the medicine to add
     * @return an unsaved medicine without id, category and timestamps
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "active", constant = "true")
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Medicine toEntity(MedicineCreateRequest request);

    /**
     * Builds the response returned to the client.
     *
     * @param medicine medicine with its category loaded
     * @return the medicine with the id and name of its category
     */
    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "categoryName", source = "category.name")
    MedicineResponse toResponse(Medicine medicine);

    /**
     * Copies the values of an update request onto a stored medicine.
     * Id, category and timestamps are left untouched.
     *
     * @param request new values
     * @param medicine medicine to modify in place
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void update(MedicineUpdateRequest request, @MappingTarget Medicine medicine);
}
