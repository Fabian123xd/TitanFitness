package com.fitcore.dto;

import com.fitcore.model.Usuario;

/**
 * DTO de salida de usuario. Nunca expone contraseñas ni hashes BCrypt.
 */
public record UsuarioResponseDTO(
        Long id,
        String username,
        String rol,
        Boolean activo
) {
    public static UsuarioResponseDTO desde(Usuario usuario) {
        return new UsuarioResponseDTO(
                usuario.getId(),
                usuario.getUsername(),
                usuario.getRol(),
                usuario.getActivo()
        );
    }
}
