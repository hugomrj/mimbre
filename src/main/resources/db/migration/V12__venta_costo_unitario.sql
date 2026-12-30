-- V12: guardar el costo del producto al momento de la venta. Antes la ganancia
-- historica se calculaba con el costo actual y cambiaba si el producto se editaba.

ALTER TABLE venta_detalle ADD COLUMN IF NOT EXISTS costo_unitario DECIMAL(19, 2);

-- Mejor esfuerzo para ventas viejas: se congela el costo actual disponible.
-- Las ventas nuevas guardan el costo real del momento de la venta.
UPDATE venta_detalle
SET costo_unitario = (
    SELECT p.costo_actual
    FROM producto p
    WHERE p.id = venta_detalle.producto_id
)
WHERE costo_unitario IS NULL;
