package com.tallertech.backend.repository;

import com.tallertech.backend.entity.Client;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** Colección Firestore "clients". */
@Repository
public class ClientRepository extends DocumentRepository<Client> {
    public ClientRepository(DocumentStore store) { super(store, "clients"); }

    @Override protected Client newEntity() { return new Client(); }

    @Override protected void write(Client e, Map<String, Object> doc) {
        doc.put("name", e.getName());
        doc.put("phone", e.getPhone());
        doc.put("email", e.getEmail());
        doc.put("address", e.getAddress());
        doc.put("notes", e.getNotes());
    }

    @Override protected void read(Map<String, Object> doc, Client e) {
        e.setName(text(doc, "name"));
        e.setPhone(text(doc, "phone"));
        e.setEmail(text(doc, "email"));
        e.setAddress(text(doc, "address"));
        e.setNotes(text(doc, "notes"));
    }
}
