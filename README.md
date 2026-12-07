# Administrador de archivos para Android

App nativa en **Kotlin + Jetpack Compose** que permite explorar el almacenamiento del teléfono y gestionar sus archivos.

## Funciones

- Explorar carpetas del almacenamiento interno (empieza en la raíz del almacenamiento del teléfono).
- Abrir archivos con cualquier app instalada (visor de imágenes, reproductor de video/audio, PDF, etc.) mediante `FileProvider`.
- Copiar y mover archivos o carpetas completas (copia primero, luego pega en la carpeta destino).
- Renombrar y eliminar (con confirmación) archivos y carpetas.
- Crear carpetas nuevas.
- Ordenación: carpetas primero, luego alfabético. Muestra tamaño y fecha de modificación.

## Requisitos

- Android Studio (Koala o superior recomendado).
- JDK 17 (incluido en Android Studio).
- Android 8.0+ (API 26) en el dispositivo o emulador.

## Cómo compilar

1. Abre Android Studio → **Open** → selecciona la carpeta `filemanager`.
2. Espera a que Gradle sincronice.
3. Ejecuta ▶ en un dispositivo o emulador.

O desde terminal:

```bash
./gradlew :app:assembleDebug
```

> Nota: el repo no incluye el wrapper de Gradle; Android Studio lo genera al sincronizar, o puedes copiar `gradlew` de cualquier proyecto nuevo.

## Permisos

La app pide **acceso a todos los archivos** (MANAGE_EXTERNAL_STORAGE) al iniciarse, igual que otros administradores de archivos. Android mostrará la pantalla de ajustes del sistema para concederlo.

## Estructura

```
app/src/main/java/com/example/filemanager/
├── MainActivity.kt   # Interfaz Compose: navegador, diálogos, permisos
└── FileOps.kt        # Operaciones: listar, copiar, mover, formatear tamaños/fechas
```

## Ideas para ampliar

- Búsqueda y ordenación personalizable, mostrar archivos ocultos.
- Comprimir/descomprimir ZIP, favoritos, vista por categorías (imágenes, videos, audio).
- Acceso a tarjeta SD vía Storage Access Framework.
