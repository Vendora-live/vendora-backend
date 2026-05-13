package com.vendora.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DtoChatMessageResponse {
    private Long id;
    private String role;
    private String content;
    private String sqlQuery;
    private Integer queryTimeMs;
    private LocalDateTime timestamp;
}
