-- TallerTech V2 — PARA REVISIÓN. No se aplica automáticamente (no hay Flyway/Liquibase).
-- Antes de aplicarla:
--   1. mysqldump --single-transaction --routines tallertech > respaldo_previo_v2.sql
--   2. Probar primero en una copia de la base.
--   3. Aplicar en una ventana de mantenimiento y arrancar el backend con JPA_DDL_AUTO=validate.
-- Todos los cambios son aditivos: no se borra ni se reescribe ningún dato existente.

-- Usuarios: estado de aprobación, revocación de tokens y recuperación de contraseña.
-- Las cuentas existentes quedan ACTIVE para no bloquear a nadie.
ALTER TABLE users
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN token_version INT NOT NULL DEFAULT 0,
    ADD COLUMN reset_requested_at BIGINT NULL,
    ADD COLUMN reset_code_hash VARCHAR(60) NULL,
    ADD COLUMN reset_expires_at BIGINT NULL,
    ADD COLUMN reset_attempts INT NOT NULL DEFAULT 0;

-- Borrado lógico (lápidas) y marca de tiempo del servidor para la sincronización incremental.
-- server_updated_at se inicializa con updated_at para que la primera descarga incremental sea coherente.
ALTER TABLE clients
    ADD COLUMN deleted_at BIGINT NULL,
    ADD COLUMN deleted_by VARCHAR(36) NULL,
    ADD COLUMN server_updated_at BIGINT NOT NULL DEFAULT 0;
UPDATE clients SET server_updated_at = updated_at;
CREATE INDEX idx_clients_server_updated_at ON clients (server_updated_at);

ALTER TABLE equipment
    ADD COLUMN deleted_at BIGINT NULL,
    ADD COLUMN deleted_by VARCHAR(36) NULL,
    ADD COLUMN server_updated_at BIGINT NOT NULL DEFAULT 0;
UPDATE equipment SET server_updated_at = updated_at;
CREATE INDEX idx_equipment_server_updated_at ON equipment (server_updated_at);

ALTER TABLE service_orders
    ADD COLUMN deleted_at BIGINT NULL,
    ADD COLUMN deleted_by VARCHAR(36) NULL,
    ADD COLUMN server_updated_at BIGINT NOT NULL DEFAULT 0;
UPDATE service_orders SET server_updated_at = updated_at;
CREATE INDEX idx_service_orders_server_updated_at ON service_orders (server_updated_at);

ALTER TABLE diagnoses
    ADD COLUMN deleted_at BIGINT NULL,
    ADD COLUMN deleted_by VARCHAR(36) NULL,
    ADD COLUMN server_updated_at BIGINT NOT NULL DEFAULT 0;
UPDATE diagnoses SET server_updated_at = updated_at;
CREATE INDEX idx_diagnoses_server_updated_at ON diagnoses (server_updated_at);

ALTER TABLE repairs
    ADD COLUMN deleted_at BIGINT NULL,
    ADD COLUMN deleted_by VARCHAR(36) NULL,
    ADD COLUMN server_updated_at BIGINT NOT NULL DEFAULT 0;
UPDATE repairs SET server_updated_at = updated_at;
CREATE INDEX idx_repairs_server_updated_at ON repairs (server_updated_at);

-- Las restricciones únicas existentes (email, serial, code, order_id) se mantienen:
-- un registro eliminado conserva su valor para preservar el historial; para reutilizarlo
-- un administrador debe restaurar el registro original.
