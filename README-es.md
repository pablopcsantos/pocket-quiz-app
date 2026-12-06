# PocketQuiz — estudio con preguntas sin conexión

*Otros idiomas: [Português](README.md) · [English](README-en.md)*

**PocketQuiz** es una aplicación nativa para Android destinada a estudiar y practicar preguntas de opción múltiple de distintas materias, exámenes y áreas del conocimiento. Está desarrollada con **Kotlin, Jetpack Compose y SQLite**, y funciona **sin conexión a Internet**.

> **Principio de funcionamiento:** estudiar no requiere cuenta, inicio de sesión, servidor, sincronización ni acceso a Internet. El APK incluye **un banco de demostración HRPP 2024**, que se importa en la primera apertura si la biblioteca está vacía. **Los demás bancos son proporcionados e importados por el usuario** desde archivos locales. La aplicación no busca ni descarga bancos automáticamente.

## Identidad de PocketQuiz e idiomas

PocketQuiz todavía no se ha publicado. Su identidad pública e interna coincide: identificador y namespace `br.com.pocketquiz`, base SQLite `pocketquiz.db` y formato de copia JSON `pocketquiz_backup_v1`. No se necesita migrar instalaciones públicas. Los archivos exportados utilizan `pocketquiz-backup-`.

Los nombres de los archivos importados se muestran **sin la extensión**, y los guiones (`-`) aparecen con espacios (` - `). La edición y eliminación de bancos se realiza en **Configuración → Gestionar bancos de preguntas**, con confirmación antes de eliminar.

La interfaz está disponible en **portugués, inglés y español** desde **Configuración → Idioma**. La elección persiste tras reiniciar; las preguntas y comentarios importados no se traducen.

Para actualizar APKs de prueba sin desinstalar, ambos deben compartir el certificado de firma; consulta [firma y protección de datos](docs/ASSINATURA-E-DADOS.md).

## Funcionalidades implementadas

| Área | Funcionalidad disponible |
| --- | --- |
| Bancos | Importar archivos JSON locales o pegar JSON; enumerar y eliminar bancos |
| Preguntas | Enunciados, 2–10 alternativas, respuesta correcta, **un comentario opcional** e imágenes Base64 |
| Organización | Filtros por tema/asunto, preguntas sin responder, incorrectas y favoritas |
| Estudio | Seleccionar y confirmar respuestas, navegar, mezclar y repasar preguntas |
| Simulacros | Sesiones cronometradas y resúmenes de respuestas correctas, incorrectas y pendientes |
| Estadísticas | Rendimiento por tema y banco; historial de simulacros |
| Favoritas | Marcar preguntas para revisarlas |
| Datos locales | Preguntas, respuestas, favoritas y sesiones guardadas en SQLite |
| Copias de seguridad | Exportar bancos individuales o copias completas en JSON y restaurarlas |

**No implementado:** sincronización en línea, descarga de bancos desde la aplicación, importación directa de CSV/ZIP/PDF, descarga de imágenes remotas, detección automática de duplicados o comprobación clínica/académica de respuestas.

## Banco de ejemplo incluido

En la **primera apertura**, si la biblioteca local está vacía, la aplicación importa automáticamente **HRPP 2024 (Exemplo)** desde `public/assets/aistudio/HRPP-2024_e074d6e6.json`, incluido en el APK. Una preferencia registra la importación inicial correcta. Si el usuario elimina este banco posteriormente, no reaparece automáticamente. El ejemplo funciona sin Internet. El repositorio también conserva un ejemplo ficticio independiente en [samples/exemplo-ficticio.json](samples/exemplo-ficticio.json).

Este es el **único banco de importación automática**. Antes de redistribuir exámenes reales, deben verificarse los derechos aplicables.

## Historial de respuestas, revisión espaciada y protección de datos

La aplicación registra **cada intento de respuesta** (fecha, alternativa, acierto, modo y tiempo) sin sobrescribir los intentos anteriores. Las **Estadísticas** incluyen evolución diaria y tiempo promedio por tema. El filtro **Revisões de hoje** reúne las preguntas pendientes de revisión. Los aciertos siguen intervalos progresivos de 1, 3, 7, 14, 30, 60 y 120 días; los errores reinician el intervalo.

Cada pregunta tiene una identidad estable basada en su enunciado y alternativas, o en un `id` válido proporcionado por el banco. Los cambios de orden no afectan esa identidad. Las preguntas con `"anulada": true` o gabarito `"ANULADA"` se conservan, pero quedan fuera de las sesiones puntuadas.

Las copias JSON completas ahora incluyen intentos e intervalos de revisión. Al restaurar, los bancos **con el mismo nombre y exactamente las mismas preguntas** pueden fusionar el progreso sin eliminar los datos anteriores, incluso con un orden diferente. Los demás bancos se importan por separado. Se siguen aceptando copias antiguas; no se trata de sincronización en la nube.

