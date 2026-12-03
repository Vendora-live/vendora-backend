package com.vendora.dto.response;

import lombok.Data;

import java.util.List;

@Data
public class DtoBulkImportResponse {

    private int totalRows;
    private int successCount;
    private int failCount;
    private List<DtoBulkImportRow> rows;
}
