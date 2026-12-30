package com.ynshb.service;

import com.ynshb.dto.StockResponse;
import com.ynshb.exception.ResourceNotFoundException;

/**
 * Says how much of a medicine can be sold.
 */
public interface StockService {

    /**
     * Returns the sellable stock of a medicine, active or not.
     *
     * @param medicineId medicine id
     * @return the stock and whether it is low
     * @throws ResourceNotFoundException if no medicine has this id
     */
    StockResponse get(Long medicineId);
}
