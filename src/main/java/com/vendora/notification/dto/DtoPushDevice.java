package com.vendora.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DtoPushDevice(@NotBlank @Size(max = 200) String installationId,
                            @NotNull @Pattern(regexp = "tr|en") String language) {}
