package com.fitcore.service;

import com.fitcore.dto.CrearUsuarioRequestDTO;
import com.fitcore.dto.UsuarioResponseDTO;
import com.fitcore.exception.RecursoNoEncontradoException;
import com.fitcore.exception.ReglaDeNegocioException;
import com.fitcore.model.Usuario;
import com.fitcore.repository.UsuarioRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Servicio de administración de cuentas y roles (ADMIN, RECEPCION, ENTRENADOR).
 */
@Service
@Transactional(readOnly = true)
public class UsuarioService {

    private static final Set<String> ROLES_VALIDOS = Set.of("ADMIN", "RECEPCION", "ENTRENADOR");

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    public UsuarioService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public List<UsuarioResponseDTO> listarTodos() {
        return usuarioRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
                .stream()
                .map(UsuarioResponseDTO::desde)
                .toList();
    }

    @Transactional
    public UsuarioResponseDTO registrar(CrearUsuarioRequestDTO request) {
        String username = request.username().trim();
        String rol = request.rol().trim().toUpperCase();

        if (!ROLES_VALIDOS.contains(rol)) {
            throw new ReglaDeNegocioException(
                    "Rol inválido: " + request.rol() + ". Roles permitidos: ADMIN, RECEPCION, ENTRENADOR.");
        }

        if (usuarioRepository.existsByUsernameIgnoreCase(username)) {
            throw new ReglaDeNegocioException("Ya existe una cuenta registrada con el usuario '" + username + "'.");
        }

        Usuario nuevo = new Usuario();
        nuevo.setUsername(username);
        nuevo.setPasswordHash(passwordEncoder.encode(request.password()));
        nuevo.setRol(rol);
        nuevo.setActivo(true);

        return UsuarioResponseDTO.desde(usuarioRepository.save(nuevo));
    }

    @Transactional
    public UsuarioResponseDTO activar(Long id) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario", id));
        usuario.setActivo(true);
        return UsuarioResponseDTO.desde(usuarioRepository.save(usuario));
    }

    @Transactional
    public UsuarioResponseDTO desactivar(Long id) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario", id));

        if ("ADMIN".equalsIgnoreCase(usuario.getRol()) && Boolean.TRUE.equals(usuario.getActivo())) {
            long adminsActivos = usuarioRepository.countByRolIgnoreCaseAndActivoTrue("ADMIN");
            if (adminsActivos <= 1) {
                throw new ReglaDeNegocioException(
                        "No se puede desactivar el último administrador activo del sistema.");
            }
        }

        usuario.setActivo(false);
        return UsuarioResponseDTO.desde(usuarioRepository.save(usuario));
    }
}
