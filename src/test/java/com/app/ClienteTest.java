package com.app;

import com.app.cliente.dto.ClienteDto;
import com.app.cliente.service.ClienteService;
import com.app.exception.BusinessException;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MicronautTest(propertySources = "classpath:application-test.properties")
class ClienteTest {

    @Inject
    Validator validator;

    @Inject
    ClienteService clienteService;

    @Test
    void soloNombreYRucSonObligatorios() {
        ClienteDto dto = new ClienteDto();
        dto.setNombre("Cliente mínimo");
        dto.setRucDocumento("RUC-" + System.nanoTime());
        dto.setTelefono("");
        dto.setEmail("");
        dto.setDireccion("");

        assertTrue(validator.validate(dto).isEmpty());

        ClienteDto guardado = clienteService.save(dto);
        assertNotNull(guardado.getId());
        assertNull(guardado.getTelefono());
        assertNull(guardado.getEmail());
        assertNull(guardado.getDireccion());
    }

    @Test
    void nombreYRucVaciosYEmailInvalidoSonRechazados() {
        ClienteDto sinDatos = new ClienteDto();
        assertFalse(validator.validate(sinDatos).isEmpty());
        assertThrows(BusinessException.class, () -> clienteService.save(sinDatos));

        ClienteDto invalido = new ClienteDto();
        invalido.setNombre("Cliente con email inválido");
        invalido.setRucDocumento("RUC-" + System.nanoTime());
        invalido.setEmail("abc");

        assertFalse(validator.validate(invalido).isEmpty());
    }

    @Test
    void desactivaYReactivaClienteYLoListaEntreInactivos() {
        String ruc = "RUC-ESTADO-" + System.nanoTime();
        ClienteDto dto = new ClienteDto();
        dto.setNombre("Cliente con estado");
        dto.setRucDocumento(ruc);
        ClienteDto guardado = clienteService.save(dto);

        ClienteDto cambio = new ClienteDto();
        cambio.setNombre("Cliente con estado");
        cambio.setRucDocumento(ruc);
        cambio.setActivo(false);

        ClienteDto desactivado = clienteService.update(guardado.getId(), cambio).orElseThrow();
        assertFalse(desactivado.getActivo());
        assertFalse(clienteService.findPage(0, 50, ruc, false).getContent().stream()
                .anyMatch(c -> c.getId().equals(guardado.getId())));
        assertTrue(clienteService.findPage(0, 50, ruc, true).getContent().stream()
                .anyMatch(c -> c.getId().equals(guardado.getId())));
        assertTrue(clienteService.findPage(0, 50, ruc, false, true).getContent().stream()
                .anyMatch(c -> c.getId().equals(guardado.getId())));

        cambio.setActivo(true);
        ClienteDto reactivado = clienteService.update(guardado.getId(), cambio).orElseThrow();
        assertTrue(reactivado.getActivo());
        assertTrue(clienteService.findPage(0, 50, ruc, false).getContent().stream()
                .anyMatch(c -> c.getId().equals(guardado.getId())));
    }
}
