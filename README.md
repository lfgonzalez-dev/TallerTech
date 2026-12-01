# TallerTech

TallerTech es una aplicación móvil Android para gestionar un taller de reparación técnica. Permite administrar clientes, equipos, órdenes de servicio, diagnósticos, reparaciones, usuarios e historial de atención, y consultar la ubicación de referencia del taller.

La app sigue una arquitectura **offline-first**: todo se guarda primero en el dispositivo (Room/SQLite) y se sincroniza con una API REST propia (Spring Boot) cuando hay conexión. El backend es el único que accede a la base remota **Firestore**.

---

## Componentes

```text
TallerTech/
├── app/        Aplicación Android (Java + XML Views)
└── backend/    API REST (Spring Boot) con persistencia en Firestore
```

Flujo de datos:

```text
UI (Fragments) → Repository → DAO → Room/SQLite          (siempre, con o sin conexión)
                     ↓
               WorkManager (SyncWorker) → Retrofit → HTTPS → API REST Spring Boot → Firestore
```

- La app **nunca** accede a Firestore directamente ni incluye credenciales de Firebase.
- La autenticación es propia del backend con **JWT** (Spring Security + BCrypt). **No se usa Firebase Authentication.** Firebase solo se usa en el backend, mediante el Firebase Admin SDK, como almacén de documentos.

---

## Tecnologías

### Android (`app/`)

- Java 11 (código fuente) y vistas XML con Material Components
- Room 2.8.5 sobre SQLite (base local, versión de esquema 3 con migraciones explícitas 1→2→3)
- Retrofit 3.0.0, converter-gson y OkHttp 4.12.0
- WorkManager 2.10.1 para la sincronización en segundo plano
- Google Maps SDK (`play-services-maps` 19.2.0) para el mapa del taller
- Android Keystore (AES-256/GCM) para el token y las credenciales guardadas
- Biometría del dispositivo para desbloquear la app (opcional)
- Gradle Kotlin DSL, AGP 9.1.1, Gradle 9.4.1
- `minSdk 29`, `targetSdk 36`, `compileSdk 36`

### Backend (`backend/`)

- Java 21, Spring Boot 3.5.7, Maven (wrapper incluido, Maven 3.9.9)
- Spring Web, Spring Security, Bean Validation
- JWT con JJWT 0.13.0 y contraseñas con BCrypt
- Firebase Admin SDK 9.4.3 (Firestore)
- Eventos SSE (`GET /api/events`) para avisar cambios a las apps conectadas

---

## Módulos de la aplicación

Navegación inferior: **Inicio, Órdenes, Clientes, Equipos y Perfil**. Desde Perfil se accede a Sincronización, Historial, Registros eliminados, Ubicación del taller, Usuarios (solo ADMIN), tema y cierre de sesión.

| Módulo | Funcionalidad implementada |
|---|---|
| **Inicio** | Resumen (órdenes activas, equipos en taller), accesos rápidos (nueva orden; registrar cliente solo ADMIN), actividad reciente y estado de sincronización. |
| **Usuarios y cuenta** | Inicio de sesión con opción «Recordarme», solicitud de cuenta de técnico, recuperación de contraseña con código, editar nombre propio, cambiar contraseña, desbloqueo biométrico y cierre de sesión. Gestión de usuarios para ADMIN (ver sección de roles). |
| **Clientes** | Lista con búsqueda, detalle, registro, edición y eliminación lógica. |
| **Equipos** | Lista con búsqueda, detalle, registro asociado a un cliente, edición y eliminación lógica. |
| **Órdenes de servicio** | Crear orden (cliente, equipo del cliente, problema reportado, fecha de ingreso, técnico activo), cambiar estado, detalle, búsqueda y filtro por estado. Código generado automáticamente con formato `ORD-…`. Estados: `Pendiente`, `Diagnóstico`, `En reparación`, `Completado`. |
| **Diagnósticos** | Un diagnóstico por orden (diagnóstico, observaciones, recomendaciones). |
| **Reparaciones** | Una reparación por orden (reparación, repuestos, observaciones). |
| **Historial** | Servicios registrados (órdenes con su diagnóstico y reparación) con búsqueda, filtros de estado y de fechas. |
| **Registros eliminados** | Consulta de clientes, equipos y órdenes eliminados; restauración solo para ADMIN. |
| **Sincronización** | Estado general, contadores de registros pendientes y con error, última sincronización y botón «Sincronizar ahora». |
| **Ubicación del taller** | Mapa de Google Maps con un marcador en la ubicación de referencia fija del taller (Santa Ana, El Salvador). No usa GPS ni pide permisos de ubicación. |

