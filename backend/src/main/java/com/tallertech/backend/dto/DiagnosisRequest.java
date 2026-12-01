package com.tallertech.backend.dto;

import com.tallertech.backend.service.Ids;
import jakarta.validation.constraints.*;

public record DiagnosisRequest(
        @Pattern(regexp = Ids.UUID_PATTERN) String id,
        @NotBlank @Pattern(regexp = Ids.UUID_PATTERN) String orderId,
        @Size(max = 10000) String diagnosis,
        @Size(max = 10000) String observations,
        @Size(max = 10000) String recommendations,
        @PositiveOrZero Long updatedAt,
        // null = activo; con valor = borrado lógico (tombstone). Restaurar exige administrador.
        @PositiveOrZero Long deletedAt,
        // Solo con true explícito se restaura un registro eliminado (y exige administrador).
        Boolean restore
) {}


