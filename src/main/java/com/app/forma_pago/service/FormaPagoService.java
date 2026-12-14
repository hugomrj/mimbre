package com.app.forma_pago.service;

import com.app.forma_pago.dto.FormaPagoDto;
import com.app.forma_pago.model.FormaPago;
import com.app.forma_pago.repository.FormaPagoRepository;
import jakarta.inject.Singleton;

import java.util.List;
import java.util.Optional;

@Singleton
public class FormaPagoService {

    private final FormaPagoRepository formaPagoRepository;

    public FormaPagoService(FormaPagoRepository formaPagoRepository) {
        this.formaPagoRepository = formaPagoRepository;
    }

    public List<FormaPagoDto> findAllActivas() {
        return formaPagoRepository.findAllActivas().stream().map(this::mapToDto).toList();
    }

    public List<FormaPagoDto> findAll() {
        return formaPagoRepository.findAllOrdenadas().stream().map(this::mapToDto).toList();
    }

    public Optional<FormaPagoDto> findActiva(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return formaPagoRepository.findById(id)
                .filter(FormaPago::isActivo)
                .map(this::mapToDto);
    }

    private FormaPagoDto mapToDto(FormaPago formaPago) {
        FormaPagoDto dto = new FormaPagoDto();
        dto.setId(formaPago.getId());
        dto.setCodigo(formaPago.getCodigo());
        dto.setNombre(formaPago.getNombre());
        dto.setEsEfectivo(formaPago.isEsEfectivo());
        return dto;
    }
}