Además: tema claro/oscuro/sistema, splash screen e ícono adaptativo.

---

## Roles y permisos

El backend reconoce dos roles: `ADMIN` y `TECNICO` (el valor `Administrador` se normaliza a `ADMIN`). Los permisos se validan en el servidor y la app oculta o bloquea las acciones no permitidas.

| Acción | ADMIN | TECNICO |
|---|:---:|:---:|
| Consultar clientes y equipos | ✔ | ✔ |
| Crear, editar y eliminar clientes y equipos | ✔ | ✘ |
| Crear órdenes y cambiar su estado | ✔ | ✔ |
| Registrar/editar diagnósticos y reparaciones | ✔ | ✔ |
| Eliminar órdenes, diagnósticos y reparaciones | ✔ | ✘ |
| Ver registros eliminados | ✔ | ✔ |
| Restaurar registros eliminados | ✔ | ✘ |
| Gestionar usuarios (`/api/users`): crear, editar, aprobar, desactivar/reactivar, generar código de recuperación | ✔ | ✘ |
| Editar su propio nombre y cambiar su contraseña | ✔ | ✔ |

Reglas de cuentas:

- El registro público (`POST /api/auth/register`) crea siempre una cuenta `TECNICO` en estado `PENDING`; un ADMIN debe aprobarla antes de que pueda iniciar sesión.
- Estados de cuenta: `ACTIVE`, `PENDING`, `DISABLED`. Solo `ACTIVE` puede autenticarse y sincronizar. Desactivar una cuenta revoca sus tokens. Un ADMIN no puede cambiar el estado de su propia cuenta.
- Recuperación de contraseña: el usuario la solicita y un ADMIN genera un código de 8 caracteres, válido 30 minutos, de un solo uso y con un máximo de 5 intentos. **No se envían correos.**
- Cambiar la contraseña invalida los tokens emitidos antes (cierra sesión en otros dispositivos).
- Contraseñas: mínimo 12 caracteres y máximo 72 bytes UTF-8 (límite de BCrypt).

---

## Funcionamiento offline y sincronización

- Toda creación, edición o eliminación se guarda primero en Room y queda con `syncStatus = PENDING`. La interfaz siempre lee de Room, así que la app funciona sin Internet.
- Cada escritura local encola un trabajo de WorkManager que solo se ejecuta con red. Ante errores transitorios (sin conexión, HTTP 408, 429 o 5xx) se reintenta con backoff exponencial. Al abrir la app o pulsar «Sincronizar ahora» se reprograma la sincronización.
- Orden de sincronización (respeta las relaciones): **Clientes → Equipos → Órdenes → Diagnósticos → Reparaciones**. Un registro cuyo padre aún no está sincronizado espera a la siguiente pasada.
- Por cada recurso primero se descargan los cambios del servidor de forma incremental (`?since=` sobre `serverUpdatedAt`, con 5 minutos de solapamiento) y luego se suben los registros pendientes.
- Conflictos: **Last Write Wins** según `updatedAt`. Si la versión remota es más reciente, se conserva la remota.
- Estados locales de sincronización:
  - `PENDING`: cambio local aún no confirmado por el servidor.
  - `SYNCED`: confirmado por el servidor.
  - `ERROR`: el servidor rechazó el registro (HTTP 400, 403, 404, 409 o 422) o hubo un conflicto de integridad local. «Sincronizar ahora» vuelve a marcar los registros con error como pendientes y los reintenta.
