# Canal Avuuna — backend

API del sitio del canal: enlaces oficiales, catálogo del canal principal de YouTube, clips de Twitch y relatos de
Avuuna. Java 25 +
Spring Boot 4 con el scaffold Clean Architecture de Bancolombia. Las reglas para
contribuir están en [AGENTS.md](AGENTS.md).

Estado: **en producción** (Railway). Incluye login del administrador con GitHub, enlaces oficiales, catálogo de
YouTube (videos, Shorts y listas), clips de Twitch, relatos con editor y programación, respaldos semanales y avisos en Discord
(capítulos, videos, Shorts, estrenos y directos de Twitch).

## Requisitos

- JDK 21+ para ejecutar Gradle (el código compila con Java 25: Gradle usa un JDK 25 instalado o el de la toolchain).
- Docker **solo** para las pruebas de integración (Testcontainers); sin Docker se omiten.

## Base de datos

Se usa un **proyecto propio de Supabase** (PostgreSQL). Un esquema por módulo
(`identity`, `links`, `youtube`, `stories`, `discord`, `twitch`); el historial de Flyway vive en `identity`. **No actives nunca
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
| `GET /api/public/clips/info` | público | Clips de Twitch: canal, cuántos se muestran, última sincronización |
| `GET /api/public/clips?order=popular\|recent&page=0&size=24` | público | Clips paginados, sin los ocultos (por defecto, los más vistos) |
| `GET /api/admin/clips/status` · `POST /api/admin/clips/sync` | admin | Estado de los clips · sincronizar ahora (1 min entre corridas) |
| `PUT /api/admin/clips/channel/{login}` · `DELETE /api/admin/clips/channel` | admin | Canal de Twitch de los clips (sincroniza al conectar) · quitarlo |
| `GET /api/admin/clips?order=&page=&size=` · `PUT /api/admin/clips/{clipId}/hidden` | admin | Todos los clips, ocultos incluidos · `{ "hidden": true }` oculta uno del sitio |
| `PUT /api/admin/links/order` | admin | Nuevo orden: `{ "ids": [...] }` con todos los ids exactamente una vez (si no, 409 `LNK-0409`) |
| `GET /api/public/stories[?locale=en]` | público | Relatos con algo publicado: totales y fecha del último capítulo (caché 60 s) |
| `GET /api/public/stories/{storySlug}[?locale=en]` | público | Un relato con sus libros y capítulos publicados en orden de lectura |
| `GET /api/public/stories/{storySlug}/{bookSlug}/{chapterSlug}[?locale=en]` | público | Un capítulo publicado con anterior/siguiente dentro del relato; borradores y programados dan 404. Con `locale=en`, la adaptación al inglés publicada o, si no la hay, el original español (`locale: "es"`); siempre trae `locale` y `availableLocales` |
| `GET /api/admin/stories` | admin | Todos los relatos con sus libros y capítulos y su estado (borrador, programado, publicado) |
| `POST /api/admin/stories`, `PUT/DELETE /api/admin/stories/{storyId}`, `PUT /api/admin/stories/order` | admin | Relatos (solo se borran vacíos) |
| `POST /api/admin/stories/{storyId}/books`, `PUT /api/admin/stories/{storyId}/books/order` | admin | Crea y ordena libros (un prólogo y un epílogo como máximo por relato; 409 `STY-0459`) |
| `PUT/DELETE /api/admin/books/{bookId}` | admin | Edita o borra un libro (solo vacío) |
| `GET /api/admin/stories/{storyId}/export` | admin | El relato entero en Markdown (borradores y programados marcados) |
| `GET /api/admin/backups` · `POST /api/admin/backups` | admin | Respaldos guardados (`configured=false` sin Supabase) · guardar uno ahora |
| `GET /api/admin/backups/now` · `GET /api/admin/backups/{name}` | admin | Descargar un respaldo JSON al momento · uno guardado |
| `GET /share/{storySlug}[/{bookSlug}/{chapterSlug}][?lang=en]` | público | HTML con Open Graph para compartir; redirige al lector del front. Con `lang=en`, en inglés (lo traducido y publicado; lo demás en español), con `hreflang` |
| `GET /sitemap.xml` | público | Páginas públicas del front (videos, clips, relatos y capítulos publicados), con alternativas `hreflang` es/en para relatos y capítulos con inglés publicado |
| `POST /api/admin/books/{bookId}/chapters`, `PUT /api/admin/books/{bookId}/chapters/order` | admin | Crea (como borrador) y ordena capítulos |
| `GET/PUT/DELETE /api/admin/chapters/{chapterId}` | admin | Lee, guarda (con `version`; 409 si cambió en otro lado) o borra un capítulo |
| `PUT /api/admin/chapters/{chapterId}/publication` | admin | `{ "mode": "DRAFT" \| "NOW" \| "SCHEDULE", "publishAt": "ISO-8601" }` |
| `GET /api/admin/adaptations/settings` | admin | Si la IA está configurada, proveedor, modelo, idiomas, límite diario y si hay precios |
| `GET /api/admin/chapters/{chapterId}/adaptations` | admin | Adaptaciones del capítulo (una por idioma) con su estado derivado |
| `POST /api/admin/chapters/{chapterId}/adaptations` | admin | `{ "locale": "en", "reuseUnchanged": true }`: pide una generación (202; en segundo plano). Si ya hay una en curso devuelve esa |
| `POST /api/admin/chapters/{chapterId}/adaptation-drafts` | admin | `{ "locale": "en" }`: primer borrador manual (sin IA) |
| `GET /api/admin/adaptations/{id}` · `GET …/{id}/source` | admin | Estado, vigente, publicada, propuestas y última generación · el original actual |
| `POST /api/admin/adaptations/{id}/generations` · `GET …/{id}/generations` | admin | Regenerar (202) · historial de generaciones con modelo, tokens y coste |
| `GET /api/admin/adaptation-generations/{generationId}` | admin | Progreso de una generación |
| `GET /api/admin/adaptations/{id}/revisions` · `POST …/{id}/revisions` | admin | Historial de versiones · borrador manual (`{ "baseRevisionId" }` opcional) |
| `GET/PUT /api/admin/adaptation-revisions/{revisionId}` | admin | Lee · edita una propuesta (`title`, `content`, `editVersion`; 409 si cambió) |
| `POST /api/admin/adaptation-revisions/{revisionId}/approve` · `…/discard` | admin | Aprobar (`editVersion`, `lockVersion`; no publica) · descartar (queda en el historial) |
| `POST /api/admin/adaptations/{id}/publish` · `…/unpublish` | admin | `{ "lockVersion" }`: publica la vigente aprobada · la retira |
| `GET /api/admin/stories/{storyId}/adaptation-costs?locale=en` | admin | Costes por capítulo y proyección para lo que falta |
| `GET /api/admin/adaptation-history[?from=&to=&status=&model=]` | admin | Historial de todas las generaciones con IA (capítulos y títulos): modelo, llamadas, tokens, coste y errores, con totales. `from`/`to` ISO-8601 (por defecto, 30 días; máx. 366) |
| `GET /api/admin/stories/{storyId}/title-adaptations?locale=en` | admin | Título y descripción del relato y sus libros en inglés: original, propuesta, publicado y generaciones (coste) |
| `POST /api/admin/title-adaptations/{story\|book}/{id}/{locale}/generate` | admin | La IA propone título y descripción (no publica; registra modelo, tokens y coste; cuenta para el límite diario) |
| `PUT …/{story\|book}/{id}/{locale}/proposal` · `POST …/publish` · `…/discard` · `…/unpublish` | admin | Propuesta a mano (`title`, `description`, `lockVersion`) · publicar · descartar · retirar (`{ "lockVersion" }`; 409 si cambió) |
| `GET/POST /api/admin/adaptation-glossary`, `PUT/DELETE …/{termId}` | admin | Glosario de términos |
| `GET/PUT /api/admin/adaptation-style-guides/{locale}` | admin | Guía de estilo (`version`; 409 si cambió) |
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
| `DISCORD_CLIENT_ID` / `DISCORD_CLIENT_SECRET` | opcional: aplicación de Discord para conectar los canales de anuncios desde el panel (el secreto es secreto; ver "Anuncios en Discord") |
| `TWITCH_CLIENT_ID` / `TWITCH_CLIENT_SECRET` | opcional: aplicación de Twitch para anunciar los directos (el secreto es secreto; ver "Directos de Twitch") |
| `OPENAI_API_KEY` | opcional: clave de la API de OpenAI para las adaptaciones al inglés (secreta; sin ella, la IA queda desactivada) |
| `OPENAI_MODEL` · `OPENAI_TIMEOUT` | opcional: modelo (por defecto `gpt-4.1`) · tiempo máximo por llamada (por defecto `PT5M`) |
| `ADAPTATION_INPUT_PRICE_PER_MILLION` · `ADAPTATION_OUTPUT_PRICE_PER_MILLION` | opcional: USD por millón de tokens de entrada/salida del modelo elegido, para el coste estimado (sin ellos, 0) |
| `ADAPTATION_MAX_GENERATIONS_PER_DAY` · `ADAPTATION_MAX_SOURCE_CHARACTERS` · `ADAPTATION_CHUNK_CHARACTERS` · `ADAPTATION_MAX_OUTPUT_TOKENS` | opcional: límites (30 por 24 h · 200 000 caracteres · 12 000 por llamada · 16 000 tokens de salida) |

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

