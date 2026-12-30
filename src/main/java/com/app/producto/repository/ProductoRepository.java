package com.app.producto.repository;

import com.app.producto.model.Producto;
import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.Page;
import io.micronaut.data.model.Pageable;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.PageableRepository;

import java.util.List;
import java.util.Optional;

@JdbcRepository(dialect = Dialect.H2)
public interface ProductoRepository extends PageableRepository<Producto, Long> {

    @Query("SELECT * FROM producto WHERE activo = TRUE AND (LOWER(nombre) LIKE LOWER(:q) OR LOWER(sku) LIKE LOWER(:q) OR LOWER(codigo_barras) LIKE LOWER(:q))")
    List<Producto> buscar(String q);

    @Query("SELECT * FROM producto WHERE codigo_barras = :codigo AND activo = TRUE LIMIT 1")
    Optional<Producto> buscarActivoPorCodigoBarras(String codigo);

    List<Producto> findAllByActivoTrue();

    Page<Producto> findAllByActivoTrue(Pageable pageable);

    List<Producto> findAllByActivoFalse();

    Page<Producto> findAllByActivoFalse(Pageable pageable);

    long countByCategoria(String categoria);

    long countByCategoriaId(Long categoriaId);

    @Query(value = "SELECT * FROM producto WHERE activo = TRUE AND (LOWER(nombre) LIKE LOWER(:q) OR LOWER(sku) LIKE LOWER(:q) OR LOWER(codigo_barras) LIKE LOWER(:q) OR LOWER(categoria) LIKE LOWER(:q)) ORDER BY id DESC",
            countQuery = "SELECT COUNT(*) FROM producto WHERE activo = TRUE AND (LOWER(nombre) LIKE LOWER(:q) OR LOWER(sku) LIKE LOWER(:q) OR LOWER(codigo_barras) LIKE LOWER(:q) OR LOWER(categoria) LIKE LOWER(:q))")
    Page<Producto> buscarPaginado(String q, Pageable pageable);

    @Query(value = "SELECT * FROM producto WHERE activo = FALSE AND (LOWER(nombre) LIKE LOWER(:q) OR LOWER(sku) LIKE LOWER(:q) OR LOWER(codigo_barras) LIKE LOWER(:q) OR LOWER(categoria) LIKE LOWER(:q)) ORDER BY id DESC",
            countQuery = "SELECT COUNT(*) FROM producto WHERE activo = FALSE AND (LOWER(nombre) LIKE LOWER(:q) OR LOWER(sku) LIKE LOWER(:q) OR LOWER(codigo_barras) LIKE LOWER(:q) OR LOWER(categoria) LIKE LOWER(:q))")
    Page<Producto> buscarPaginadoInactivos(String q, Pageable pageable);

    @Query(value = "SELECT * FROM producto WHERE (LOWER(nombre) LIKE LOWER(:q) OR LOWER(sku) LIKE LOWER(:q) OR LOWER(codigo_barras) LIKE LOWER(:q) OR LOWER(categoria) LIKE LOWER(:q)) ORDER BY id DESC",
            countQuery = "SELECT COUNT(*) FROM producto WHERE (LOWER(nombre) LIKE LOWER(:q) OR LOWER(sku) LIKE LOWER(:q) OR LOWER(codigo_barras) LIKE LOWER(:q) OR LOWER(categoria) LIKE LOWER(:q))")
    Page<Producto> buscarPaginadoTodos(String q, Pageable pageable);
}