- Si la sesión expira (HTTP 401) la sincronización se detiene y se pide iniciar sesión de nuevo; los datos locales se conservan.
- Eliminación **lógica**: se marca `deletedAt` y se sincroniza como un cambio más; nunca hay borrado físico. No se puede eliminar un cliente con equipos u órdenes activos ni un equipo con órdenes activas. Para restaurar un equipo u orden, primero deben estar activos su cliente y su equipo.
- Los IDs son UUID generados en el dispositivo y se conservan en el backend.
- Si al iniciar sesión hay registros sin sincronizar de otra cuenta o sin propietario confirmado, la app permite asignarlos a la cuenta, exportarlos a un archivo JSON o cancelar, en lugar de enviarlos sin control.
- Con un token guardado y vigente, si el servidor no responde, la app permite entrar en modo sin conexión trabajando solo con Room.
- Los avisos en tiempo real por SSE están desactivados por defecto (ver `tallertech.realtime.events`). La sincronización no depende de ellos.

---

## Búsqueda, filtros, validaciones y carga por bloques

**Carga por bloques:** las listas de Clientes, Equipos, Órdenes e Historial cargan desde Room en bloques de 20 elementos y piden el siguiente al acercarse al final (`PagedListLoader`). La búsqueda y los filtros se resuelven en SQL con orden estable.

**Búsqueda** (mientras se escribe, sin distinguir mayúsculas ni tildes):

| Lista | Campos |
|---|---|
| Clientes | nombre, teléfono, correo |
| Equipos | tipo, marca, modelo, serie, cliente, estado de su orden |
| Órdenes | código, cliente, marca y modelo del equipo, problema, técnico |
| Historial | código, cliente, equipo, técnico, diagnóstico, reparación |

**Filtros:**

- Órdenes: chips Todas / Pendiente / Diagnóstico / En reparación.
- Historial: varios estados a la vez y rango de fechas de ingreso (todas, últimos 7 días, últimos 30 días o rango personalizado).

**Validaciones en formularios (Android):**

- Cliente: nombre obligatorio con letras; teléfono de El Salvador de 8 dígitos con prefijo `+503` opcional (se ignoran espacios y guiones); dirección obligatoria.
- Equipo: cliente, tipo, marca, modelo y número de serie obligatorios.
- Orden: cliente, equipo del cliente, problema reportado y técnico activo obligatorios; la fecha de ingreso no puede ser posterior a un año desde hoy.
- Contraseñas: mínimo 12 caracteres, máximo 72 bytes, y confirmación coincidente.

**Validaciones en el backend:** UUID válidos, campos requeridos y longitudes máximas (255 caracteres en campos cortos, 10 000 en textos largos), estados de orden permitidos, correo válido, rechazo de campos JSON desconocidos y unicidad de correo de usuario, serie de equipo, código de orden y un diagnóstico/reparación por orden.

---

## Requisitos previos

- **Android:** Android Studio con Android SDK 36. El wrapper descarga Gradle 9.4.1; el daemon de Gradle usa una toolchain de Java 21.
- **Backend:** JDK 21 (`JAVA_HOME` apuntando a él). Maven se descarga mediante el wrapper (`mvnw` / `mvnw.cmd`).
- Un proyecto de Firebase/Google Cloud con una base **Firestore en modo nativo** y una cuenta de servicio con acceso a ella (solo para ejecutar el backend contra datos reales).

---

## Configuración local de Android

Las propiedades se leen de `local.properties` en la raíz (no versionado) o se pasan con `-P` al compilar. Ejemplo con valores ficticios:

```properties
# Clave de Google Maps SDK for Android (restringida por paquete com.tallertech.app y huella SHA-1).
MAPS_API_KEY=<tu-clave-de-google-maps>

# URL de la API REST propia. Debe empezar por https:// y terminar en /.
tallertech.api.url=https://<host-del-backend>/

# Opcional: avisos en tiempo real por SSE (desactivados salvo que valga true).
tallertech.realtime.events=false
```

Notas:

- **`MAPS_API_KEY`**: se inyecta solo en el `AndroidManifest.xml`; `BuildConfig` únicamente indica si existe. Sin clave la app compila y la pantalla «Ubicación del taller» muestra un aviso en lugar del mapa.
- **URL de la API**: también puede pasarse como `-PapiBaseUrl=https://<host>/`, que tiene prioridad sobre `tallertech.api.url`. Si no se configura, se usa `https://api.tallertech.invalid/`: la app funciona sin conexión y la sincronización queda en espera. El build falla si la URL no usa `https://` o no termina en `/`.
- Las propiedades de Gradle (`-P` o `gradle.properties`) tienen prioridad sobre `local.properties`. Revisa `gradle.properties` de la raíz: actualmente define `tallertech.api.url`, por lo que ese valor se usará aunque cambies `local.properties`.
- La variante debug permite tráfico HTTP sin cifrar solo hacia `10.0.2.2` y `localhost`, pero la validación del build exige una URL `https://`.

---

## Configuración del backend

Variables de entorno (ver `backend/src/main/resources/application.properties`):

| Variable | Uso |
|---|---|
| `FIREBASE_PROJECT_ID` | ID del proyecto de Firebase. **Obligatoria**; sin ella el backend no arranca. |
| `FIRESTORE_DATABASE_ID` | Opcional. Vacía = base `(default)`. |
| `GOOGLE_APPLICATION_CREDENTIALS` | Ruta a la clave de la cuenta de servicio, **fuera del repositorio**. Puede omitirse en una VM de Google Cloud con cuenta de servicio asignada. |
| `JWT_SECRET` | **Obligatoria.** Clave aleatoria en Base64 de al menos 32 bytes. |
| `JWT_EXPIRATION_MS` | Duración del token (predeterminado `3600000`, 1 hora). |
| `JWT_REMEMBER_EXPIRATION_MS` | Duración con «Recordarme» (predeterminado `2592000000`, 30 días). |
| `BOOTSTRAP_ADMIN_NAME`, `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD`, `BOOTSTRAP_ADMIN_ROLE` | Crean el primer usuario si el correo no existe. Se requieren las cuatro o ninguna; usar `ADMIN` como rol. Retirar la contraseña del entorno después del primer arranque. |
| `PORT` | Puerto HTTP (predeterminado `8080`). |

Colecciones de Firestore: `users`, `clients`, `equipment`, `service_orders`, `diagnoses`, `repairs`. El ID de cada documento es el UUID del registro.

Las credenciales de Firebase/Google Cloud, `.env` y `backend/secrets/` están excluidos en `.gitignore`. **Nunca** se deben versionar claves, tokens ni contraseñas.

---

## Compilar y ejecutar

### Android (desde la raíz)

```powershell
.\gradlew.bat assembleDebug          # APK debug
.\gradlew.bat testDebugUnitTest      # pruebas unitarias JVM
```

APK generado: `app/build/outputs/apk/debug/app-debug.apk`. También se puede abrir el proyecto en Android Studio y ejecutar el módulo `app` en un emulador o dispositivo.

### Backend (desde `backend/`)

```powershell
$env:FIREBASE_PROJECT_ID='<id-del-proyecto>'
$env:GOOGLE_APPLICATION_CREDENTIALS='C:\ruta\fuera\del\repo\cuenta-servicio.json'
$env:JWT_SECRET='<clave-base64-de-32-bytes-o-mas>'
.\mvnw.cmd spring-boot:run
```

Otros comandos:

```powershell
.\mvnw.cmd test             # pruebas (usan un almacén en memoria, no se conectan a Firestore)
.\mvnw.cmd clean package    # genera target/tallertech-backend-0.0.1-SNAPSHOT.jar
java -jar target/tallertech-backend-0.0.1-SNAPSHOT.jar
```

En Linux/macOS usar `./gradlew` y `./mvnw`.

---

## API REST (resumen)