El back anuncia en Discord, cada cosa en su canal (se conectan desde el panel, `/admin/discord`):

| Canal | Qué anuncia |
| --- | --- |
| Capítulos | un capítulo cuando sale (llega su hora programada o se publica "ahora"), con el enlace `/share/...` que Discord despliega con título, extracto e imagen. Si salen a la vez varios capítulos del mismo libro, van en un solo mensaje con la lista (plantilla "Varios capítulos a la vez") |
| YouTube | videos y Shorts nuevos, y los estrenos (premieres) **cuando empiezan** |
| Directos de Twitch | cuando empieza un directo en Twitch (al terminar no se anuncia nada): el texto del panel y una tarjeta con la foto del canal, el título enlazado, categoría, espectadores, captura del directo y un botón "Ver directo" |

Los textos se editan en el panel (pestaña **Mensajes**), con variables como `{titulo}` o `{enlace}` (obligatoria: es lo
que Discord despliega con la vista previa; en los directos es opcional, porque la tarjeta ya enlaza al canal). Ahí también se elige a quién menciona cada tipo de aviso: nadie, un rol,
`@everyone` o `@here`. Una mención escrita a mano en el texto o en un título nunca notifica a nadie; solo la elegida.
"Enviar prueba" publica el mensaje con el contenido más reciente (último capítulo publicado, último video o Short del catálogo, canal de Twitch conectado) o, si aún no hay, con datos de ejemplo; la mención se ve pero no notifica.

