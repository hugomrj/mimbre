package com.app.proveedor;

import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.Page;
import io.micronaut.data.model.Pageable; // <-- NUEVO IMPORT
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.CrudRepository;

import java.util.List;
import java.util.Optional;

@JdbcRepository(dialect = Dialect.H2)
public interface ProveedorRepository extends CrudRepository<Proveedor, Long> {

    // ✅ NUEVO: Método para paginación nativa
    Page<Proveedor> findAll(Pageable pageable);

    @Query("SELECT * FROM proveedor WHERE activo = TRUE AND (LOWER(nombre) LIKE LOWER(:pattern) OR LOWER(ruc) LIKE LOWER(:pattern))")
    List<Proveedor> buscar(String pattern);

    List<Proveedor> findAllByActivoTrue();

    Page<Proveedor> findAllByActivoTrue(Pageable pageable);

    List<Proveedor> findAllByActivoFalse();

    Page<Proveedor> findAllByActivoFalse(Pageable pageable);

    Optional<Proveedor> findFirstByRuc(String ruc);

    @Query(value = "SELECT * FROM proveedor WHERE activo = TRUE AND (LOWER(nombre) LIKE LOWER(:q) OR LOWER(ruc) LIKE LOWER(:q)) ORDER BY id DESC",
            countQuery = "SELECT COUNT(*) FROM proveedor WHERE activo = TRUE AND (LOWER(nombre) LIKE LOWER(:q) OR LOWER(ruc) LIKE LOWER(:q))")
    Page<Proveedor> buscarPaginado(String q, Pageable pageable);

    @Query(value = "SELECT * FROM proveedor WHERE activo = FALSE AND (LOWER(nombre) LIKE LOWER(:q) OR LOWER(ruc) LIKE LOWER(:q)) ORDER BY id DESC",
            countQuery = "SELECT COUNT(*) FROM proveedor WHERE activo = FALSE AND (LOWER(nombre) LIKE LOWER(:q) OR LOWER(ruc) LIKE LOWER(:q))")
    Page<Proveedor> buscarPaginadoInactivos(String q, Pageable pageable);

    @Query(value = "SELECT * FROM proveedor WHERE (LOWER(nombre) LIKE LOWER(:q) OR LOWER(ruc) LIKE LOWER(:q)) ORDER BY id DESC",
            countQuery = "SELECT COUNT(*) FROM proveedor WHERE (LOWER(nombre) LIKE LOWER(:q) OR LOWER(ruc) LIKE LOWER(:q))")
    Page<Proveedor> buscarPaginadoTodos(String q, Pageable pageable);
}
