package com.tallertech.app.data.repository;

import android.content.Context;
import android.net.Uri;
import com.tallertech.app.data.local.TallerTechDatabase;
import com.tallertech.app.data.remote.session.SessionOwner;
import com.tallertech.app.data.sync.UnsyncedRecords;
import java.io.IOException;
import java.io.OutputStream;

/** Salida manual del login: exportar y luego descartar los registros sin resolver de la cuenta anterior. */
public final class UnsyncedRecordsRepository {
    private final Context context;
    private final UnsyncedRecords records;

    public UnsyncedRecordsRepository(Context context) {
        this.context = context.getApplicationContext();
        records = new UnsyncedRecords(TallerTechDatabase.getInstance(context));
    }

    /** Devuelve la copia exportada solo si el archivo se escribió y cerró sin errores. */
    public void export(Uri destination, ResultCallback<UnsyncedRecords.Snapshot> callback) {
        RepositoryExecutor.run(() -> {
            UnsyncedRecords.Snapshot snapshot;
            try (OutputStream out = context.getContentResolver().openOutputStream(destination, "wt")) {
                if (out == null) throw new IOException("No se pudo abrir el archivo");
                snapshot = records.export(out, new SessionOwner(context).get());
            }
            return snapshot;
        }, callback);
    }

    public void discard(UnsyncedRecords.Snapshot exported, ResultCallback<Integer> callback) {
        RepositoryExecutor.run(() -> records.discard(exported), callback);
    }
}
