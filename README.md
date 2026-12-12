# Canal Avuuna — backend

API del sitio del canal: enlaces oficiales, catálogo del canal principal de YouTube y relatos de Avuuna. Java 25 +
Spring Boot 4 con el scaffold Clean Architecture de Bancolombia (misma arquitectura que DocFlow). Las reglas para
contribuir están en [AGENTS.md](AGENTS.md).

Estado: **fase 1** — esqueleto, esquema `identity`, login del administrador con GitHub, despliegue en Railway.

## Requisitos

- JDK 21+ para ejecutar Gradle (el código compila con Java 25: Gradle usa un JDK 25 instalado o el de la toolchain).
- Docker **solo** para las pruebas de integración (Testcontainers); sin Docker se omiten.

## Base de datos

Se usa un **proyecto propio de Supabase** (PostgreSQL), distinto del de DocFlow. Un esquema por módulo
(`identity`, `links`, `youtube`, `stories`); el historial de Flyway vive en `identity`. **No actives nunca
`baseline-on-migrate`.**

Ojo: la base es la misma para local y producción, así que una migración que corre en local ya quedó aplicada en la
base real. Las migraciones deben ser aditivas.

`docker-compose.yml` queda como alternativa si algún día quieres una base local desechable.

## Ejecutar en local

1. Crea la **OAuth App de desarrollo** en GitHub → *Settings → Developer settings → OAuth Apps → New OAuth App*:
   - Homepage URL: `http://localhost:9000`
   - Authorization callback URL: `http://localhost:8080/login/oauth2/code/github`
2. Copia `.env.example` a `.env` y rellena `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`, `AUTH_JWT_SECRET` y
   `ADMIN_ALLOWED_GITHUB_IDS` (tu id numérico: `https://api.github.com/users/<tu-login>` → campo `id`).
3. `./gradlew :app-service:bootRun` (o `MainApplication` desde IntelliJ)
4. Abre `http://localhost:8080/oauth2/authorization/github`. Al volver, el navegador queda con la cookie `ca_session`
   y se redirige a `FRONTEND_URL/admin` (el front todavía no existe: un 404 ahí es normal). Comprueba la sesión con
   `http://localhost:8080/api/admin/me`.

## Pruebas

```
./gradlew build
```

Las pruebas de integración (`AdminSessionIntegrationTest`) levantan PostgreSQL con Testcontainers: sin Docker se
omiten.

## Endpoints

| Método y ruta | Acceso | Uso |
|---|---|---|
| `GET /actuator/health` | público | Health check (Railway) |
| `GET /oauth2/authorization/github` | público | Inicia el login con GitHub |
| `GET /login/oauth2/code/github` | público | Callback de GitHub (lo maneja Spring) |
| `GET /api/admin/me` | admin | Perfil del administrador |
| `POST /api/admin/logout` | público | Borra la cookie de sesión |
| `GET /api/public/links` | público | Enlaces visibles, en orden (caché 60 s) |
| `GET /api/admin/links` | admin | Todos los enlaces, ocultos incluidos |
| `POST /api/admin/links` | admin | Crea un enlace al final de la lista |
| `PUT /api/admin/links/{linkId}` | admin | Edita un enlace (plataforma, nombre, URL https, descripción, visible) |
| `DELETE /api/admin/links/{linkId}` | admin | Borra un enlace |
| `GET /api/public/youtube` | público | Resumen: enlace al canal, totales, última sincronización |
| `GET /api/public/videos?kind=video\|short&order=newest\|oldest&page=0&size=24` | público | Catálogo paginado en orden cronológico |
| `GET /api/public/playlists` | público | Playlists con al menos un video |
| `GET /api/public/playlists/{playlistId}` | público | Una playlist con sus videos en el orden de YouTube |
| `GET /api/admin/youtube/status` | admin | Configuración, corrida en curso o última, totales |
| `POST /api/admin/youtube/sync` | admin | Sincroniza ahora (202; en segundo plano, 1 min entre corridas) |
| `PUT /api/admin/links/order` | admin | Nuevo orden: `{ "ids": [...] }` con todos los ids exactamente una vez (si no, 409 `LNK-0409`) |
| `GET /api/public/stories` | público | Relatos con algo publicado: totales y fecha del último capítulo (caché 60 s) |
| `GET /api/public/stories/{storySlug}` | público | Un relato con sus libros y capítulos publicados en orden de lectura |
| `GET /api/public/stories/{storySlug}/{bookSlug}/{chapterSlug}` | público | Un capítulo publicado con anterior/siguiente dentro del relato; borradores y programados dan 404 |
| `GET /api/admin/stories` | admin | Todos los relatos con sus libros y capítulos y su estado (borrador, programado, publicado) |
| `POST /api/admin/stories`, `PUT/DELETE /api/admin/stories/{storyId}`, `PUT /api/admin/stories/order` | admin | Relatos (solo se borran vacíos) |
| `POST /api/admin/stories/{storyId}/books`, `PUT /api/admin/stories/{storyId}/books/order` | admin | Crea y ordena libros (un prólogo y un epílogo como máximo por relato; 409 `STY-0459`) |
| `PUT/DELETE /api/admin/books/{bookId}` | admin | Edita o borra un libro (solo vacío) |
| `GET /api/admin/stories/{storyId}/export` | admin | El relato entero en Markdown (borradores y programados marcados) |
| `GET /api/admin/backups` · `POST /api/admin/backups` | admin | Respaldos guardados (`configured=false` sin Supabase) · guardar uno ahora |
| `GET /api/admin/backups/now` · `GET /api/admin/backups/{name}` | admin | Descargar un respaldo JSON al momento · uno guardado |
| `GET /share/{storySlug}[/{bookSlug}/{chapterSlug}]` | público | HTML con Open Graph para compartir; redirige al lector del front |
| `GET /sitemap.xml` | público | Páginas públicas del front (relatos y capítulos publicados) |
| `POST /api/admin/books/{bookId}/chapters`, `PUT /api/admin/books/{bookId}/chapters/order` | admin | Crea (como borrador) y ordena capítulos |
| `GET/PUT/DELETE /api/admin/chapters/{chapterId}` | admin | Lee, guarda (con `version`; 409 si cambió en otro lado) o borra un capítulo |
| `PUT /api/admin/chapters/{chapterId}/publication` | admin | `{ "mode": "DRAFT" \| "NOW" \| "SCHEDULE", "publishAt": "ISO-8601" }` |
| `POST /api/admin/images` | admin | Sube una imagen (multipart `file`; JPEG/PNG/WebP/GIF, máx. 5 MB) a Supabase Storage y devuelve su URL |