**Protección de datos:** Volver no elimina bancos. No desinstales la aplicación ni borres sus datos para actualizarla sin exportar antes una copia. Los APKs con firmas distintas no se actualizan sin riesgos. La firma estable de pruebas requiere configurar secretos del repositorio.

Consulta [protección y firma de APK](docs/ASSINATURA-E-DADOS.md) y el [ROADMAP de prioridades medias](ROADMAP.md). No se inventa el historial anterior a esta versión.

## Importación de bancos propios

1. Obtén un archivo JSON de una fuente que permita utilizarlo; puedes descargarlo previamente o transferirlo desde un ordenador.
2. Guarda el archivo `.json` en el teléfono (por ejemplo, en Descargas).
3. En la aplicación, abre **Configurações → Importação → Importar banco JSON do dispositivo** (Configuración → Importación → Importar banco JSON; los textos de la interfaz siguen en portugués).
4. Selecciona el archivo con el selector de documentos de Android. Para bancos pequeños también existe **Colar JSON** (Pegar JSON).
5. El banco se valida y se guarda localmente **con el nombre del archivo JSON importado (incluida la extensión `.json`)**. Se puede abrir en **Meus bancos** (Mis bancos) y utilizarse en modo avión.

Se admiten varios bancos independientes. Cada importación crea una entrada, incluso cuando el mismo archivo ya se importó. Eliminar un banco también borra el progreso correspondiente.

### Formato JSON compatible

El formato principal es un arreglo JSON en UTF-8; véase [samples/exemplo-ficticio.json](samples/exemplo-ficticio.json):

```json
[
  {
    "numero": 1,
    "temas": ["Neurologia", "Exemplo"],
    "tipo": "objetiva",
    "pergunta": "Pregunta ficticia.",
    "opcoes": ["Opción A", "Opción B", "Opción C"],
    "gabarito": "Opção B",
    "comentario": "Comentario didáctico opcional."
  }
]
```

Se reconocen varios nombres de campos equivalentes en inglés y portugués. La raíz también puede ser un objeto con `questoes`, `questions` o `items`. La respuesta puede representarse mediante letra, etiqueta equivalente, número empezando en 1 o texto íntegro de la alternativa. **No utilices índices numéricos desde cero.** Especificación: [docs/FORMATO-DE-BANCOS.md](docs/FORMATO-DE-BANCOS.md).

- Límite de importación: **50 millones de caracteres** y **50.000 preguntas**. El procesamiento actual mantiene los datos en memoria y necesita pruebas con archivos grandes en dispositivos de poca RAM.
- Cada pregunta requiere **2–10 opciones no vacías** y una respuesta correcta identificable.
- Las imágenes offline deben incorporarse como `data:image/jpeg;base64,...`, `data:image/png;base64,...` o `data:image/webp;base64,...`. No se descargan URL externas.
- Por ahora se admiten **preguntas de opción múltiple con una sola respuesta**; los formatos discursivos o de respuesta múltiple requieren desarrollo específico.

### Un comentario opcional por pregunta

Cada pregunta admite **cero o un comentario**. El importador interpreta `comentario`, `comentarios`, `explicacao`, `explanation`, `comment` y `comments` como **un único campo de texto**. Para bancos nuevos se recomienda `comentario`. Los objetos antiguos con texto y autor, o listas históricas, se consolidan en un único texto. Si existen varios campos antiguos con contenidos diferentes, se combinan para no perderlos.

En **modo Estudio**, el comentario solo se muestra **después de confirmar la respuesta**. En **Simulacro cronometrado**, permanece oculto hasta la revisión posterior a la entrega. Si no existe comentario, no aparece una sección vacía. El contenido se conserva en SQLite, exportaciones de preguntas y copias JSON.

## Estudio, simulacros y seguimiento

Abre un banco, selecciona tema y filtro, mezcla el orden si lo deseas y comienza a estudiar o realizar un simulacro cronometrado. **Comenzar estudio** retoma automáticamente la siguiente pregunta sin responder después de la última respuesta guardada, volviendo al inicio si quedan preguntas anteriores pendientes. Cuando todas las preguntas disponibles en la selección están respondidas, el estudio vuelve a empezar por la primera. Se respetan los filtros; en orden aleatorio se prioriza una pregunta pendiente. Los simulacros cronometrados siempre empiezan desde el principio. En el estudio, la respuesta correcta y el comentario opcional aparecen tras confirmar. En el simulacro, la corrección queda disponible durante la revisión posterior a la entrega. El progreso, las estadísticas y las favoritas se almacenan en la **base de datos SQLite privada** de la aplicación.

## Copias de seguridad y transferencia

En **Configurações → Backup e exportação** (Configuración → Copias y exportación) puedes:

