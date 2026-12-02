const API_USUARIOS = ENDPOINTS.USUARIOS;

const DESCRIPCION_PERMISOS_ROL = Object.freeze({
    ADMIN: "Acceso completo al sistema",
    RECEPCION: "Clientes, Membresías e Inscripciones",
    ENTRENADOR: "Entrenadores y Rutinas"
});

function mostrarMensajeUsuario(texto, tipo = "success") {
    mostrarAlertaUI("alertaUsuarios", texto, tipo, 5000);
}

function renderizarBadgeRol(rol) {
    const clase = CLASE_BADGE_ROL[rol] || "bg-secondary";
    return `<span class="badge ${clase}">${rol}</span>`;
}

async function cargarUsuarios() {
    const tbody = document.getElementById("tablaUsuarios");
    if (!tbody) return;

    try {
        const res = await fetch(API_USUARIOS);
        if (!res.ok) {
            const msg = await extraerMensajeError(res, "No se pudieron cargar las cuentas de usuario.");
            throw new Error(msg);
        }

        const usuarios = await res.json();
        asignarTexto("cntUsuariosTotal", usuarios.length);
        asignarTexto("cntUsuariosActivos", usuarios.filter(u => u.activo === true).length);
        asignarTexto("cntUsuariosRecepcion", usuarios.filter(u => u.rol === "RECEPCION").length);
        asignarTexto("cntUsuariosEntrenador", usuarios.filter(u => u.rol === "ENTRENADOR").length);

        tbody.innerHTML = "";
        if (usuarios.length === 0) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="6" class="text-center text-muted py-4">No hay usuarios registrados.</td>
                </tr>
            `;
            return;
        }

        usuarios.forEach(u => {
            const tr = document.createElement("tr");
            const estadoBadge = u.activo
                ? '<span class="badge bg-success">Activo</span>'
                : '<span class="badge bg-secondary">Inactivo</span>';
            const boton = u.activo
                ? `<button type="button" class="btn btn-sm btn-outline-danger" onclick="desactivarUsuario(${u.id}, '${u.username.replace(/'/g, "\\'")}')">
                       <i class="fa-solid fa-user-slash me-1"></i>Desactivar
                   </button>`
                : `<button type="button" class="btn btn-sm btn-outline-success" onclick="activarUsuario(${u.id}, '${u.username.replace(/'/g, "\\'")}')">
                       <i class="fa-solid fa-user-check me-1"></i>Activar
                   </button>`;

            tr.innerHTML = `
                <td class="text-muted fw-semibold">#${u.id}</td>
                <td class="fw-bold" style="color: var(--navy-900);">
                    <i class="fa-solid fa-user-circle text-primary me-2"></i>${u.username}
                </td>
                <td>${renderizarBadgeRol(u.rol)}</td>
                <td class="small text-muted">${DESCRIPCION_PERMISOS_ROL[u.rol] || "-"}</td>
                <td>${estadoBadge}</td>
                <td class="text-end text-nowrap">${boton}</td>
            `;
            tbody.appendChild(tr);
        });
    } catch (error) {
        console.error(error);
        tbody.innerHTML = `
            <tr>
                <td colspan="6" class="text-center text-danger py-4">${error.message}</td>
            </tr>
        `;
        mostrarMensajeUsuario(error.message, "danger");
    }
}

document.getElementById("formUsuario").addEventListener("submit", async function (e) {
    e.preventDefault();

    const username = document.getElementById("nuevoUsername").value.trim();
    const password = document.getElementById("nuevoPassword").value;
    const rol = document.getElementById("nuevoRol").value;
    const btn = document.getElementById("btnRegistrarUsuario");

    if (!username || !password || !rol) {
        mostrarMensajeUsuario("Complete todos los campos obligatorios.", "warning");
        return;
    }

    btn.disabled = true;
    try {
        const res = await fetch(API_USUARIOS, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ username, password, rol })
        });
        if (!res.ok) {
            const msg = await extraerMensajeError(res, "No se pudo registrar el usuario.");
            throw new Error(msg);
        }
        const creado = await res.json();
        this.reset();
        await cargarUsuarios();
        mostrarMensajeUsuario(`Usuario '${creado.username}' (${creado.rol}) creado correctamente.`, "success");
    } catch (error) {
        mostrarMensajeUsuario(error.message, "danger");
    } finally {
        btn.disabled = false;
    }
});

async function activarUsuario(id, username) {
    try {
        const res = await fetch(`${API_USUARIOS}/${id}/activar`, { method: "PUT" });
        if (!res.ok) {
            const msg = await extraerMensajeError(res, "No se pudo activar la cuenta.");
            throw new Error(msg);
        }
        await cargarUsuarios();
        mostrarMensajeUsuario(`Cuenta '${username}' activada correctamente.`, "success");
    } catch (error) {
        mostrarMensajeUsuario(error.message, "danger");
    }
}

async function desactivarUsuario(id, username) {
    if (!confirm(`¿Desea desactivar la cuenta '${username}'? No podrá iniciar sesión hasta reactivarla.`)) {
        return;
    }
    try {
        const res = await fetch(`${API_USUARIOS}/${id}/desactivar`, { method: "PUT" });
        if (!res.ok) {
            const msg = await extraerMensajeError(res, "No se pudo desactivar la cuenta.");
            throw new Error(msg);
        }
        await cargarUsuarios();
        mostrarMensajeUsuario(`Cuenta '${username}' desactivada correctamente.`, "info");
    } catch (error) {
        mostrarMensajeUsuario(error.message, "danger");
    }
}

document.getElementById("btnRecargarUsuarios").addEventListener("click", cargarUsuarios);
document.addEventListener("DOMContentLoaded", cargarUsuarios);