El back solo necesita una aplicación de Discord, una vez:

1. [Discord Developer Portal](https://discord.com/developers/applications) → **New Application** (p. ej.
   "Avuuna & Náiluj"). Su nombre e icono son los que verá quien autorice la conexión. No hace falta bot.
2. En **OAuth2**: copia el **Client ID** y genera el **Client Secret**. En **Redirects** añade
   `<PUBLIC_URL>/api/admin/discord/callback` (producción: `https://<dominio-del-front>/api/admin/discord/callback`, que
   pasa por el proxy de Vercel; local: `http://localhost:8080/api/admin/discord/callback`).
3. Pon `DISCORD_CLIENT_ID` y `DISCORD_CLIENT_SECRET` en `.env` / Railway. El secreto es **secreto**.
4. En el panel, **Discord → Conectar** en cada canal: Discord te pide el servidor y el canal (necesitas permiso de
   gestionar webhooks ahí) y crea un webhook en ese canal. Desde el panel también puedes enviar un mensaje de prueba,
   cambiar de canal o desconectar (borra el webhook).

Los webhooks quedan en `discord.webhook` (uno por tipo) y los textos en `discord.message_template`. El token de un
webhook permite escribir en el canal: nunca sale por la API, no entra en los respaldos ni en los logs.

Cómo funciona:

- **Capítulos**: un job revisa cada minuto los capítulos con `publish_at <= now` aún no anunciados
  (`stories.chapter.announced_at`), los anuncia en orden y los marca. Llegan como mucho ~1 minuto tarde. Un capítulo se
  anuncia una sola vez: despublicarlo y volver a publicarlo no lo anuncia de nuevo.
- **YouTube**: un job mira cada 2 minutos los últimos 10 videos subidos (unas 2 unidades de cuota por pasada, ~1500 al
  día de las 10 000 gratuitas). Cada video se anuncia una sola vez (`youtube.upload_announcement`). Un estreno
  programado queda pendiente y se anuncia cuando YouTube lo marca "en directo"; si el back estaba apagado justo
  entonces, se anuncia como video nuevo. Los Shorts se distinguen preguntándole a youtube.com (como el catálogo). Los
  directos de YouTube no se anuncian. La primera vez solo registra lo que ya existe, sin anunciarlo.
  `YOUTUBE_ANNOUNCEMENTS_ENABLED=false` apaga el job.
- **Twitch**: Twitch avisa al back al instante (ver "Directos de Twitch").
- Si Discord falla, el aviso queda pendiente y se reintenta en la siguiente pasada; el error se ve en el panel (p. ej.
  si alguien borró el webhook en Discord: hay que reconectar). Como mucho 5 anuncios por pasada (límite del webhook).
- Si el back estuvo apagado, al volver anuncia lo que salió mientras tanto, salvo lo que tenga más de 2 días: eso se
  descarta sin anunciar (pasa igual si conectas un canal cuando ya hay contenido publicado).
- Sin canal conectado no se anuncia nada de ese tipo. `DISCORD_ANNOUNCEMENTS_ENABLED=false` apaga el job de capítulos.

### Directos de Twitch

Twitch avisa al back (EventSub, `stream.online`) en cuanto empieza un directo; el back espera un rato (por defecto
un minuto, para que Twitch ya tenga el título, la categoría y la captura del directo) y lo anuncia. La espera se cambia
en el panel, en la tarjeta de Twitch del canal de directos (de 0 a 10 minutos). No hace falta que autorices nada con tu cuenta de streamer: el
back usa un token de aplicación y solo lee datos públicos.

1. En [dev.twitch.tv/console](https://dev.twitch.tv/console) (tu cuenta de Twitch necesita la verificación en dos
   pasos activada) → **Register Your Application**: un nombre cualquiera, **OAuth Redirect URL** `http://localhost`
   (no se usa), categoría *Website Integration*, tipo de cliente **Confidential**.
2. En **Manage**: copia el **Client ID** y genera un **Client Secret** ("New Secret").
3. Pon `TWITCH_CLIENT_ID` y `TWITCH_CLIENT_SECRET` en `.env` / Railway. El secreto es **secreto**.
4. En el panel, **Discord → Directos de Twitch**: conecta el canal de Discord y escribe el nombre de tu canal de Twitch
   (como en `twitch.tv/nombre`). El estado pasa de "Verificando" a "Activo" en unos segundos.

Twitch envía los avisos a `<PUBLIC_URL>/api/public/twitch/eventsub` (en producción pasa por el proxy de Vercel, como
el resto de `/api`); debe ser HTTPS, así que en local no llegan. Cada aviso va firmado con un secreto propio de la
suscripción (`twitch.subscription`, nunca sale por la API ni entra en los respaldos); los que no traen la firma correcta
se rechazan. Si Twitch da de baja la suscripción (p. ej. el back estuvo caído mucho tiempo), el back la vuelve a crear
en la siguiente revisión (cada hora y al arrancar).

