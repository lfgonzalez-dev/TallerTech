package com.tallertech.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tallertech.backend.entity.User;
import com.tallertech.backend.repository.UserRepository;
import com.tallertech.backend.security.JwtService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class AccountAndSoftDeleteTest {
    static final String PASSWORD = "test-only-password";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired BCryptPasswordEncoder encoder;
    @Autowired JwtService jwt;
    @Autowired InMemoryDocumentStore store;
    User admin, tech;

    @BeforeEach void setup() {
        store.clear();
        admin = user("ADMIN", User.ACTIVE);
        tech = user("TECNICO", User.ACTIVE);
    }

    @Test
    void registrationIsPendingAndDoesNotRevealExistingEmails() throws Exception {
        String email = "new-" + UUID.randomUUID() + "@example.test";
        String first = register(email).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        User created = users.findByEmail(email).orElseThrow();
        assertThat(created.getStatus()).isEqualTo(User.PENDING);
        assertThat(created.getRole()).isEqualTo("TECNICO");
        // Mismo correo otra vez (incluso uno ya activo): respuesta idéntica y sin cambios.
        assertThat(register(email).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString()).isEqualTo(first);
        assertThat(register(tech.getEmail()).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString()).isEqualTo(first);
        assertThat(users.findById(tech.getId()).orElseThrow().getStatus()).isEqualTo(User.ACTIVE);
        // Pendiente: contraseña correcta → 403 con motivo; incorrecta → 401 genérico.
        login(email, PASSWORD).andExpect(status().isForbidden());
        login(email, "wrong-password-123").andExpect(status().isUnauthorized());
        // Tras aprobar, entra.
        mvc.perform(auth(put("/api/users/" + created.getId() + "/status"), admin).contentType("application/json")
                .content("{\"status\":\"ACTIVE\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test void registrationValidatesInput() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json")
                .content("{\"name\":\"X\",\"email\":\"bad\",\"password\":\"" + PASSWORD + "\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").contentType("application/json")
                .content("{\"name\":\"X\",\"email\":\"short@example.test\",\"password\":\"short\"}")).andExpect(status().isBadRequest());
    }

    @Test void disablingRevokesTokensAndOnlyAdminsManageStatus() throws Exception {
        String token = jwt.issue(tech);
        mvc.perform(get("/api/clients").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(auth(put("/api/users/" + admin.getId() + "/status"), tech).contentType("application/json")
                .content("{\"status\":\"DISABLED\"}")).andExpect(status().isForbidden());
        mvc.perform(auth(put("/api/users/" + tech.getId() + "/status"), admin).contentType("application/json")
                .content("{\"status\":\"DISABLED\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/clients").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/events").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        login(tech.getEmail(), PASSWORD).andExpect(status().isForbidden());
        // Un administrador no puede desactivarse a sí mismo.
        mvc.perform(auth(put("/api/users/" + admin.getId() + "/status"), admin).contentType("application/json")
                .content("{\"status\":\"DISABLED\"}")).andExpect(status().isBadRequest());
    }

    @Test void profileUpdateAndPasswordChangeInvalidatePreviousSessions() throws Exception {
        String oldToken = jwt.issue(tech);
        mvc.perform(put("/api/auth/me").header("Authorization", "Bearer " + oldToken).contentType("application/json")
                .content("{\"name\":\"Nombre nuevo\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Nombre nuevo"));
        mvc.perform(put("/api/auth/me/password").header("Authorization", "Bearer " + oldToken).contentType("application/json")
                .content("{\"currentPassword\":\"incorrecta-123456\",\"newPassword\":\"otra-password-segura\"}"))
                .andExpect(status().isBadRequest());
        String body = mvc.perform(put("/api/auth/me/password").header("Authorization", "Bearer " + oldToken).contentType("application/json")
                .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"otra-password-segura\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String newToken = mapper.readTree(body).get("token").asText();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + oldToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + newToken)).andExpect(status().isOk());
        login(tech.getEmail(), "otra-password-segura").andExpect(status().isOk());
    }

    @Test void passwordResetWithAdminIssuedCode() throws Exception {
        String oldToken = jwt.issue(tech);
        for (String email : List.of(tech.getEmail(), "nobody@example.test"))
            mvc.perform(post("/api/auth/password-reset/request").contentType("application/json")
                    .content("{\"email\":\"" + email + "\"}")).andExpect(status().isAccepted());
        mvc.perform(auth(get("/api/users/" + tech.getId()), admin)).andExpect(jsonPath("$.resetRequested").value(true));
        String code = mapper.readTree(mvc.perform(auth(post("/api/users/" + tech.getId() + "/reset-code"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("code").asText();
        confirmReset(tech.getEmail(), "WRONGCOD").andExpect(status().isBadRequest());
        assertThat(users.findById(tech.getId()).orElseThrow().getResetAttempts()).isEqualTo(1);
        confirmReset("nobody@example.test", code).andExpect(status().isBadRequest());
        confirmReset(tech.getEmail(), code.toLowerCase()).andExpect(status().isOk());
        confirmReset(tech.getEmail(), code).andExpect(status().isBadRequest()); // un solo uso
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + oldToken)).andExpect(status().isUnauthorized());
        login(tech.getEmail(), "password-restablecida").andExpect(status().isOk());
    }

    @Test void softDeleteRulesAndAdminOnlyRestore() throws Exception {
        String clientId = UUID.randomUUID().toString(), equipmentId = UUID.randomUUID().toString(), orderId = UUID.randomUUID().toString();
        // Clientes y equipos: solo ADMIN los crea; el técnico trabaja la orden sobre ellos.
        save("/api/clients", clientId, Map.of("name", "Cliente", "phone", "1"), 1000L, null, admin, false).andExpect(status().isCreated());
        save("/api/equipment", equipmentId, Map.of("clientId", clientId, "serial", "S-" + equipmentId), 1000L, null, admin, false)
                .andExpect(status().isCreated());
        Map<String, Object> order = Map.of("code", "O-" + orderId, "clientId", clientId, "equipmentId", equipmentId,
                "entryDate", 1, "status", "Pendiente");
        save("/api/orders", orderId, order, 1000L, null, tech, false).andExpect(status().isCreated());

        // El técnico no elimina clientes ni equipos (403 antes de evaluar dependencias).
        save("/api/clients", clientId, Map.of("name", "Cliente", "phone", "1"), 2000L, 2000L, tech, true).andExpect(status().isForbidden());
        save("/api/equipment", equipmentId, Map.of("clientId", clientId, "serial", "S-" + equipmentId), 2000L, 2000L, tech, true)
                .andExpect(status().isForbidden());
        // Con dependencias activas no se elimina; eliminar órdenes requiere administrador.
        save("/api/clients", clientId, Map.of("name", "Cliente", "phone", "1"), 2000L, 2000L, admin, true).andExpect(status().isConflict());
        save("/api/equipment", equipmentId, Map.of("clientId", clientId, "serial", "S-" + equipmentId), 2000L, 2000L, admin, true)
                .andExpect(status().isConflict());
        save("/api/orders", orderId, order, 2000L, 2000L, tech, true).andExpect(status().isForbidden());
        save("/api/orders", orderId, order, 2000L, 2000L, admin, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedAt").value(2000)).andExpect(jsonPath("$.deletedBy").value(admin.getId()));
        save("/api/equipment", equipmentId, Map.of("clientId", clientId, "serial", "S-" + equipmentId), 3000L, 3000L, admin, true)
                .andExpect(status().isOk());
        save("/api/clients", clientId, Map.of("name", "Cliente", "phone", "1"), 3000L, 3000L, admin, true).andExpect(status().isOk());

        // La lápida se conserva y se sincroniza: el registro sigue existiendo.
        mvc.perform(auth(get("/api/clients/" + clientId), tech)).andExpect(status().isOk()).andExpect(jsonPath("$.deletedAt").value(3000));
        // Una edición posterior sin restore explícito (p. ej. de un dispositivo desactualizado) no revive la lápida.
        save("/api/clients", clientId, Map.of("name", "Editado", "phone", "1"), 3500L, null, admin, true)
                .andExpect(status().isOk()).andExpect(jsonPath("$.deletedAt").value(3000)).andExpect(jsonPath("$.name").value("Editado"));
        // Restaurar: restore = true y solo administradores; un hijo no se restaura con el padre eliminado.
        save("/api/clients", clientId, Map.of("name", "Cliente", "phone", "1", "restore", true), 4000L, null, tech, true)
                .andExpect(status().isForbidden());
        save("/api/equipment", equipmentId, Map.of("clientId", clientId, "serial", "S-" + equipmentId, "restore", true), 4000L, null, admin, true)
                .andExpect(status().isConflict());
        save("/api/clients", clientId, Map.of("name", "Cliente", "phone", "1", "restore", true), 4000L, null, admin, true)
                .andExpect(status().isOk()).andExpect(jsonPath("$.deletedAt").doesNotExist());
    }

    @Test void incrementalListUsesServerTime() throws Exception {
        String clientId = UUID.randomUUID().toString();
        long before = System.currentTimeMillis() - 1;
        save("/api/clients", clientId, Map.of("name", "Cliente", "phone", "1"), 5L, null, admin, false).andExpect(status().isCreated());
        JsonNode all = mapper.readTree(mvc.perform(auth(get("/api/clients").param("since", String.valueOf(before)), tech))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(all.findValuesAsText("id")).contains(clientId);
        // updatedAt (del cliente) es 5, pero serverUpdatedAt es la hora del servidor.
        assertThat(all.get(0).get("serverUpdatedAt").asLong()).isGreaterThan(before);
        JsonNode none = mapper.readTree(mvc.perform(auth(get("/api/clients").param("since", String.valueOf(Long.MAX_VALUE - 1)), tech))
                .andReturn().getResponse().getContentAsString());
        assertThat(none.size()).isZero();
    }

    private org.springframework.test.web.servlet.ResultActions save(String path, String id, Map<String, Object> fields,
            Long updatedAt, Long deletedAt, User as, boolean update) throws Exception {
        var body = new HashMap<String, Object>(fields);
        body.put("id", id); body.put("updatedAt", updatedAt); body.put("deletedAt", deletedAt);
        var request = update ? put(path + "/" + id) : post(path);
        return mvc.perform(auth(request, as).contentType("application/json").content(mapper.writeValueAsString(body)));
    }
    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, User as) {
        return request.header("Authorization", "Bearer " + jwt.issue(users.findById(as.getId()).orElseThrow()));
    }
    private org.springframework.test.web.servlet.ResultActions register(String email) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType("application/json")
                .content("{\"name\":\"Nuevo\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"));
    }
    private org.springframework.test.web.servlet.ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }
    private org.springframework.test.web.servlet.ResultActions confirmReset(String email, String code) throws Exception {
        return mvc.perform(post("/api/auth/password-reset/confirm").contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"code\":\"" + code + "\",\"newPassword\":\"password-restablecida\"}"));
    }
    private User user(String role, String status) {
        User u = new User(); u.setId(UUID.randomUUID().toString()); u.setName(role);
        u.setEmail(role.toLowerCase() + "-" + UUID.randomUUID() + "@example.test"); u.setRole(role); u.setStatus(status);
        u.setPasswordHash(encoder.encode(PASSWORD)); u.setUpdatedAt(1);
        return users.save(u);
    }
}
