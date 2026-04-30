package com.vendora.dto.response;

import com.vendora.dto.BaseDto;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class DtoChatHistory extends BaseDto {
    private String title;
    private String initialQuery;
    private Long userId;
}
