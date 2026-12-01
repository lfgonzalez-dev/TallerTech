package com.tallertech.backend.repository;

import com.tallertech.backend.entity.User;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * Colección Firestore "users". El correo se busca por emailKey (minúsculas, sin espacios) para que
 * la unicidad no dependa de mayúsculas, como hacía la intercalación de MariaDB.
 */
@Repository
public class UserRepository extends DocumentRepository<User> {
    public UserRepository(DocumentStore store) { super(store, "users"); }

    @Override protected User newEntity() { return new User(); }

    @Override protected void write(User e, Map<String, Object> doc) {
        doc.put("name", e.getName());
        doc.put("email", e.getEmail());
        doc.put("emailKey", emailKey(e.getEmail()));
        doc.put("role", e.getRole());
        doc.put("status", e.getStatus());
        doc.put("passwordHash", e.getPasswordHash());
        doc.put("tokenVersion", e.getTokenVersion());
        doc.put("resetRequestedAt", e.getResetRequestedAt());
        doc.put("resetCodeHash", e.getResetCodeHash());
        doc.put("resetExpiresAt", e.getResetExpiresAt());
        doc.put("resetAttempts", e.getResetAttempts());
    }

    @Override protected void read(Map<String, Object> doc, User e) {
        e.setName(text(doc, "name"));
        e.setEmail(text(doc, "email"));
        e.setRole(text(doc, "role"));
        String status = text(doc, "status");
        e.setStatus(status == null ? User.ACTIVE : status);
        e.setPasswordHash(text(doc, "passwordHash"));
        e.setResetRequestedAt(optionalNumber(doc, "resetRequestedAt"));
        e.loadSecurityFields((int) number(doc, "tokenVersion", 0), text(doc, "resetCodeHash"),
                optionalNumber(doc, "resetExpiresAt"), (int) number(doc, "resetAttempts", 0));
    }

    public Optional<User> findByEmail(String email) {
        return email == null ? Optional.empty() : findBy("emailKey", emailKey(email)).stream().findFirst();
    }

    public boolean existsByEmailAndIdNot(String email, String id) {
        return email != null && findBy("emailKey", emailKey(email)).stream().anyMatch(u -> !u.getId().equals(id));
    }

    private static String emailKey(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
