package com.app.secuencia.service;

import com.app.exception.BusinessException;
import com.app.secuencia.model.SecuenciaComprobante;
import com.app.secuencia.repository.SecuenciaComprobanteRepository;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;

/**
 * Genera el siguiente numero de comprobante de forma atomica. La fila se bloquea
 * con FOR UPDATE y el incremento ocurre en la misma transaccion del documento.
 */
@Singleton
public class SecuenciaComprobanteService {

    private final SecuenciaComprobanteRepository secuenciaRepository;

    public SecuenciaComprobanteService(SecuenciaComprobanteRepository secuenciaRepository) {
        this.secuenciaRepository = secuenciaRepository;
    }

    @Transactional
    public synchronized String siguiente(String tipo) {
        SecuenciaComprobante secuencia = secuenciaRepository.findByTipoForUpdate(tipo)
                .orElseThrow(() -> new BusinessException("No hay una secuencia configurada para " + tipo + "."));

        long numero = (secuencia.getUltimoNumero() != null ? secuencia.getUltimoNumero() : 0L) + 1L;
        secuencia.setUltimoNumero(numero);
        secuenciaRepository.update(secuencia);

        int longitud = secuencia.getLongitud() != null ? secuencia.getLongitud() : 7;
        return secuencia.getPrefijo() + String.format("%0" + longitud + "d", numero);
    }

    /**
     * Acepta un numero manual solo si respeta el formato de la secuencia y
     * adelanta el contador lo necesario para que los proximos automaticos no
     * choquen con el. Corre en la transaccion del documento.
     */
    @Transactional
    public synchronized void registrarNumeroManual(String tipo, String numeroFactura) {
        SecuenciaComprobante secuencia = secuenciaRepository.findByTipoForUpdate(tipo)
                .orElseThrow(() -> new BusinessException("No hay una secuencia configurada para " + tipo + "."));

        String prefijo = secuencia.getPrefijo();
        int longitud = secuencia.getLongitud() != null ? secuencia.getLongitud() : 7;
        String numero = numeroFactura == null ? "" : numeroFactura.trim();
        String sufijo = numero.startsWith(prefijo) ? numero.substring(prefijo.length()) : "";
        boolean formatoValido = sufijo.length() == longitud
                && sufijo.chars().allMatch(Character::isDigit);
        if (!formatoValido) {
            String ejemplo = prefijo + "0".repeat(longitud);
            throw new BusinessException("El número personalizado debe respetar el formato "
                    + ejemplo + ".");
        }

        long valor;
        try {
            valor = Long.parseLong(sufijo);
        } catch (NumberFormatException e) {
            String ejemplo = prefijo + "0".repeat(longitud);
            throw new BusinessException("El número personalizado debe respetar el formato "
                    + ejemplo + ".");
        }
        if (valor <= 0) {
            throw new BusinessException("El número personalizado debe ser mayor a cero.");
        }
        long ultimo = secuencia.getUltimoNumero() != null ? secuencia.getUltimoNumero() : 0L;
        if (valor > ultimo) {
            secuencia.setUltimoNumero(valor);
            secuenciaRepository.update(secuencia);
        }
    }
}
