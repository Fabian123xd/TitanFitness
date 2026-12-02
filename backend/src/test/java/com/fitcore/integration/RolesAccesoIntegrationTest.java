package com.fitcore.integration;

import com.fitcore.repository.UsuarioRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración del sistema de control de acceso por roles (RBAC):
 * ADMIN, RECEPCION y ENTRENADOR, más seguridad en /api/usuarios.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RolesAccesoIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UsuarioRepository usuarioRepository;

    private RequestPostProcessor admin() {
        return httpBasic("admin", "ClaveSoloParaPruebas2026");
    }

    private long crearUsuarioComoAdmin(String username, String password, String rol) throws Exception {
        String body = """
                {"username":"%s","password":"%s","rol":"%s"}
                """.formatted(username, password, rol);
        String resp = mvc.perform(post("/api/usuarios")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.rol").value(rol))
                .andExpect(jsonPath("$.activo").value(true))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertFalse(resp.contains("password"), "No debe exponer contraseña ni passwordHash");
        assertFalse(resp.contains("$2"), "No debe exponer hash BCrypt");
        return ((Number) JsonPath.read(resp, "$.id")).longValue();
    }

    @Test
    @DisplayName("Seguridad /api/usuarios: sin registro público, BCrypt en BD y protección del último ADMIN activo")
    void administracionUsuariosYReglasDeSeguridad() throws Exception {
        // 1. Sin autenticación: no existe registro público -> 401
        mvc.perform(post("/api/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"intruso\",\"password\":\"Clave12345\",\"rol\":\"ADMIN\"}"))
                .andExpect(status().isUnauthorized());

        // 2. ADMIN crea usuarios RECEPCION y ENTRENADOR con hash BCrypt
        long recId = crearUsuarioComoAdmin("recepcion.test", "RecepClave2026", "RECEPCION");
        crearUsuarioComoAdmin("coach.test", "CoachClave2026", "ENTRENADOR");

        var recEntidad = usuarioRepository.findByUsername("recepcion.test").orElseThrow();
        assertTrue(recEntidad.getPasswordHash().startsWith("$2"), "La contraseña debe almacenarse con BCrypt");

        // 3. Listado nunca expone contraseñas ni hashes
        String listado = mvc.perform(get("/api/usuarios").with(admin()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(listado.contains("passwordHash"));
        assertFalse(listado.contains("$2"));

        // 4. Desactivar y reactivar cuenta de RECEPCION bloquea/habilita el login
        mvc.perform(put("/api/usuarios/" + recId + "/desactivar").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));

        mvc.perform(get("/api/auth/me").with(httpBasic("recepcion.test", "RecepClave2026")))
                .andExpect(status().isUnauthorized());

        mvc.perform(put("/api/usuarios/" + recId + "/activar").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));

        mvc.perform(get("/api/auth/me").with(httpBasic("recepcion.test", "RecepClave2026")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("RECEPCION"));

        // 5. No se puede desactivar el último ADMIN activo
        var adminEntidad = usuarioRepository.findByUsername("admin").orElseThrow();
        mvc.perform(put("/api/usuarios/" + adminEntidad.getId() + "/desactivar").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("BUSINESS_RULE"));

        // 6. Si existe un segundo ADMIN, sí se puede desactivar uno, pero el último sigue protegido
        long admin2Id = crearUsuarioComoAdmin("admin.secundario", "AdminSec2026!", "ADMIN");
        mvc.perform(put("/api/usuarios/" + admin2Id + "/desactivar").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));

        mvc.perform(put("/api/usuarios/" + adminEntidad.getId() + "/desactivar").with(admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Rol ADMIN: acceso completo a todos los módulos y administración de usuarios")
    void accesoCompletoAdmin() throws Exception {
        mvc.perform(get("/api/auth/me").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ADMIN"));

        for (String ruta : new String[]{
                "/api/usuarios",
                "/api/reportes/resumen",
                "/api/clientes",
                "/api/membresias",
                "/api/inscripciones",
                "/api/entrenadores",
                "/api/rutinas"
        }) {
            mvc.perform(get(ruta).with(admin()))
                    .andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("Rol RECEPCION: permitido en clientes, membresías e inscripciones; denegado (403) en entrenadores, rutinas, reportes y usuarios")
    void permisosYRestriccionesRecepcion() throws Exception {
        crearUsuarioComoAdmin("recepcion.demo", "RecepDemo2026", "RECEPCION");
        RequestPostProcessor recepcion = httpBasic("recepcion.demo", "RecepDemo2026");

        // Permitidos
        mvc.perform(get("/api/auth/me").with(recepcion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("RECEPCION"));

        for (String rutaPermitida : new String[]{
                "/api/clientes",
                "/api/membresias",
                "/api/inscripciones"
        }) {
            mvc.perform(get(rutaPermitida).with(recepcion))
                    .andExpect(status().isOk());
        }

        // Puede registrar cliente
        mvc.perform(post("/api/clientes")
                        .with(recepcion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombres\":\"Luis\",\"apellidos\":\"Gomez\",\"dni\":\"44556677\",\"telefono\":\"999222333\",\"correo\":\"luis.rec@test.com\"}"))
                .andExpect(status().isCreated());

        // Denegados (403 FORBIDDEN)
        for (String rutaDenegada : new String[]{
                "/api/entrenadores",
                "/api/rutinas",
                "/api/reportes/resumen",
                "/api/usuarios"
        }) {
            mvc.perform(get(rutaDenegada).with(recepcion))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("FORBIDDEN"));
        }

        mvc.perform(post("/api/usuarios")
                        .with(recepcion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"otro\",\"password\":\"Clave12345\",\"rol\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Rol ENTRENADOR: permitido en entrenadores y rutinas; denegado (403) en clientes, membresías, inscripciones, reportes y usuarios")
    void permisosYRestriccionesEntrenador() throws Exception {
        crearUsuarioComoAdmin("coach.demo", "CoachDemo2026", "ENTRENADOR");
        RequestPostProcessor entrenador = httpBasic("coach.demo", "CoachDemo2026");

        // Permitidos
        mvc.perform(get("/api/auth/me").with(entrenador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ENTRENADOR"));

        for (String rutaPermitida : new String[]{
                "/api/entrenadores",
                "/api/rutinas",
                "/api/rutinas/clientes-disponibles"
        }) {
            mvc.perform(get(rutaPermitida).with(entrenador))
                    .andExpect(status().isOk());
        }

        // Puede registrar entrenador
        mvc.perform(post("/api/entrenadores")
                        .with(entrenador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombres\":\"Diego\",\"apellidos\":\"Rojas\",\"especialidad\":\"Hipertrofia\",\"telefono\":\"988123456\",\"correo\":\"diego.coach@test.com\"}"))
                .andExpect(status().isOk());

        // Denegados (403 FORBIDDEN)
        for (String rutaDenegada : new String[]{
                "/api/clientes",
                "/api/membresias",
                "/api/inscripciones",
                "/api/reportes/resumen",
                "/api/usuarios"
        }) {
            mvc.perform(get(rutaDenegada).with(entrenador))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("FORBIDDEN"));
        }

        mvc.perform(post("/api/clientes")
                        .with(entrenador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombres\":\"No\",\"apellidos\":\"Permitido\",\"dni\":\"55667788\",\"correo\":\"no@test.com\"}"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/usuarios")
                        .with(entrenador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"otro2\",\"password\":\"Clave12345\",\"rol\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }
}
