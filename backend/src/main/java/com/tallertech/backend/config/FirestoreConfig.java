package com.tallertech.backend.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.cloud.FirestoreClient;
import com.tallertech.backend.repository.DocumentStore;
import com.tallertech.backend.repository.FirestoreDocumentStore;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Conexión a Firestore con el Firebase Admin SDK. Las credenciales nunca están en el repositorio:
 * se usan las Application Default Credentials (GOOGLE_APPLICATION_CREDENTIALS con la ruta de una
 * clave de servicio fuera de Git, o la cuenta de servicio asignada a la VM en Google Cloud).
 */
@Configuration
@Profile("!test")
public class FirestoreConfig {
    @Bean
    public FirebaseApp firebaseApp(@Value("${app.firebase.project-id}") String projectId) throws IOException {
        if (projectId.isBlank())
            throw new IllegalStateException("Configura FIREBASE_PROJECT_ID con el ID del proyecto de Firebase");
        FirebaseOptions options = FirebaseOptions.builder()
                .setCredentials(GoogleCredentials.getApplicationDefault())
                .setProjectId(projectId.trim())
                .build();
        return FirebaseApp.getApps().stream().filter(app -> app.getName().equals(FirebaseApp.DEFAULT_APP_NAME))
                .findFirst().orElseGet(() -> FirebaseApp.initializeApp(options));
    }

    @Bean
    public Firestore firestore(FirebaseApp app, @Value("${app.firebase.database-id}") String databaseId) {
        return databaseId.isBlank() ? FirestoreClient.getFirestore(app) : FirestoreClient.getFirestore(app, databaseId.trim());
    }

    @Bean
    public DocumentStore documentStore(Firestore firestore) { return new FirestoreDocumentStore(firestore); }
}