Respuestas con el sobre `{ code, message, data }`; mensajes en inglés o en español según `Accept-Language`.

## Imágenes de los relatos (Supabase Storage)

1. En Supabase: **Project Settings → Data API** copia la *Project URL* (`https://xxxx.supabase.co`) a `SUPABASE_URL`.
2. **Project Settings → API Keys**: copia la clave **secret** (`sb_secret_...`; o la antigua `service_role`) a
   `SUPABASE_SERVICE_KEY`. Es secreta y salta las políticas RLS: solo en `.env` y en Railway.
3. Reinicia el back. La primera imagen crea el bucket público `story-images` (límite 5 MB y solo tipos de imagen).

El formato se detecta por los bytes (no por el nombre) y el nombre del archivo lo pone el servidor. Los capítulos solo
aceptan imágenes de ese bucket. Las imágenes que quites de un capítulo siguen en el bucket (tabla `stories.image`).

## Despliegue en Railway

1. **Proyecto**: crea un proyecto en Railway (la base es la de Supabase; no hace falta el PostgreSQL de Railway).
2. **Servicio**: añade un servicio desde este repositorio, rama `dev` (la única rama; protegida, solo se cambia por PR). `railway.json` indica construir el
   `Dockerfile` y usar `/actuator/health` como health check. Genera un dominio público (Settings → Networking).
3. **OAuth App de producción** en GitHub, con callback `https://<dominio-del-back>/login/oauth2/code/github`.
4. **Variables** del servicio (nunca en el repositorio):

| Variable | Valor |
|---|---|
| `DB_URL` | `jdbc:postgresql://<host>.pooler.supabase.com:5432/postgres?sslmode=require` |
| `DB_USERNAME` / `DB_PASSWORD` | los de Supabase (los mismos que usas en local) |
| `AUTH_JWT_SECRET` | 32+ caracteres aleatorios (`openssl rand -base64 48`) |
| `GITHUB_CLIENT_ID` / `GITHUB_CLIENT_SECRET` | de la OAuth App de producción |
| `ADMIN_ALLOWED_GITHUB_IDS` | tu id numérico de GitHub |
| `PUBLIC_URL` | `https://<dominio-del-back>` |
| `FRONTEND_URL` | `https://<dominio-del-front>` |
| `CORS_ALLOWED_ORIGINS` | `https://<dominio-del-front>` |
| `SESSION_COOKIE_SECURE` | `true` |
| `SESSION_COOKIE_SAMESITE` | `Lax` con dominio propio compartido; `None` si front y back están en dominios distintos |
| `SESSION_COOKIE_DOMAIN` | opcional: dominio raíz compartido, p. ej. `canalavuuna.com` |
| `YOUTUBE_API_KEY` | clave de la YouTube Data API v3 (ver abajo) |
| `YOUTUBE_CHANNEL_ID` | id del canal principal (`UC...`) |
| `YOUTUBE_SYNC_CRON` | opcional, por defecto `0 0 9 * * *` (09:00 UTC, 04:00 en Colombia) |
| `SUPABASE_URL` | URL del proyecto de Supabase, para las imágenes de los relatos |
| `SUPABASE_SERVICE_KEY` | clave secreta de Supabase (secreta; ver "Imágenes de los relatos") |
| `DISCORD_CHAPTERS_WEBHOOK_URL` | opcional: webhook del canal de Discord donde se anuncian los capítulos (secreta; ver "Anuncios en Discord") |
| `DISCORD_CHAPTERS_ROLE_ID` | opcional: id de un rol a mencionar en cada anuncio |

