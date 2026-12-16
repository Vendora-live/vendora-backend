package com.vendora.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class DtoSseNotification {
    private String type;
    private String message;
}
