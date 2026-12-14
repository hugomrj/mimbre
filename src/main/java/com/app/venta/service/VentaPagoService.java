package com.app.venta.service;

import com.app.exception.BusinessException;
import com.app.forma_pago.dto.FormaPagoDto;
import com.app.forma_pago.service.FormaPagoService;
import com.app.utils.FormatoNumero;
import com.app.venta.dto.VentaPagoDto;
import com.app.venta.model.VentaPago;
import com.app.venta.repository.VentaPagoRepository;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Singleton
public class VentaPagoService {

    private final VentaPagoRepository ventaPagoRepository;
    private final FormaPagoService formaPagoService;

    public VentaPagoService(VentaPagoRepository ventaPagoRepository,
                            FormaPagoService formaPagoService) {
        this.ventaPagoRepository = ventaPagoRepository;
        this.formaPagoService = formaPagoService;
    }

    public List<VentaPagoDto> findByVenta(Long ventaId) {
        if (ventaId == null) {
            return List.of();
        }
        Map<Long, FormaPagoDto> formas = new HashMap<>();
        for (FormaPagoDto forma : formaPagoService.findAll()) {
            formas.put(forma.getId(), forma);
        }
        List<VentaPagoDto> resultado = new ArrayList<>();
        for (VentaPago pago : ventaPagoRepository.findByVentaIdOrderByIdAsc(ventaId)) {
            VentaPagoDto dto = new VentaPagoDto();
            dto.setId(pago.getId());
            dto.setVentaId(pago.getVentaId());
            dto.setFormaPagoId(pago.getFormaPagoId());
            dto.setMonto(pago.getMonto());
            dto.setMontoRecibido(pago.getMontoRecibido());
            dto.setReferencia(pago.getReferencia());
            FormaPagoDto forma = formas.get(pago.getFormaPagoId());
            if (forma != null) {
                dto.setFormaPagoNombre(forma.getNombre());
                dto.setFormaPagoCodigo(forma.getCodigo());
                dto.setEsEfectivo(forma.isEsEfectivo());
            }
            resultado.add(dto);
        }
        return resultado;
    }

    @Transactional
    public void registrarPagos(Long ventaId,
                               List<VentaPagoDto> pagos,
                               BigDecimal total,
                               String condicion) {
        List<VentaPagoDto> lista = pagos == null ? List.of() : pagos;

        if ("Crédito".equalsIgnoreCase(condicion)) {
            if (!lista.isEmpty()) {
                throw new BusinessException("Las ventas a crédito no registran pagos en esta versión.");
            }
            return;
        }

        if (total == null || total.signum() <= 0) {
            if (!lista.isEmpty()) {
                throw new BusinessException("No se pueden registrar pagos para una venta sin monto.");
            }
            return;
        }

        if (lista.isEmpty()) {
            throw new BusinessException("La venta de contado debe tener al menos un pago.");
        }

        BigDecimal suma = BigDecimal.ZERO;
        List<VentaPago> paraGuardar = new ArrayList<>();

        for (VentaPagoDto pago : lista) {
            if (pago == null || pago.getFormaPagoId() == null) {
                throw new BusinessException("Cada pago debe indicar una forma de pago.");
            }
            FormaPagoDto forma = formaPagoService.findActiva(pago.getFormaPagoId())
                    .orElseThrow(() -> new BusinessException("La forma de pago seleccionada no existe o está inactiva."));
            if (pago.getMonto() == null || pago.getMonto().signum() <= 0) {
                throw new BusinessException("El monto del pago debe ser mayor a cero.");
            }

            BigDecimal montoRecibido = null;
            if (forma.isEsEfectivo()) {
                if (pago.getMontoRecibido() == null) {
                    throw new BusinessException("El pago en efectivo requiere indicar el efectivo recibido.");
                }
                if (pago.getMontoRecibido().compareTo(pago.getMonto()) < 0) {
                    throw new BusinessException("El efectivo recibido no puede ser menor al monto del pago.");
                }
                montoRecibido = pago.getMontoRecibido();
            } else if (pago.getMontoRecibido() != null) {
                throw new BusinessException("Solo el pago en efectivo admite monto recibido.");
            }

            String referencia = pago.getReferencia() == null ? null : pago.getReferencia().trim();
            if (referencia != null && referencia.isEmpty()) {
                referencia = null;
            }
            if (referencia != null && referencia.length() > 255) {
                throw new BusinessException("La referencia no puede superar los 255 caracteres.");
            }

            VentaPago entidad = new VentaPago();
            entidad.setVentaId(ventaId);
            entidad.setFormaPagoId(forma.getId());
            entidad.setMonto(pago.getMonto());
            entidad.setMontoRecibido(montoRecibido);
            entidad.setReferencia(referencia);
            paraGuardar.add(entidad);
            suma = suma.add(pago.getMonto());
        }

        if (suma.compareTo(total) != 0) {
            throw new BusinessException("Los pagos no coinciden con el total de la venta. Total: "
                    + FormatoNumero.miles(total) + ", pagado: " + FormatoNumero.miles(suma) + ".");
        }

        for (VentaPago pago : paraGuardar) {
            ventaPagoRepository.save(pago);
        }
    }
}
