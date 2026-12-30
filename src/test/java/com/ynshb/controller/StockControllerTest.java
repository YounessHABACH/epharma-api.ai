package com.ynshb.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ynshb.dto.StockResponse;
import com.ynshb.exception.ResourceNotFoundException;
import com.ynshb.service.StockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * HTTP contract of the sellable stock.
 */
@WebMvcTest(StockController.class)
class StockControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private StockService stockService;

    @Test
    void should_return200WithStock_when_medicineExists() throws Exception {
        // Arrange
        when(stockService.get(5L)).thenReturn(new StockResponse(5L, 4294967294L, 30, false));

        // Act
        ResultActions result = mockMvc.perform(get("/api/v1/medicines/5/stock"));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.medicineId").value(5))
                .andExpect(jsonPath("$.sellableQuantity").value(4294967294L))
                .andExpect(jsonPath("$.reorderLevel").value(30))
                .andExpect(jsonPath("$.lowStock").value(false));
    }

    @Test
    void should_return404_when_medicineDoesNotExist() throws Exception {
        // Arrange
        when(stockService.get(999999L)).thenThrow(new ResourceNotFoundException("Medicine 999999 not found"));

        // Act
        ResultActions result = mockMvc.perform(get("/api/v1/medicines/999999/stock"));

        // Assert
        result.andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void should_return400_when_idIsNotNumeric() throws Exception {
        // Arrange
        var request = get("/api/v1/medicines/abc/stock");

        // Act
        ResultActions result = mockMvc.perform(request);

        // Assert
        result.andExpect(status().isBadRequest());
        verifyNoInteractions(stockService);
    }
}
