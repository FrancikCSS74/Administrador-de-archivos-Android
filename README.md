# Administrador de archivos para Android

App nativa en **Kotlin + Jetpack Compose** que permite explorar el almacenamiento del teléfono y gestionar sus archivos. Compila e instala sin necesidad de Android Studio gracias a GitHub Actions.

## Funciones

- **Explorar** carpetas del almacenamiento interno, con botón atrás/inicio.
- **Acceso con Shizuku**: concede permisos de almacenamiento desde la primera pantalla si Shizuku está instalado y ejecutándose.
- **Búsqueda** recursiva dentro de la carpeta actual (icono de lupa).
- **Ordenación**: nombre A-Z / Z-A, tamaño, fecha de modificación (se recuerda entre sesiones).
- **Archivos ocultos**: mostrar/ocultar (se recuerda entre sesiones).
- **Abrir** archivos con cualquier app instalada (imágenes, video, audio, PDF, APK…).
- **Compartir** archivos con otras apps.
- **Copiar y mover** archivos o carpetas completas (copiar → navegar → pegar).
- **Renombrar** y **eliminar** (con confirmación) archivos y carpetas.
- **Crear carpetas** nuevas.
- **Comprimir en ZIP** cualquier archivo o carpeta, y **descomprimir** ZIP existentes.
- **Favoritos**: marca archivos o carpetas y encuéntralos en la pestaña Favoritos.
- **Categorías**: Imágenes, Videos, Audio, Documentos, APK, Comprimidos y Descargas.
- **Detalles** de archivo: tipo, tamaño, contenido de carpetas, fecha y ruta.
- **Miniaturas** de imágenes y videos en todas las listas (con caché en memoria).
- **Tema** claro/oscuro o automático según el sistema (menú ⋮ en Explorar).
- **Espacio**: pestaña con almacenamiento usado/libre, carpetas y archivos ordenados por tamaño, detalles y eliminación de archivos.
- **Tarjeta SD**: sección «Ubicaciones» en Inicio para entrar a la tarjeta SD y otros almacenamientos.
- **Navegación fluida**: migas de pan clicables, caché de carpetas (volver atrás es instantáneo), animación de deslizamiento al entrar/salir y posición de scroll restaurada.

## Instalar sin Android Studio

1. Entra en la página de [Releases del repositorio](https://github.com/FrancikCSS74/Administrador-de-archivos-Android/releases/tag/app-debug).
2. Descarga `app-release.apk` desde el teléfono.
3. Permite «instalar apps de origen desconocido» si Android lo pide, e instala.
4. Concede el acceso a todos los archivos en la primera pantalla, desde ajustes o con Shizuku.

Cada cambio en `main` compila la APK debug automáticamente (`.github/workflows/build.yml`) y, si los secrets de firma están configurados, actualiza esa misma página de Releases.

## Requisitos técnicos

- Android 8.0+ (API 26). Kotlin 2.0.20, AGP 8.5.2, Compose BOM 2024.09.02.

## Permisos con Shizuku

Shizuku no se incluye con la app. Instálalo, ábrelo e inicia el servicio; después autoriza la app cuando Shizuku lo solicite. En Android 11+ se concede `MANAGE_EXTERNAL_STORAGE` con `appops`; en versiones anteriores se conceden los permisos estándar de almacenamiento.

## Firma de release

Las compilaciones debug no requieren credenciales de firma. Para generar un release firmado en local, define `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD`.

En GitHub Actions, configura los secrets `KEYSTORE_BASE64` (keystore en Base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD`. Sin ellos, la CI compila la APK debug y omite la publicación del release.

## Cómo compilar en local (opcional)

1. Abre Android Studio → **Open** → selecciona este proyecto.
2. Espera la sincronización de Gradle y ejecuta ▶.

O desde terminal con Gradle 8.7: `gradle :app:assembleDebug`.

## Estructura

```
app/src/main/java/com/example/filemanager/
├── MainActivity.kt      # Actividad, permisos, navegación inferior (Explorar/Categorías/Favoritos)
├── FileBrowser.kt       # Explorador: búsqueda, ordenación, menú de acciones, diálogos, filas
├── CategoriesScreen.kt  # Vista por categorías
├── FavoritesScreen.kt   # Lista de favoritos
├── Categories.kt        # Definición de categorías
├── Actions.kt           # Abrir/compartir archivos con otras apps
└── FileOps.kt           # Listar, copiar, mover, ZIP, estadísticas, formato
```
