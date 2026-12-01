package com.tallertech.backend.dto;

import com.tallertech.backend.entity.Equipment;

public record EquipmentResponse(String id, String clientId, String type, String brand, String model, String serial, String description, long updatedAt, Long deletedAt, String deletedBy, long serverUpdatedAt) {
    public static EquipmentResponse from(Equipment entity) {
        return new EquipmentResponse(entity.getId(), entity.getClientId(), entity.getType(), entity.getBrand(), entity.getModel(), entity.getSerial(), entity.getDescription(), entity.getUpdatedAt(),
                entity.getDeletedAt(), entity.getDeletedBy(), entity.getServerUpdatedAt());
    }
}

