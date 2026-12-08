package com.vendora.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DtoBulkImportRow {

    private int rowNumber;
    private boolean success;
    private String sku;
    private String productName;
    private String errorMessage;
}
