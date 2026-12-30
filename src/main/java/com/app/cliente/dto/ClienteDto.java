package com.app.cliente.dto;

import io.micronaut.serde.annotation.Serdeable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Serdeable
public class ClienteDto {
    private Long id;

    @NotBlank(message = "El nombre del cliente no puede estar vacío")
    private String nombre;

    @NotBlank(message = "El RUC o Documento es obligatorio")
    private String rucDocumento;

    private String telefono;

    @Pattern(
            regexp = "^\\s*$|^\\s*[^@\\s]+@[^@\\s]+\\s*$",
            message = "El formato del correo electrónico no es válido"
    )
    private String email;

    private String direccion;

    private Boolean activo;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getRucDocumento() { return rucDocumento; }
    public void setRucDocumento(String rucDocumento) { this.rucDocumento = rucDocumento; }

    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }

    public String getEmail() { return email; }
    public void setEmail(String email) {
        this.email = (email == null || email.isBlank()) ? null : email.trim();
    }

    public String getDireccion() { return direccion; }
    public void setDireccion(String direccion) { this.direccion = direccion; }

    public Boolean getActivo() { return activo; }
    public void setActivo(Boolean activo) { this.activo = activo; }
}
