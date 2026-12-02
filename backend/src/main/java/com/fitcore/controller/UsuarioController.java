package com.fitcore.controller;

import com.fitcore.dto.CrearUsuarioRequestDTO;
import com.fitcore.dto.UsuarioResponseDTO;
import com.fitcore.service.UsuarioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Endpoints de administración de usuarios del sistema.
 * Protegidos exclusivamente con ROLE_ADMIN en SecurityConfig.
 */
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService usuarioService;

    public UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @GetMapping
    public List<UsuarioResponseDTO> listarTodos() {
        return usuarioService.listarTodos();
    }

    @PostMapping
    public ResponseEntity<UsuarioResponseDTO> registrar(@Valid @RequestBody CrearUsuarioRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(usuarioService.registrar(request));
    }

    @PutMapping("/{id}/activar")
    public UsuarioResponseDTO activar(@PathVariable Long id) {
        return usuarioService.activar(id);
    }

    @PutMapping("/{id}/desactivar")
    public UsuarioResponseDTO desactivar(@PathVariable Long id) {
        return usuarioService.desactivar(id);
    }
}
