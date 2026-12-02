<img src="docs/icon.png" width="128" alt="Ícono de Otobit: un círculo de pincel japonés y un sello rojo con el kanji de canción (歌, uta) hecho de píxeles">

# Otobit

Reproductor de música para Android que toca las canciones guardadas en el teléfono. Está pensado
sobre todo para escuchar música japonesa: muestra letras sincronizadas con su lectura en romaji,
hiragana o katakana.

La app está en inglés y funciona desde Android 11.

## Descargar

El APK está en [Releases](https://github.com/JuanD-coder/Otobit/releases/latest). Al abrirlo, Android
pide permiso para instalar apps de fuera de la tienda.

## Qué hace

**Reproducción**
- Lee la música del teléfono y sigue sonando en segundo plano, con controles en la notificación.
- Cola que se puede reordenar, aleatorio, repetición y temporizador para dormir.
- Los colores cambian según la portada, con tema claro, oscuro o negro.

**Letras**
- Busca letras en LRCLIB y pone primero la que mejor coincide con la canción.
- Letras sincronizadas con tres animaciones, una de ellas tipo karaoke.
- Lectura de las letras japonesas en romaji, hiragana o katakana, sin conexión.
- Acceso al significado de la canción en Letras.

**Biblioteca**
- Canciones, álbumes, artistas y playlists, con un buscador general.
- Playlists con portada en collage, con un patrón o con una imagen propia.
- Importa y exporta playlists en M3U8. Si un archivo cambió de lugar o de nombre, busca la canción
  por parecido y por huella de audio.
- Estadísticas de escucha por semana, mes, año y en total: tiempo, canciones, artistas, álbumes y hora
  favorita.
- Canciones más escuchadas del mes y recomendaciones.
- Busca música nueva cuando un archivo recién copiado no aparece.

**Datos de las canciones**
- Completa título, álbum, año, portada y foto del artista con varios servicios.
- Reconoce una canción por su sonido (necesita una clave propia de AcoustID).
- Une artistas escritos de formas distintas.
- Puede guardar los cambios dentro de los archivos de música.

**Copia de seguridad**
- Guarda en un solo archivo las playlists, favoritos, estadísticas, letras, datos editados, imágenes y
  ajustes, y los recupera en el mismo teléfono o en otro.
- No incluye los archivos de música ni las claves de Spotify y AcoustID.
- Restaurar reemplaza lo que haya en la app.

## Permisos y privacidad

| Permiso | Para qué |
|---|---|
| Música | Encontrar y reproducir las canciones. Es el único obligatorio |
| Notificaciones | Mostrar los controles de reproducción |
| Editar archivos | Guardar los datos editados sin pedir permiso en cada canción |

Otobit no pide crear una cuenta ni tiene anuncios. Se conecta a internet para buscar letras, datos y
fotos. Para eso envía datos como el título, el artista o el álbum a LRCLIB, MusicBrainz, Cover Art
Archive, iTunes, Deezer, Wikidata y Wikimedia Commons. Spotify y AcoustID son opcionales y usan las
claves que cada persona agrega en la configuración; AcoustID recibe además la huella de audio.

## Compilar

Hace falta el SDK de Android 37 y JDK 17 o superior.

```bash
./gradlew :app:assembleDebug          # APK de desarrollo
./gradlew :app:assembleRelease        # APK optimizado
./gradlew :app:testDebugUnitTest      # pruebas del código
./gradlew :app:connectedDebugAndroidTest   # pruebas en un emulador
```

`assembleRelease` firma con la clave de `~/.android/otobit/keystore.properties`. Sin ese archivo el APK
sale sin firmar y no se puede instalar.

Las pruebas en dispositivo desinstalan la app al terminar: conviene usar un emulador.

## Cómo está hecho

Kotlin, Jetpack Compose con Material 3, Media3 para reproducir, Room para los datos, Hilt, Coil,
TagLib para leer y escribir etiquetas, y Kuromoji para las lecturas del japonés.

| Carpeta | Contenido |
|---|---|
| `core` | Lógica sin interfaz: letras, nombres, playlists, huella de audio |
| `data` | Base de datos, archivos y servicios de internet |
| `domain` | Modelos y contratos |
| `presentation` | Pantallas y componentes |

## Mejoras pendientes

Lo que se encontró en las revisiones y quedó para más adelante está en la sección «Pending» de
[odd/tasks/otobit-rebuild.md](odd/tasks/otobit-rebuild.md). Lo principal:

- Un índice para el historial de reproducciones y un perfil de arranque, para abrir más rápido.
- Menos trabajo del reproductor mientras avanza la canción y al cambiar los colores de la portada.
- Mensajes más claros cuando falta espacio al crear o restaurar una copia de seguridad.

## Contacto

Hecho por Juan D. · [gutirrezvidalj@gmail.com](mailto:gutirrezvidalj@gmail.com) ·
[Reportar un problema](https://github.com/JuanD-coder/Otobit/issues)
