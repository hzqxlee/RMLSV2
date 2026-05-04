package com.rms.instrument.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
public class ImportResult {
    private int totalRows;
    private int successCount;
    private int errorCount;
    private List<RowError> errors;

    @Data
    @AllArgsConstructor
    public static class RowError {
        private int rowNumber;
        private String message;
    }
}
