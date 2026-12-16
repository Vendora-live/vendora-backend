package com.vendora.insight.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class DtoChatHistoryRequest {
    private String title;
    private String initialQuery;
}