La imagen arranca con el perfil `prod`, que se niega a iniciar si falta alguna de estas condiciones (secreto corto,
cookie sin `Secure`, lista de permitidos vacía, URLs sin https o credenciales de GitHub vacías).

### YouTube

1. En [Google Cloud Console](https://console.cloud.google.com/) crea un proyecto, habilita **YouTube Data API v3** y
   en *Credenciales* crea una **clave de API**. Restríngela a *YouTube Data API v3* (restricción de API). La cuota
   gratuita es de 10 000 unidades al día; una sincronización usa unas decenas.
2. El id del canal (`UC...`) está en <https://www.youtube.com/account_advanced>.
3. Pon ambos en `.env` (local) y en las variables de Railway. Al arrancar, si nunca se ha sincronizado, se hace una
   primera sincronización; después, una al día y cuando la pidas desde el panel (`/admin/youtube`).

Solo se copian videos y playlists **públicos** del canal principal. El canal secundario se muestra como un enlace
(módulo de enlaces).

### Sobre la cookie y el dominio

Si el front queda en `*.pages.dev` y el back en `*.up.railway.app`, son **sitios distintos**: la cookie necesita
`SameSite=None` y algunos navegadores (Safari, y Chrome con cookies de terceros bloqueadas) no la envían, así que el
login no funcionaría ahí. Con un **dominio propio** (`canalavuuna.com` para el front y `api.canalavuuna.com` para el
back) la cookie es del mismo sitio y basta `SameSite=Lax`. Recomendado antes de usar el panel en producción.

## Anuncios en Discord

Cuando un capítulo sale (llega su hora programada o se publica "ahora"), el back lo anuncia en un canal de Discord con
el enlace `/share/...`, que Discord despliega con el título, el extracto y la imagen del capítulo.

1. En Discord: **Ajustes del canal → Integraciones → Webhooks → Nuevo webhook**. Ponle nombre y avatar (son los que
   verá el canal) y **Copiar URL del webhook**.
2. Pon la URL en `DISCORD_CHAPTERS_WEBHOOK_URL` (`.env` en local, variables de Railway en producción). Es **secreta**:
   quien la tenga puede escribir en el canal. Si se filtra, bórrala en Discord y crea otra.
3. Opcional: para mencionar a un rol (p. ej. "Lectores") en cada anuncio, activa el modo desarrollador de Discord
   (Ajustes → Avanzado), haz clic derecho sobre el rol → **Copiar ID**, y ponlo en `DISCORD_CHAPTERS_ROLE_ID`. Ningún
   otro `@` de un título notifica a nadie.

Cómo funciona:

- Un job revisa cada minuto los capítulos con `publish_at <= now` aún no anunciados (`stories.chapter.announced_at`),
  los anuncia en orden y los marca. Llegan como mucho ~1 minuto tarde.
- Si Discord falla, el capítulo queda pendiente y se reintenta al minuto siguiente. Como mucho 5 anuncios por minuto
  (límite del webhook).
- Si el back estuvo apagado, al volver anuncia lo que salió mientras tanto, salvo lo que tenga más de 2 días: eso se
  marca sin anunciar (pasa igual si configuras el webhook cuando ya hay capítulos publicados).
- Un capítulo se anuncia una sola vez: despublicarlo y volver a publicarlo no lo anuncia de nuevo.
- Sin webhook no se anuncia nada. `DISCORD_ANNOUNCEMENTS_ENABLED=false` lo apaga sin borrar la URL.

## Respaldos

- Formato `avuuna-backup` v1 (JSON legible): enlaces, relatos, libros, capítulos con su texto (Tiptap como JSON, también
  borradores) y el registro de imágenes. El catálogo de YouTube no entra: se recupera sincronizando.
- Cada domingo 08:00 UTC (`BACKUP_CRON`) y al arrancar si el último tiene más de 7 días, se guarda uno en el bucket
  **privado** `backups` de Supabase Storage (`SUPABASE_BACKUP_BUCKET`), creado automáticamente. Se conservan 12.
- Las imágenes ya viven en Supabase Storage y no se copian; el respaldo guarda sus URLs.
- Restaurar es manual (no hay endpoint): el JSON tiene las mismas columnas que las tablas. El respaldo no guarda
  `announced_at`: al restaurar, márcalo en los capítulos ya publicados
  (`update stories.chapter set announced_at = publish_at where publish_at <= now()`) o se volverían a anunciar los de
  los últimos 2 días.
