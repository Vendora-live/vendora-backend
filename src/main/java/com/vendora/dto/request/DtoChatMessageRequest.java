package com.vendora.dto.request;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class DtoChatMessageRequest {
    private String role;
    private String content;
    private String sqlQuery;
    private Integer queryTimeMs;
    private String timestamp;
}
