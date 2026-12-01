package com.tallertech.app.data.local;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.tallertech.app.data.local.dao.ClientDao;
import com.tallertech.app.data.local.dao.DiagnosisDao;
import com.tallertech.app.data.local.dao.EquipmentDao;
import com.tallertech.app.data.local.dao.RepairDao;
import com.tallertech.app.data.local.dao.ServiceOrderDao;
import com.tallertech.app.data.local.dao.UserDao;
import com.tallertech.app.data.local.entity.ClientEntity;
import com.tallertech.app.data.local.entity.DiagnosisEntity;
import com.tallertech.app.data.local.entity.EquipmentEntity;
import com.tallertech.app.data.local.entity.RepairEntity;
import com.tallertech.app.data.local.entity.ServiceOrderEntity;
import com.tallertech.app.data.local.entity.UserEntity;

@Database(
        entities = {
                ClientEntity.class,
                EquipmentEntity.class,
                ServiceOrderEntity.class,
                DiagnosisEntity.class,
                RepairEntity.class,
                UserEntity.class
        },
        version = 3,
        exportSchema = false
)
public abstract class TallerTechDatabase
        extends RoomDatabase {

    private static volatile TallerTechDatabase INSTANCE;

    public abstract ClientDao clientDao();

    public abstract EquipmentDao equipmentDao();

    public abstract ServiceOrderDao serviceOrderDao();

    public abstract DiagnosisDao diagnosisDao();

    public abstract RepairDao repairDao();

    public abstract UserDao userDao();

    /**
     * v1 → v2: borrado lógico sincronizado. Solo agrega columnas; conserva todas las filas
     * (incluidas las PENDING/ERROR). Nunca se usa una migración destructiva.
     */
    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            for (String table : new String[]{"clients", "equipment", "service_orders", "diagnoses", "repairs"}) {
                db.execSQL("ALTER TABLE " + table + " ADD COLUMN deletedAt INTEGER");
                db.execSQL("ALTER TABLE " + table + " ADD COLUMN restoreRequested INTEGER NOT NULL DEFAULT 0");
            }
        }
    };

    /**
     * v2 → v3: alinea Room con Firestore. Solo agrega columnas nulas (deletedBy y el estado del
     * usuario); conserva todas las filas y sus estados PENDING/ERROR.
     */
    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            for (String table : new String[]{"clients", "equipment", "service_orders", "diagnoses", "repairs"}) {
                db.execSQL("ALTER TABLE " + table + " ADD COLUMN deletedBy TEXT");
            }
            db.execSQL("ALTER TABLE users ADD COLUMN status TEXT");
        }
    };

    public static TallerTechDatabase getInstance(
            Context context) {

        if (INSTANCE == null) {

            synchronized (TallerTechDatabase.class) {

                if (INSTANCE == null) {

                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    TallerTechDatabase.class,
                                    "tallertech_database"
                            )
                            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                            .build();
                }
            }
        }

        return INSTANCE;
    }
}