## Clips de Twitch

La página `/clips` del front muestra los clips del canal de Twitch, copiados a la base (`twitch.clip`). Usa la misma
aplicación de Twitch que los directos (`TWITCH_CLIENT_ID` / `TWITCH_CLIENT_SECRET`); no hace falta nada más.

- El canal (`twitch.channel`) se elige en el panel, en **Clips**. Al conectar los directos, si los clips aún no tenían
  canal, toman ese. Es independiente: desconectar los avisos de directo no quita los clips.
- Se sincroniza poco después de arrancar, cada 3 horas (`app.twitch.clips-sync-interval`) y con "Sincronizar ahora".
  Cada vez se recorren todos los clips (Twitch los da por vistas, no por fecha, así que se piden por intervalos de 120
  días desde 2016): se actualizan las vistas y desaparecen los borrados en Twitch. Si Twitch falla, no se toca lo
  guardado y el error se ve en el panel.
- Cualquier espectador puede crear un clip: desde el panel se puede **ocultar** cada uno. Los ocultos se guardan aparte
  (`twitch.hidden_clip`), así que siguen ocultos aunque el clip desaparezca y vuelva, y entran en los respaldos.

## Sincronización con un manuscrito

Desde el panel (Relatos → «Sincronizar con documento», o «Importar documento» para un relato nuevo) se sube el
manuscrito completo en `.docx` o `.pdf` (mejor el `.docx`, que conserva estilos; el PDF debe tener texto
seleccionable, no escaneado). El navegador lo lee y lo envía por partes; el back lo valida de nuevo, detecta
prólogo, libros, capítulos y epílogo, y lo compara con el sitio. El administrador revisa cada capítulo (nuevo,
modificado, sin cambios, ausente o conflicto), compara el texto lado a lado, resuelve los conflictos y aplica.

- **Nunca** se borra nada, ni se publica, ni se cambian fechas de publicación o anuncios. Los capítulos nuevos
  quedan en borrador al final de su libro; los ausentes solo se informan.
- **Orden:** si el orden del documento no coincide con el del sitio, la revisión muestra el orden actual y el
  propuesto. Solo se reorganiza si el administrador lo acepta expresamente (desactivado por defecto); entonces los
  capítulos nuevos también van en su lugar del documento. Lo que el documento no trae, o se excluyó, no se mueve; los
  capítulos no cambian de libro y el prólogo y el epílogo no se mueven.
- **Historial e informes:** cada sincronización aplicada queda en el historial del relato con su informe, que se
  puede descargar (CSV).
- **Marcadores:** después de aplicar, el panel puede descargar una copia del `.docx` con un marcador invisible de
  Word en el título de cada capítulo (`ca-<id>`). Con esa copia, las próximas sincronizaciones reconocen cada capítulo
  aunque cambie su título o su texto. El archivo no sale del navegador.
- Si el relato cambia entre el análisis y la aplicación (otra edición, un capítulo nuevo, un reordenamiento o una
  publicación), no se aplica nada (409) y hay que volver a analizar.
- En un PDF, los párrafos se reconstruyen por la posición de las líneas, los encabezados se reconocen por el índice
  (marcadores) del PDF y el tamaño de letra, y se quitan cabeceras, pies y números de página repetidos.
- Límites y umbrales en `application.yaml` (`app.sync.*`, incluido `max-pages` para PDF). Lo subido se borra al aplicar, al cancelar o al vencer la
  sesión.

## Adaptaciones al inglés (IA)

El español es siempre el original; el inglés es una adaptación de cada capítulo, con versiones (no se duplican libros
ni capítulos). Desde el editor del capítulo, «Adaptación al inglés»:

