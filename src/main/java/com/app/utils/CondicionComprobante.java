package com.app.utils;

import com.app.exception.BusinessException;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Normaliza la condicion de venta/compra a los dos valores canonicos del
 * dominio. Acepta variantes sin tilde para no romper integraciones simples.
 */
public final class CondicionComprobante {

    private static final Pattern ACENTOS = Pattern.compile("\\p{M}");

    private CondicionComprobante() {
    }

    public static String normalizar(String valor) {
        if (valor == null || valor.trim().isEmpty()) {
            return "Contado";
        }
        String sinAcentos = ACENTOS.matcher(
                Normalizer.normalize(valor.trim(), Normalizer.Form.NFD)).replaceAll("");
        if ("contado".equalsIgnoreCase(sinAcentos)) {
            return "Contado";
        }
        if ("credito".equalsIgnoreCase(sinAcentos)) {
            return "Crédito";
        }
        throw new BusinessException("La condición del comprobante debe ser 'Contado' o 'Crédito'.");
    }
}
