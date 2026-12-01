package com.tallertech.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.tallertech.app.data.remote.dto.auth.UserDto;
import org.junit.Test;

/** Regla que decide qué ve cada rol en Android (Usuarios, eliminar órdenes, restaurar). */
public class UserRepositoryRoleTest {
    private static UserDto user(String role) {
        UserDto user = new UserDto();
        user.id = "id"; user.role = role;
        return user;
    }

    @Test public void onlyAdminRolesAreAdmin() {
        assertTrue(UserRepository.isAdmin(user("ADMIN")));
        assertTrue(UserRepository.isAdmin(user("Administrador")));
        assertFalse(UserRepository.isAdmin(user("TECNICO")));
        assertFalse(UserRepository.isAdmin(user("Técnico")));
        assertFalse(UserRepository.isAdmin(user(null)));
        assertFalse(UserRepository.isAdmin(user("")));
        // Sin sesión (cierre o cambio de cuenta) no hay permisos administrativos.
        assertFalse(UserRepository.isAdmin(null));
    }

    @Test public void onlyAdminManagesClientsAndEquipment() {
        assertTrue(UserRepository.canManageClientsAndEquipment(user("ADMIN")));
        assertFalse(UserRepository.canManageClientsAndEquipment(user("TECNICO")));
        assertFalse(UserRepository.canManageClientsAndEquipment(user("Técnico")));
        assertFalse(UserRepository.canManageClientsAndEquipment(null));
    }

    @Test public void onlyActiveTechniciansAreAssignable() {
        UserDto active = user("TECNICO"); active.name = "Beto"; active.status = "ACTIVE";
        UserDto legacy = user("Técnico"); legacy.name = "Ana"; legacy.status = null;
        UserDto disabled = user("TECNICO"); disabled.name = "Carla"; disabled.status = "DISABLED";
        UserDto pending = user("TECNICO"); pending.name = "Dani"; pending.status = "PENDING";
        UserDto admin = user("ADMIN"); admin.name = "Admin"; admin.status = "ACTIVE";
        var result = UserRepository.onlyActiveTechnicians(java.util.Arrays.asList(active, legacy, disabled, pending, admin));
        assertEquals(java.util.Arrays.asList(legacy, active), result);
    }

    @Test public void roleLabels() {
        assertEquals("Administrador", UserRepository.roleLabel("ADMIN"));
        assertEquals("Técnico", UserRepository.roleLabel("TECNICO"));
    }
}
