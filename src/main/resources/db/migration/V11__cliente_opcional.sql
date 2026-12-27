-- V11: solo nombre y RUC/documento son obligatorios en cliente. La tabla vieja
-- se habia creado con telefono, email y direccion NOT NULL; se alinean con el
-- modelo y el formulario actual.

ALTER TABLE cliente ALTER COLUMN telefono SET NULL;
ALTER TABLE cliente ALTER COLUMN email SET NULL;
ALTER TABLE cliente ALTER COLUMN direccion SET NULL;

UPDATE cliente SET telefono = NULL WHERE telefono IS NOT NULL AND TRIM(telefono) = '';
UPDATE cliente SET email = NULL WHERE email IS NOT NULL AND TRIM(email) = '';
UPDATE cliente SET direccion = NULL WHERE direccion IS NOT NULL AND TRIM(direccion) = '';
