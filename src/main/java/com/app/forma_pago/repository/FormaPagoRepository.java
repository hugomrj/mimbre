package com.app.forma_pago.repository;

import com.app.forma_pago.model.FormaPago;
import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.CrudRepository;

import java.util.List;

@JdbcRepository(dialect = Dialect.H2)
public interface FormaPagoRepository extends CrudRepository<FormaPago, Long> {

    @Query("SELECT * FROM forma_pago WHERE activo = TRUE ORDER BY id")
    List<FormaPago> findAllActivas();

    @Query("SELECT * FROM forma_pago ORDER BY id")
    List<FormaPago> findAllOrdenadas();
}
