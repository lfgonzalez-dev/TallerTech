-- Reversión de V2 — SOLO si V2 se aplicó y hay que volver atrás ANTES de usar las funciones nuevas.
-- ATENCIÓN: elimina lápidas, estados de cuenta y códigos de recuperación. Hacer respaldo antes.
-- Con lápidas ya sincronizadas, revertir haría reaparecer registros eliminados en los clientes.
DROP INDEX idx_clients_server_updated_at ON clients;
DROP INDEX idx_equipment_server_updated_at ON equipment;
DROP INDEX idx_service_orders_server_updated_at ON service_orders;
DROP INDEX idx_diagnoses_server_updated_at ON diagnoses;
DROP INDEX idx_repairs_server_updated_at ON repairs;
ALTER TABLE clients DROP COLUMN deleted_at, DROP COLUMN deleted_by, DROP COLUMN server_updated_at;
ALTER TABLE equipment DROP COLUMN deleted_at, DROP COLUMN deleted_by, DROP COLUMN server_updated_at;
ALTER TABLE service_orders DROP COLUMN deleted_at, DROP COLUMN deleted_by, DROP COLUMN server_updated_at;
ALTER TABLE diagnoses DROP COLUMN deleted_at, DROP COLUMN deleted_by, DROP COLUMN server_updated_at;
ALTER TABLE repairs DROP COLUMN deleted_at, DROP COLUMN deleted_by, DROP COLUMN server_updated_at;
ALTER TABLE users DROP COLUMN status, DROP COLUMN token_version, DROP COLUMN reset_requested_at,
    DROP COLUMN reset_code_hash, DROP COLUMN reset_expires_at, DROP COLUMN reset_attempts;
