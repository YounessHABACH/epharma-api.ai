package com.ynshb.mapper;

import com.ynshb.dto.BatchCreateRequest;
import com.ynshb.dto.BatchResponse;
import com.ynshb.dto.StockResponse;
import com.ynshb.entity.Medicine;
import com.ynshb.entity.MedicineBatch;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * Converts between {@link MedicineBatch} and its request and response records, and builds the
 * stock response. The medicine is never resolved here; the caller sets it on the entity.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BatchMapper {

    /**
     * Builds a new batch from a receipt request.
     *
     * @param request data of the delivery
     * @return an unsaved batch without id, medicine, remaining quantity and time of receipt
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "medicine", ignore = true)
    @Mapping(target = "quantityRemaining", ignore = true)
    @Mapping(target = "receivedAt", ignore = true)
    MedicineBatch toEntity(BatchCreateRequest request);

    /**
     * Builds the response returned to the client.
     *
     * @param batch batch with its medicine loaded
     * @return the batch with the id and name of its medicine
     */
    @Mapping(target = "medicineId", source = "medicine.id")
    @Mapping(target = "medicineName", source = "medicine.name")
    BatchResponse toResponse(MedicineBatch batch);

    /**
     * Builds the stock response of a medicine.
     *
     * @param medicine         the medicine
     * @param sellableQuantity packs that can be sold
     * @param lowStock         whether the medicine needs restocking
     * @return the stock response
     */
    @Mapping(target = "medicineId", source = "medicine.id")
    @Mapping(target = "reorderLevel", source = "medicine.reorderLevel")
    StockResponse toStockResponse(Medicine medicine, long sellableQuantity, boolean lowStock);
}
