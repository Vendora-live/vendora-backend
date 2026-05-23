package com.vendora.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class DtoSseNotification {
    private String type;
    private String message;
}
