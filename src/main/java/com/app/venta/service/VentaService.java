package com.app.venta.service;

import com.app.cliente.model.Cliente;
import com.app.cliente.repository.ClienteRepository;
import com.app.exception.BusinessException;
import com.app.exception.ResourceNotFoundException;
import com.app.exception.StockInsuficienteException;
import com.app.movimiento_stock.service.MovimientoStockService;
import com.app.secuencia.service.SecuenciaComprobanteService;
import com.app.producto.model.Producto;
import com.app.producto.repository.ProductoRepository;
import com.app.venta.model.VentaDetalle;
import com.app.venta.repository.VentaDetalleRepository;
import com.app.venta.repository.VentaRepository;
import com.app.venta.dto.VentaDetalleDto;
import com.app.venta.dto.VentaDto;
import com.app.venta.model.Venta;
import com.app.utils.CondicionComprobante;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Singleton
public class VentaService {

    private final VentaRepository ventaRepository;
    private final VentaDetalleRepository ventaDetalleRepository;
    private final ProductoRepository productoRepository;
    private final ClienteRepository clienteRepository;
    private final MovimientoStockService movimientoStockService;
    private final SecuenciaComprobanteService secuenciaComprobanteService;
    private final VentaPagoService ventaPagoService;

    public VentaService(VentaRepository ventaRepository,
                        VentaDetalleRepository ventaDetalleRepository,
                        ProductoRepository productoRepository,
                        ClienteRepository clienteRepository,
                        MovimientoStockService movimientoStockService,
                        SecuenciaComprobanteService secuenciaComprobanteService,
                        VentaPagoService ventaPagoService) {
        this.ventaRepository = ventaRepository;
        this.ventaDetalleRepository = ventaDetalleRepository;
        this.productoRepository = productoRepository;
        this.clienteRepository = clienteRepository;
        this.movimientoStockService = movimientoStockService;
        this.secuenciaComprobanteService = secuenciaComprobanteService;
        this.ventaPagoService = ventaPagoService;
    }

