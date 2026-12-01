package com.tallertech.app.data.local;

import androidx.room.Embedded;
import com.tallertech.app.data.local.entity.ClientEntity;

/** Fila de la lista de clientes con su número de equipos activos (una sola consulta por bloque). */
public class ClientListItem {
    @Embedded public ClientEntity client;
    public int equipmentCount;
}
