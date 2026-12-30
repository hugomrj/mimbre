package com.app.proveedor;

import com.app.exception.BusinessException;
import io.micronaut.data.model.Page;
import io.micronaut.data.model.Pageable;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Singleton
public class ProveedorService {

    private final ProveedorRepository proveedorRepository;

    public ProveedorService(ProveedorRepository proveedorRepository) {
        this.proveedorRepository = proveedorRepository;
    }

    // ✅ NUEVO MÉTODO: Paginación nativa igual que en Cliente y Producto
    public Page<ProveedorDto> findPage(int page, int size) {
        return findPage(page, size, null);
    }

    public Page<ProveedorDto> findPage(int page, int size, String q) {
        return findPage(page, size, q, false);
    }

    public Page<ProveedorDto> findPage(int page, int size, String q, boolean inactivos) {
        return findPage(page, size, q, inactivos, false);
    }

    public Page<ProveedorDto> findPage(int page, int size, String q, boolean inactivos, boolean todos) {
        Pageable pageable = Pageable.from(page, size);
        boolean sinFiltro = q == null || q.trim().isEmpty();
        String patron = sinFiltro ? null : "%" + q.trim() + "%";
        Page<Proveedor> entityPage;
        if (todos) {
            entityPage = sinFiltro
                    ? proveedorRepository.findAll(pageable)
                    : proveedorRepository.buscarPaginadoTodos(patron, pageable);
        } else if (inactivos) {
            entityPage = sinFiltro
                    ? proveedorRepository.findAllByActivoFalse(pageable)
                    : proveedorRepository.buscarPaginadoInactivos(patron, pageable);
        } else {
            entityPage = sinFiltro
                    ? proveedorRepository.findAllByActivoTrue(pageable)
                    : proveedorRepository.buscarPaginado(patron, pageable);
        }
        return entityPage.map(this::mapToDto);
    }

    public List<ProveedorDto> findAll() {
        return StreamSupport.stream(proveedorRepository.findAllByActivoTrue().spliterator(), false)
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    public List<ProveedorDto> buscar(String query) {
        if (query == null || query.trim().isEmpty()) {
            return findAll().stream().limit(10).collect(Collectors.toList());
        }
        String pattern = "%" + query.trim() + "%";
        return proveedorRepository.buscar(pattern).stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    public Optional<ProveedorDto> findById(Long id) {
        return proveedorRepository.findById(id).map(this::mapToDto);
    }

    @Transactional
    public ProveedorDto save(ProveedorDto dto) {
        Proveedor proveedor = mapToEntity(dto);
        validarRucUnico(proveedor.getRuc(), null);
        Proveedor saved = proveedorRepository.save(proveedor);
        return mapToDto(saved);
    }

    @Transactional
    public Optional<ProveedorDto> update(Long id, ProveedorDto dto) {
        if (!proveedorRepository.existsById(id)) {
            return Optional.empty();
        }
        Proveedor proveedor = mapToEntity(dto);
        proveedor.setId(id);
        validarRucUnico(proveedor.getRuc(), id);
        proveedorRepository.findById(id).ifPresent(actual -> {
            if (dto.getActivo() == null) {
                proveedor.setActivo(actual.isActivo());
            }
        });
        Proveedor updated = proveedorRepository.update(proveedor);
        return Optional.of(mapToDto(updated));
    }

    @Transactional
    public boolean delete(Long id) {
        return proveedorRepository.findById(id).map(proveedor -> {
            proveedor.setActivo(false);
            proveedorRepository.update(proveedor);
            return true;
        }).orElse(false);
    }

    private void validarRucUnico(String ruc, Long id) {
        if (ruc == null || ruc.isBlank()) {
            return;
        }
        proveedorRepository.findFirstByRuc(ruc).ifPresent(existente -> {
            if (id == null || !existente.getId().equals(id)) {
                throw new BusinessException("Ya existe un proveedor con el RUC " + ruc + ".");
            }
        });
    }

    private ProveedorDto mapToDto(Proveedor proveedor) {
        ProveedorDto dto = new ProveedorDto();
        dto.setId(proveedor.getId());
        dto.setNombre(proveedor.getNombre());
        dto.setRuc(proveedor.getRuc());
        dto.setTelefono(proveedor.getTelefono());
        dto.setEmail(proveedor.getEmail());
        dto.setDireccion(proveedor.getDireccion());
        dto.setActivo(proveedor.isActivo());
        return dto;
    }

    private String normalizar(String valor) {
        return valor == null || valor.trim().isEmpty() ? null : valor.trim();
    }

    private Proveedor mapToEntity(ProveedorDto dto) {
        Proveedor proveedor = new Proveedor();
        proveedor.setId(dto.getId());
        proveedor.setNombre(normalizarNombre(dto.getNombre()));
        proveedor.setRuc(normalizarRuc(dto.getRuc()));
        proveedor.setEmail(normalizar(dto.getEmail()));
        proveedor.setTelefono(dto.getTelefono());
        proveedor.setDireccion(dto.getDireccion());
        if (dto.getActivo() != null) {
            proveedor.setActivo(dto.getActivo());
        }
        return proveedor;
    }

    private String normalizarNombre(String nombre) {
        if (nombre == null || nombre.trim().isEmpty()) {
            throw new BusinessException("El nombre del proveedor es obligatorio.");
        }
        return nombre.trim();
    }

    private String normalizarRuc(String ruc) {
        if (ruc == null || ruc.trim().isEmpty()) {
            throw new BusinessException("El RUC del proveedor es obligatorio.");
        }
        return ruc.trim();
    }
}