    public List<VentaDto> findAll() {
        return StreamSupport.stream(ventaRepository.findAllOrderByIdDesc().spliterator(), false)
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    public List<VentaDto> findAllConDetalles() {
        List<VentaDto> ventas = findAll();
        Map<Long, List<VentaDetalleDto>> detallesPorVenta = StreamSupport
                .stream(ventaDetalleRepository.findAll().spliterator(), false)
                .filter(detalle -> detalle.getVentaId() != null)
                .collect(Collectors.groupingBy(
                        VentaDetalle::getVentaId,
                        Collectors.mapping(this::mapDetalleToDto, Collectors.toList())));
        ventas.forEach(venta -> venta.setDetalles(detallesPorVenta.getOrDefault(venta.getId(), List.of())));
        return ventas;
    }

    public Optional<VentaDto> findById(Long id) {
        return ventaRepository.findById(id).map(venta -> {
            VentaDto dto = mapToDto(venta);
            List<VentaDetalleDto> detalles = ventaDetalleRepository.findByVentaId(venta.getId())
                    .stream()
                    .map(this::mapDetalleToDto)
                    .collect(Collectors.toList());
            dto.setDetalles(detalles);
            dto.setPagos(ventaPagoService.findByVenta(venta.getId()));
            return dto;
        });
    }

    @Transactional
    public VentaDto registrarVenta(VentaDto dto) {
        if (dto == null || dto.getDetalles() == null || dto.getDetalles().isEmpty()) {
            throw new BusinessException("La venta debe contener al menos un producto.");
        }

        String condicion = CondicionComprobante.normalizar(dto.getCondicion());

        // Validar productos, cantidades y stock agregado antes de realizar cambios.
        Map<Long, Integer> cantidadesPorProducto = new LinkedHashMap<>();
        for (VentaDetalleDto dDto : dto.getDetalles()) {
            if (dDto == null || dDto.getProductoId() == null) {
                throw new BusinessException("Cada línea de la venta debe tener un producto válido.");
            }
            if (dDto.getCantidad() == null || dDto.getCantidad() <= 0) {
                throw new BusinessException("La cantidad de cada producto debe ser mayor a cero.");
            }
            cantidadesPorProducto.merge(dDto.getProductoId(), dDto.getCantidad(), Integer::sum);
        }
        for (Map.Entry<Long, Integer> entrada : cantidadesPorProducto.entrySet()) {
            Producto prod = productoRepository.findById(entrada.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado (ID: " + entrada.getKey() + ")"));
            if (!prod.isActivo()) {
                throw new BusinessException("El producto '" + prod.getNombre() + "' esta inactivo y no se puede vender.");
            }
            if (prod.getStock() < entrada.getValue()) {
                throw new StockInsuficienteException("Stock insuficiente para '" + prod.getNombre() + "'. Stock disponible: "
                        + prod.getStock() + ", solicitado: " + entrada.getValue());
            }
        }

        Venta venta = new Venta();
        
        // Número de factura autogenerado
        if (dto.getNumeroFactura() == null || dto.getNumeroFactura().trim().isEmpty()) {
            venta.setNumeroFactura(secuenciaComprobanteService.siguiente("VENTA"));
        } else {
            String numero = dto.getNumeroFactura().trim();
            secuenciaComprobanteService.registrarNumeroManual("VENTA", numero);
            venta.setNumeroFactura(numero);
        }

        // Cliente
        if (dto.getClienteId() != null) {
            Cliente cli = clienteRepository.findById(dto.getClienteId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Cliente no encontrado (ID: " + dto.getClienteId() + ")"));
            if (!cli.isActivo()) {
                throw new BusinessException("El cliente '" + cli.getNombre() + "' esta inactivo.");
            }
            venta.setClienteId(cli.getId());
            venta.setClienteNombre(cli.getNombre());
        } else {
            venta.setClienteId(null);
            venta.setClienteNombre(dto.getClienteNombre() != null && !dto.getClienteNombre().trim().isEmpty()
                    ? dto.getClienteNombre().trim() : "Cliente Ocasional");
        }

        venta.setFecha(dto.getFecha() != null ? dto.getFecha() : LocalDateTime.now());
        venta.setCondicion(condicion);
        venta.setEstado("COMPLETADA");

        BigDecimal total = BigDecimal.ZERO;
        venta.setMontoTotal(total);

        // Guardar venta inicial para obtener ID
        Venta savedVenta = ventaRepository.save(venta);

        // Procesar detalles y descontar stock
        for (VentaDetalleDto dDto : dto.getDetalles()) {
            Producto prod = productoRepository.findById(dDto.getProductoId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Producto no encontrado (ID: " + dDto.getProductoId() + ")"));
            VentaDetalle detalle = new VentaDetalle();
            detalle.setVentaId(savedVenta.getId());
            detalle.setProductoId(prod.getId());
            detalle.setProductoNombre(prod.getNombre());

            BigDecimal precioUnitario = dDto.getPrecioUnitario() != null
                    ? dDto.getPrecioUnitario()
                    : prod.getPrecioVenta();
            if (precioUnitario == null || precioUnitario.signum() < 0) {
                throw new BusinessException("El precio de venta no puede ser negativo.");
            }
            detalle.setPrecioUnitario(precioUnitario);
            detalle.setCostoUnitario(prod.getCostoActual() != null
                    ? prod.getCostoActual() : BigDecimal.ZERO);

            // Descontar stock
            int cantidad = dDto.getCantidad();
            detalle.setCantidad(cantidad);
            movimientoStockService.registrar(prod, -cantidad, "VENTA", "VENTA",
                    savedVenta.getId(), "Venta " + savedVenta.getNumeroFactura(), prod.getCostoActual());

            BigDecimal subtotal = detalle.getPrecioUnitario().multiply(BigDecimal.valueOf(detalle.getCantidad()));
            detalle.setSubtotal(subtotal);
            total = total.add(subtotal);

            ventaDetalleRepository.save(detalle);
        }

        savedVenta.setMontoTotal(total);
        savedVenta = ventaRepository.update(savedVenta);

        ventaPagoService.registrarPagos(savedVenta.getId(), dto.getPagos(), total, condicion);

        return findById(savedVenta.getId()).orElse(mapToDto(savedVenta));
    }

    @Transactional
    public boolean anular(Long id) {
        Optional<Venta> ventaOpt = ventaRepository.findById(id);
        if (ventaOpt.isPresent() && !"ANULADA".equals(ventaOpt.get().getEstado())) {
            Venta venta = ventaOpt.get();
            venta.setEstado("ANULADA");
            venta.setFechaAnulacion(LocalDateTime.now());
            ventaRepository.update(venta);

            // Reponer stock
            List<VentaDetalle> detalles = ventaDetalleRepository.findByVentaId(venta.getId());
            for (VentaDetalle d : detalles) {
                if (d.getProductoId() != null) {
                    productoRepository.findById(d.getProductoId()).ifPresent(prod ->
                        movimientoStockService.registrar(prod, d.getCantidad(), "ANULACION_VENTA",
                                "ANULACION_VENTA", venta.getId(),
                                "Anulación venta " + venta.getNumeroFactura(), prod.getCostoActual()));
                }
            }
            return true;
        }
        return false;
    }

    private VentaDto mapToDto(Venta venta) {
        VentaDto dto = new VentaDto();
        dto.setId(venta.getId());
        dto.setNumeroFactura(venta.getNumeroFactura());
        dto.setClienteId(venta.getClienteId());
        dto.setClienteNombre(venta.getClienteNombre());
        dto.setFecha(venta.getFecha());
        dto.setCondicion(venta.getCondicion());
        dto.setMontoTotal(venta.getMontoTotal());
        dto.setEstado(venta.getEstado() != null && !venta.getEstado().trim().isEmpty() ? venta.getEstado() : "COMPLETADA");
        dto.setFechaAnulacion(venta.getFechaAnulacion());
        return dto;
    }

    private VentaDetalleDto mapDetalleToDto(VentaDetalle detalle) {
        VentaDetalleDto dto = new VentaDetalleDto();
        dto.setId(detalle.getId());
        dto.setVentaId(detalle.getVentaId());
        dto.setProductoId(detalle.getProductoId());
        dto.setProductoNombre(detalle.getProductoNombre());
        dto.setCantidad(detalle.getCantidad());
        dto.setPrecioUnitario(detalle.getPrecioUnitario());
        dto.setSubtotal(detalle.getSubtotal());
        dto.setCostoUnitario(detalle.getCostoUnitario());
        return dto;
    }
}