- Exportar una **copia JSON completa** con bancos y progreso.
- Exportar un banco individual **solo con preguntas** para importarlo en otra instalación.
- Exportar un banco **con respuestas, favoritas y simulacros**, o restaurar una copia completa.
- Copiar/pegar el texto JSON (evítalo con archivos muy grandes o información sensible).

El destino de los archivos se selecciona con el selector de documentos Android. Restaurar **agrega** bancos; no sustituye, fusiona ni elimina automáticamente duplicados. Guarda una copia externa antes de desinstalar o borrar los datos. La copia de seguridad automática de Android está desactivada; se utiliza la **exportación manual JSON**.

## Compilación y pruebas

**Requisitos:** Android Studio compatible con **Android Gradle Plugin 8.13.0**, **Kotlin 2.1.0**, **JDK 17** y **Android SDK 35**. Funciona en **Android 8.0 (API 26) o posterior**.

1. Clona o descarga el repositorio y abre su directorio raíz en Android Studio.
2. Sincroniza Gradle; la instalación de dependencias/SDK puede requerir Internet **durante el desarrollo**.
3. Ejecuta la configuración `app` en un emulador/dispositivo o genera el APK de depuración.
4. Con Gradle instalado, utiliza `gradle :app:testDebugUnitTest :app:assembleDebug`. En Linux/macOS también puedes usar `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
5. Tras compilar correctamente, el APK de depuración estará en `app/build/outputs/apk/debug/app-debug.apk`. [GitHub Actions](https://github.com/pablopcsantos/pocket-quiz-app/actions/workflows/android.yml) también puede ejecutar pruebas y publicar el APK como artefacto.

La firma de depuración utiliza el mecanismo estándar de Android; no se debe subir ningún archivo `debug.keystore`.

### Comprobaciones recomendadas

- Al abrir por primera vez, verifica que el ejemplo HRPP 2024 se añade una sola vez. Si lo eliminas, no debe reaparecer automáticamente.
- Importa [samples/exemplo-ficticio.json](samples/exemplo-ficticio.json), responde preguntas y reinicia la aplicación para comprobar que se conserva el progreso.
- Prueba archivos con y sin `comentario`: aparece **un solo comentario** tras responder, y nunca un bloque vacío.
- Completa un simulacro cronometrado: las respuestas y comentarios deben quedar ocultos hasta la entrega.
- Activa el **modo avión** y comprueba la importación local, imágenes Base64, filtros, revisión, favoritas, simulacros y estadísticas.
- Exporta y restaura datos y comprueba respuestas, comentarios y progreso.
- Archivos JSON inválidos, respuestas erróneas o alternativas vacías deben rechazarse sin crear bancos parciales.
- Prueba grandes volúmenes e imágenes en dispositivos reales: aún faltan evaluaciones completas de rendimiento/memoria.

## Arquitectura y privacidad

- **Interfaz:** Jetpack Compose / Material 3; ViewModel y StateFlow.
- **Almacenamiento:** SQLite privado (`QuizStore`), sin servicios remotos.
- **Importación:** Storage Access Framework de Android; análisis y validación locales.
- **Copias:** exportación/restauración manual JSON con destino controlado por el usuario.
- **Conectividad:** `AndroidManifest.xml` **no solicita el permiso `INTERNET`**.
- **Contenido:** el ejemplo HRPP 2024 está incluido y se carga una vez al iniciar con la biblioteca vacía; los demás bancos se importan manualmente. La redistribución de materiales de examen requiere revisar los derechos correspondientes.
- **Procedencia:** implementación independiente inspirada en ideas generales de aplicaciones de preguntas; no se incorporó código de implementación del Nazo con licencia GPL-3.0.

La aplicación **no verifica automáticamente** la exactitud de las preguntas y respuestas ni la autenticidad y derechos de los bancos externos.

## Estado del proyecto

**Versión en desarrollo (0.1.0).** Puede necesitar correcciones y pruebas adicionales en dispositivos reales. Entre las mejoras previstas se encuentran importación CSV/ZIP con imágenes, procesamiento incremental, detección de duplicados y simulacros ampliados.

## 👤 Autoría y desarrollo

**PocketQuiz** es una aplicación nativa para Android desarrollada de forma independiente por **Pablo Phillipe Cândido dos Santos**, destinada al estudio sin conexión mediante preguntas de distintas áreas del conocimiento. Permite importar bancos JSON propios, realizar simulacros y consultar el progreso local.

Se utilizaron herramientas de inteligencia artificial generativa **como apoyo al desarrollo**. La **concepción, implementación, integración y verificación** del proyecto siguen siendo responsabilidad del autor; dichas herramientas no son autoras del software.

Currículo Lattes: [http://lattes.cnpq.br/9500873674712528](http://lattes.cnpq.br/9500873674712528)