- **Generar** crea una **propuesta**: nunca cambia el español ni sustituye la versión vigente. Corre en segundo plano
  (concurrencia 2; las pendientes se retoman al reiniciar y las que estaban en curso quedan fallidas). Una petición
  repetida mientras hay otra en curso devuelve la misma; hay un límite diario.
- **Revisar** en la vista bilingüe (español de referencia, inglés editable), con diferencias entre versiones en
  inglés y entre versiones del original. **Aprobar** la convierte en vigente (no publica); **publicar** es otro paso.
- Si el español cambia, el inglés publicado no se toca: la adaptación queda **desactualizada** (los lectores ven un
  aviso) hasta aprobar y publicar una nueva. Al regenerar se reutilizan los párrafos cuyo original no cambió, con
  sus correcciones editoriales, y solo se envía a la IA lo nuevo.
- Cada generación registra **proveedor, modelo que respondió, tokens de entrada y salida, palabras y coste estimado**
  (con los precios `ADAPTATION_*_PRICE_PER_MILLION`; consúltalos en la página de precios de OpenAI para el modelo
  elegido). «Costes de adaptación» (página del relato) suma por capítulo y proyecta lo que costaría el resto con el
  coste medio por palabra observado: adapta unos capítulos de muestra antes de traducir toda la obra.
- Glosario y guía de estilo se editan en el panel (Relatos → «Glosario y guía de estilo») y viven en la base
  (esquema `adaptation`, V15, con unos términos y una guía de ejemplo para revisar).
- **Títulos y descripciones** del relato y de sus libros: «Títulos en inglés» (página del relato). La IA propone
  (una llamada corta, sin cola, con el mismo registro de coste y el mismo límite diario), el administrador corrige y
  **publica**. Esquema `adaptation`, V16 (`metadata_adaptation`, `metadata_generation`).
- **Lectura pública**: el idioma del contenido lo decide solo el selector ES|EN del sitio, que lo envía como
  `?locale=en` (en la URL, para que cada idioma tenga su entrada en las cachés). Lo que no esté traducido y publicado
  (título de relato o libro, descripción, capítulo) se devuelve en el original español, campo a campo, con su
  `locale`: nunca un error por el idioma. Los enlaces `/share/...?lang=en` y el sitemap llevan al front con
  `?lang=en`, que pone ese selector.
- **Historial de IA** (Relatos → «Historial de IA»): todas las generaciones de un periodo, filtrables por estado y
  modelo. Cada generación de capítulo suma sus llamadas (una por bloque y los reintentos); los prompts no se guardan.
- Si la IA omite o estropea algún fragmento de un bloque, se aceptan los demás y solo se vuelven a pedir esos (cada
  llamada que no completa el bloque cuenta como intento, máx. 3). Los fragmentos sin letras (`***`, `…`) se copian tal
  cual, sin la IA.
- Las pruebas nunca llaman a OpenAI (proveedor simulado y un servidor HTTP local).

## Respaldos

- Formato `avuuna-backup` v1 (JSON legible): enlaces, relatos, libros, capítulos con su texto (Tiptap como JSON, también
  borradores), el registro de imágenes y los ids de los clips de Twitch ocultos (`hiddenClips`). El catálogo de YouTube
  y los clips no entran: se recuperan sincronizando.
- Cada domingo 08:00 UTC (`BACKUP_CRON`) y al arrancar si el último tiene más de 7 días, se guarda uno en el bucket
  **privado** `backups` de Supabase Storage (`SUPABASE_BACKUP_BUCKET`), creado automáticamente. Se conservan 12.
- Las imágenes ya viven en Supabase Storage y no se copian; el respaldo guarda sus URLs.
- Restaurar es manual (no hay endpoint): el JSON tiene las mismas columnas que las tablas. El respaldo no guarda
  `announced_at`: al restaurar, márcalo en los capítulos ya publicados
  (`update stories.chapter set announced_at = publish_at where publish_at <= now()`) o se volverían a anunciar los de
  los últimos 2 días.