| Recurso | Endpoints |
|---|---|
| Auth | `POST /api/auth/login` (público, `?remember=true` opcional), `POST /api/auth/register` (público), `POST /api/auth/password-reset/request` y `/confirm` (públicos), `GET`/`PUT /api/auth/me`, `PUT /api/auth/me/password` |
| Clientes | `GET /api/clients[?since=]`, `GET /api/clients/{id}`, `POST`, `PUT /api/clients/{id}` |
| Equipos | `GET /api/equipment[?since=]`, `GET /api/equipment/{id}`, `GET /api/equipment/client/{clientId}`, `POST`, `PUT` |
| Órdenes | `GET /api/orders[?since=]`, `GET /api/orders/{id}`, `GET /api/orders/client/{clientId}`, `GET /api/orders/equipment/{equipmentId}`, `POST`, `PUT` |
| Diagnósticos | `GET /api/diagnoses[?since=]`, `GET /api/diagnoses/{id}`, `GET /api/diagnoses/order/{orderId}`, `POST`, `PUT` |
| Reparaciones | `GET /api/repairs[?since=]`, `GET /api/repairs/{id}`, `GET /api/repairs/order/{orderId}`, `POST`, `PUT` |
| Usuarios (ADMIN) | `GET /api/users`, `GET /api/users/{id}`, `POST`, `PUT /api/users/{id}`, `PUT /api/users/{id}/status`, `POST /api/users/{id}/reset-code` |
| Eventos | `GET /api/events` (SSE) |

Todo excepto los endpoints públicos exige `Authorization: Bearer <token>`. La eliminación se hace con `PUT` enviando `deletedAt`, y la restauración con `restore: true`. En `backend/postman/` hay una colección de Postman (creada en una etapa anterior; puede no cubrir los endpoints más recientes).

---

## Estructura del proyecto

### Android: `app/src/main/java/com/tallertech/app/`

```text
LoginActivity, LoginViewModel, MainActivity, TallerTechApplication
data/
├── local/          TallerTechDatabase (Room), consultas de búsqueda y modelos de detalle
│   ├── dao/        ClientDao, EquipmentDao, ServiceOrderDao, DiagnosisDao, RepairDao, UserDao
│   └── entity/     ClientEntity, EquipmentEntity, ServiceOrderEntity, DiagnosisEntity, RepairEntity, UserEntity
├── remote/         RetrofitClient, TallerTechApi, DTO, AuthInterceptor, sesión (TokenManager, CredentialStore)
├── repository/     Repositorios por módulo, eliminación lógica, estadísticas y RepositoryExecutor
└── sync/           SyncManager, SyncWorker, SyncCoordinator, SyncEngine, mappers, LastWriteWins
ui/
├── home/  clients/  equipment/  orders/  history/
├── profile/        Perfil y mapa del taller
├── sync/  users/
└── common/         Adaptadores, carga por bloques, diálogos, biometría, tema, ubicación del taller
```

### Backend: `backend/src/main/java/com/tallertech/backend/`

```text
config/        FirestoreConfig (Firebase Admin SDK)
controller/    Endpoints REST y SSE
dto/           Request/Response por recurso
entity/        Modelos de documento (User, Client, Equipment, ServiceOrder, Diagnosis, Repair)
repository/    Acceso a Firestore (DocumentStore, FirestoreDocumentStore)
security/      JWT, filtro de autenticación, SecurityConfig, usuario bootstrap
service/       Reglas de negocio, permisos, borrado lógico, LWW
exception/     Errores JSON centralizados
```

Relaciones: `Client → Equipment (clientId) → ServiceOrder (equipmentId, clientId) → Diagnosis / Repair (orderId)`.

---

## Notas para desarrolladores

- Mantener la arquitectura `Fragment → Repository → DAO → Room`. Las operaciones de Room se ejecutan fuera del hilo principal mediante `RepositoryExecutor`; los Fragments no consultan DAO directamente.
- Todo el código de la app es Java con vistas XML; no se usa Kotlin ni Jetpack Compose. Ver `AGENTS.md` para las reglas del proyecto.
- Cualquier cambio de esquema Room requiere subir la versión de `TallerTechDatabase` y añadir una migración explícita (no destructiva).
- La ubicación del taller está fija en `ui/common/WorkshopLocation.java`.
- Los permisos se validan en el backend aunque la app oculte botones; no confiar solo en la UI.
- `backend/README.md` y `ETAPA_3.md` contienen notas históricas de etapas anteriores (MariaDB/JPA, H2). La carpeta `backend/db/migrations/` pertenece a esa etapa y no se aplica con Firestore.
- Pendiente / no implementado: envío de correos, límite de peticiones (rate limiting) en registro y recuperación.

---

## Autor

Proyecto académico desarrollado para la asignatura **Desarrollo de Aplicaciones Móviles II**.
