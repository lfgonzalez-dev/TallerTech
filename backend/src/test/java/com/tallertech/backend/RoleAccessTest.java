package com.tallertech.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tallertech.backend.controller.UserController;
import com.tallertech.backend.entity.User;
import com.tallertech.backend.exception.ForbiddenException;
import com.tallertech.backend.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Matriz de permisos ADMIN/TECNICO con tokens reales emitidos por /api/auth/login.
 * TECNICO: consulta clientes/equipos; trabaja órdenes, diagnósticos y reparaciones sin eliminar ni restaurar.
 * Usa el almacén en memoria del perfil de prueba: no toca usuarios ni registros reales.
 */
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class RoleAccessTest {
    static final String PASSWORD = "test-only-password";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired BCryptPasswordEncoder encoder;
    @Autowired InMemoryDocumentStore store;
    @Autowired UserController userController;
    User admin, tech, other;

    @BeforeEach void setup() {
        store.clear();
        admin = user("ADMIN"); tech = user("TECNICO"); other = user("TECNICO");
    }
    @AfterEach void clearContext() { SecurityContextHolder.clearContext(); }

    @Test void tecnicoGets403OnEveryUserManagementEndpointAndNothingChanges() throws Exception {
        String token = login(tech);
        var before = snapshot(other.getId());
        // Cuerpos válidos: el 403 se debe al rol, no a la validación.
        var userBody = mapper.writeValueAsString(Map.of("name", "Intento", "email", "intento@example.test",
                "role", "ADMIN", "password", "otra-password-segura"));
        for (var request : List.of(
                get("/api/users"),
                get("/api/users/" + other.getId()),
                post("/api/users").contentType("application/json").content(userBody),
                put("/api/users/" + other.getId()).contentType("application/json").content(userBody),
                put("/api/users/" + tech.getId()).contentType("application/json").content(userBody),
                put("/api/users/" + other.getId() + "/status").contentType("application/json").content("{\"status\":\"DISABLED\"}"),
                post("/api/users/" + other.getId() + "/reset-code"))) {
            mvc.perform(bearer(request, token)).andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        }
        assertThat(snapshot(other.getId())).isEqualTo(before);
        assertThat(users.findById(tech.getId()).orElseThrow().getRole()).isEqualTo("TECNICO");
        assertThat(users.findByEmail("intento@example.test")).isEmpty();
        assertThat(users.findById(other.getId()).orElseThrow().getResetCodeHash()).isNull();
    }

    @Test void adminManagesUsers() throws Exception {
        String token = login(admin);
        mvc.perform(bearer(get("/api/users"), token)).andExpect(status().isOk());
        mvc.perform(bearer(get("/api/users/" + other.getId()), token)).andExpect(status().isOk());
        String created = mvc.perform(bearer(post("/api/users"), token).contentType("application/json")
                        .content(mapper.writeValueAsString(Map.of("name", "Nuevo", "email", "nuevo@example.test",
                                "role", "TECNICO", "password", "otra-password-segura"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(created).get("id").asText();
        mvc.perform(bearer(put("/api/users/" + id), token).contentType("application/json")
                        .content(mapper.writeValueAsString(Map.of("name", "Editado", "email", "nuevo@example.test", "role", "TECNICO"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Editado"));
        mvc.perform(bearer(put("/api/users/" + id + "/status"), token).contentType("application/json")
                .content("{\"status\":\"DISABLED\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISABLED"));
        mvc.perform(bearer(put("/api/users/" + id + "/status"), token).contentType("application/json")
                .content("{\"status\":\"ACTIVE\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(bearer(post("/api/users/" + id + "/reset-code"), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").isNotEmpty());
    }

    @Test void tecnicoReadsClientsAndEquipmentButGets403OnWrites() throws Exception {
        String adminToken = login(admin), token = login(tech);
        String clientId = UUID.randomUUID().toString(), equipmentId = UUID.randomUUID().toString();
        create(adminToken, "/api/clients", Map.of("id", clientId, "name", "Cliente", "phone", "7777-0000"));
        create(adminToken, "/api/equipment", Map.of("id", equipmentId, "clientId", clientId, "brand", "Marca"));
        var clientBefore = body(get("/api/clients/" + clientId), adminToken);
        var equipmentBefore = body(get("/api/equipment/" + equipmentId), adminToken);

        for (String path : List.of("/api/clients", "/api/clients/" + clientId, "/api/equipment",
                "/api/equipment/" + equipmentId, "/api/equipment/client/" + clientId)) {
            mvc.perform(bearer(get(path), token)).andExpect(status().isOk());
        }
        long now = System.currentTimeMillis();
        var client = Map.<String, Object>of("name", "Cambio", "phone", "1");
        var equipment = Map.<String, Object>of("clientId", clientId, "brand", "Cambio");
        forbidden(token, post("/api/clients"), Map.of("name", "Nuevo", "phone", "1"));
        forbidden(token, put("/api/clients/" + clientId), with(client, "updatedAt", now));
        forbidden(token, put("/api/clients/" + clientId), with(with(client, "updatedAt", now), "deletedAt", now));
        forbidden(token, post("/api/equipment"), Map.of("clientId", clientId, "brand", "Nuevo"));
        forbidden(token, put("/api/equipment/" + equipmentId), with(equipment, "updatedAt", now));
        forbidden(token, put("/api/equipment/" + equipmentId), with(with(equipment, "updatedAt", now), "deletedAt", now));
        // Incluso una escritura obsoleta (que LWW ignoraría) responde 403, no 200.
        forbidden(token, put("/api/clients/" + clientId), with(client, "updatedAt", 0L));

        assertThat(body(get("/api/clients/" + clientId), adminToken)).isEqualTo(clientBefore);
        assertThat(body(get("/api/equipment/" + equipmentId), adminToken)).isEqualTo(equipmentBefore);
        assertThat(mapper.readTree(body(get("/api/clients"), adminToken)).size()).isEqualTo(1);
        assertThat(mapper.readTree(body(get("/api/equipment"), adminToken)).size()).isEqualTo(1);
    }

    @Test void tecnicoWorksOrdersButCannotDeleteOrRestoreThem() throws Exception {
        String adminToken = login(admin), token = login(tech);
        String clientId = UUID.randomUUID().toString(), equipmentId = UUID.randomUUID().toString(),
                orderId = UUID.randomUUID().toString(), diagnosisId = UUID.randomUUID().toString(),
                repairId = UUID.randomUUID().toString();
        long t = System.currentTimeMillis() + 60_000;
        create(adminToken, "/api/clients", Map.of("id", clientId, "name", "Cliente", "phone", "7777-0000"));
        create(adminToken, "/api/equipment", Map.of("id", equipmentId, "clientId", clientId, "brand", "Marca"));

        // Trabajo operativo del técnico: crear y editar orden, diagnóstico y reparación.
        var order = Map.<String, Object>of("code", "ORD-ROLE", "clientId", clientId, "equipmentId", equipmentId,
                "entryDate", 1L, "status", "Pendiente", "technician", "Texto libre");
        var diagnosis = Map.<String, Object>of("orderId", orderId, "diagnosis", "Falla");
        var repair = Map.<String, Object>of("orderId", orderId, "repair", "Cambio");
        create(token, "/api/orders", with(order, "id", orderId));
        create(token, "/api/diagnoses", with(diagnosis, "id", diagnosisId));
        create(token, "/api/repairs", with(repair, "id", repairId));
        ok(token, put("/api/orders/" + orderId), with(with(order, "status", "Diagnóstico"), "updatedAt", t + 10));
        ok(token, put("/api/diagnoses/" + diagnosisId), with(with(diagnosis, "diagnosis", "Editado"), "updatedAt", t + 10));
        ok(token, put("/api/repairs/" + repairId), with(with(repair, "repair", "Editado"), "updatedAt", t + 10));
        for (String path : List.of("/api/orders", "/api/diagnoses", "/api/repairs", "/api/orders/" + orderId,
                "/api/orders/client/" + clientId, "/api/orders/equipment/" + equipmentId,
                "/api/diagnoses/order/" + orderId, "/api/repairs/order/" + orderId, "/api/auth/me")) {
            mvc.perform(bearer(get(path), token)).andExpect(status().isOk());
        }

        // Eliminar: 403 para el técnico; el registro sigue activo.
        forbidden(token, put("/api/diagnoses/" + diagnosisId), with(with(diagnosis, "updatedAt", t + 20), "deletedAt", t + 20));
        forbidden(token, put("/api/repairs/" + repairId), with(with(repair, "updatedAt", t + 20), "deletedAt", t + 20));
        forbidden(token, put("/api/orders/" + orderId), with(with(order, "updatedAt", t + 20), "deletedAt", t + 20));
        forbidden(token, put("/api/orders/" + orderId), with(with(order, "updatedAt", 1L), "deletedAt", 1L));
        mvc.perform(bearer(get("/api/orders/" + orderId), token)).andExpect(jsonPath("$.deletedAt").doesNotExist())
                .andExpect(jsonPath("$.status").value("Diagnóstico"));

        // Restaurar: ADMIN elimina, el técnico recibe 403 al restaurar y ADMIN sí puede.
        ok(adminToken, put("/api/diagnoses/" + diagnosisId), with(with(diagnosis, "updatedAt", t + 30), "deletedAt", t + 30));
        ok(adminToken, put("/api/repairs/" + repairId), with(with(repair, "updatedAt", t + 30), "deletedAt", t + 30));
        forbidden(token, put("/api/diagnoses/" + diagnosisId), with(with(diagnosis, "updatedAt", t + 40), "restore", true));
        forbidden(token, put("/api/repairs/" + repairId), with(with(repair, "updatedAt", t + 40), "restore", true));
        ok(adminToken, put("/api/orders/" + orderId), with(with(order, "updatedAt", t + 30), "deletedAt", t + 30));
        forbidden(token, put("/api/orders/" + orderId), with(with(order, "updatedAt", t + 40), "restore", true));
        mvc.perform(bearer(get("/api/orders/" + orderId), token)).andExpect(jsonPath("$.deletedAt").value(t + 30));
        ok(adminToken, put("/api/orders/" + orderId), with(with(order, "updatedAt", t + 50), "restore", true));
        ok(adminToken, put("/api/diagnoses/" + diagnosisId), with(with(diagnosis, "updatedAt", t + 50), "restore", true));
    }

    /** Segunda barrera: aunque una ruta quedara fuera de SecurityConfig, el controlador rechaza a TECNICO. */
    @Test void userControllerRejectsTecnicoEvenWithoutRouteRule() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                tech.getId(), null, List.of(new SimpleGrantedAuthority("ROLE_TECNICO"))));
        assertThatThrownBy(() -> userController.getAll()).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> userController.getById(other.getId())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> userController.resetCode(other.getId())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> userController.setStatus(other.getId(), new UserController.StatusRequest("DISABLED")))
                .isInstanceOf(ForbiddenException.class);
        assertThat(users.findById(other.getId()).orElseThrow().isActive()).isTrue();
    }

    private void create(String token, String path, Map<String, Object> body) throws Exception {
        mvc.perform(bearer(post(path), token).contentType("application/json").content(mapper.writeValueAsString(body)))
                .andExpect(status().isCreated());
    }
    private void ok(String token, MockHttpServletRequestBuilder request, Map<String, Object> body) throws Exception {
        mvc.perform(bearer(request, token).contentType("application/json").content(mapper.writeValueAsString(body)))
                .andExpect(status().isOk());
    }
    private void forbidden(String token, MockHttpServletRequestBuilder request, Map<String, Object> body) throws Exception {
        mvc.perform(bearer(request, token).contentType("application/json").content(mapper.writeValueAsString(body)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
    }
    private String body(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mvc.perform(bearer(request, token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
    private static Map<String, Object> with(Map<String, Object> base, String key, Object value) {
        var copy = new HashMap<>(base); copy.put(key, value);
        return copy;
    }
    private String login(User user) throws Exception {
        String json = mvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(mapper.writeValueAsString(Map.of("email", user.getEmail(), "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(json).get("token").asText();
    }
    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }
    private List<Object> snapshot(String id) {
        User u = users.findById(id).orElseThrow();
        return List.of(u.getName(), u.getEmail(), u.getRole(), u.getStatus(), u.getTokenVersion(), u.getPasswordHash(), u.getUpdatedAt());
    }
    private User user(String role) {
        User u = new User(); u.setId(UUID.randomUUID().toString()); u.setName(role);
        u.setEmail(role.toLowerCase() + "-" + UUID.randomUUID() + "@example.test"); u.setRole(role);
        u.setStatus(User.ACTIVE); u.setPasswordHash(encoder.encode(PASSWORD)); u.setUpdatedAt(1);
        return users.save(u);
    }
}
