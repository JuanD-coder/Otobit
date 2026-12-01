# Otobit rebuild

Objective: personal local-music player with synced (Japanese-first) lyrics and metadata enrichment.
Branch: `feat/f0-foundations` → `feat/f1-player` (one branch per phase, stacked) · Delivery: ask-on-risk · Runner: JUnit4 `./gradlew testDebugUnitTest`, instrumented `./gradlew connectedDebugAndroidTest` (emulator `reccon_api36`).

## Specs

- **S1 Local songs.** "la app tenia la razon para que funcionara con canciones locales". Library comes from MediaStore, cached in Room.
- **S2 Metadata.** "que pudiera completar los metadatos de la canciones descargadas, como portada, nombre, album, year, artista y perfil de spotify o youtube". Stored in Room, optional write to file tags (decision L2). Keyless sources first; Spotify only if the user links their own credentials (L4).
- **S3 Lyrics.** "que tambien encontrara las letras de las canciones y las sincronizara, mas que todo para las canciones japonesas con su funcionalidad de alternar entre hiragana y katakana". Display: original line + secondary line switchable romaji / hiragana / katakana (L3).
- **S4 Song meaning.** "conectar o enviar a la pagina de https://www.letras.com/ para el significado de la cancion". Open letras.com search in a Custom Tab; no scraping.
- **S5 Look & feel.** "sobre las app de referencia tengo al nivel de personalizacion a metrolist, oto music, retro music" · "usar material design 3 y las practicas recomendadas de android en su documentacion para estos servicios y la arquitectura".
- **S6 Order.** "Primero reproductor luego letras y por ultimo metadatos" (after foundations).
- **S8 F1 player/UI.** "Primero reproductor" (L5) + S5 references (L6, L7). Delivers: player-connection hardening (F0 review follow-ups, L11); shuffle/repeat/queue/sleep timer; artwork-derived color scheme; now-playing screen modeled on the user's Metrolist screenshot (L6); mini-player + queue sheet; albums/artists/playlists from Room; settings for theme (system/light/dark/black), color source (artwork/wallpaper/app) and player background (gradient/blur/plain). Lyrics button present but disabled until F2. Assumption: one now-playing layout with background modes; more layout styles later if the user asks.
- **S7 F0 foundations.** minSdk 30 ("apruebo con minSdk 30"); Room library cache synced from MediaStore; playback through the official Media3 pattern (`MediaSessionService` owns player + session, UI talks to it through `MediaController`); media notification provided by Media3. Networking is deferred to F2 (first consumer).

## Tasks

| ID | Specs | Route | Status | Evidence |
|----|-------|-------|--------|----------|
| T0 | — | inline | done | 7d2960c toolchain upgrade committed apart (L5) |
| T1 | S7 | inline | done | 08d5365 · minSdk 30, WRITE_EXTERNAL_STORAGE removed; build green |
| T2 | S7 | inline | done | 13d62de · PlayerConnection + service-owned player; PlaybackFormatTest 3/3; emulator: play, next, seek, pause, Media3 notification, background/resume OK |
| T3 | S1, S7 | inline | done | Room 2.8.5 `songs` cache, chunked sync; SongDaoTest 2/2 on emulator (chunk test RED without chunking, GREEN with); emulator: add/remove file reflected, playback from Room list OK. Tests written after code (no RED for the first case) |
| T4 | S7 | inline | done | covered by T2/T3 emulator checks |
| F1-T1 | S8 | inline | done | connect retry (3x, 1s) on failure, reconnect on onDisconnected, pending commands cancelled on release, MediaStore read fails without permission / null cursor so the cache is kept. Emulator: revoked permission keeps cached list; play + 3 reconnect cycles + pause OK. Service-death path not exercisable on device (service shares the app process). ViewModel tests moved to F1-T2 (needs a player seam) |
| F1-T2 | S8 | inline | done | domain port `MusicPlayer` (PlayerConnection implements it); shuffle, repeat, queue in play order, move/remove/jump; sleep timer as a custom session command run by the service (survives app in background); SongData URIs as String (domain free of Android types). ViewModelsTest 5/5 with fakes. Emulator: playback regression OK; new commands get device checks through the F1-T4/T5 UI |
| F1-T3 | S8 | inline | pending | artwork color scheme + theme settings (DataStore) |
| F1-T4 | S8 | inline | pending | now-playing screen redesign (fix swapped time labels) |
| F1-T5 | S8 | inline | pending | mini-player, queue sheet, songs list |
| F1-T6 | S8 | inline | pending | albums/artists (Room v2 migration), playlists, home |
| F2 | S3, S4 | — | pending | LRCLIB synced lyrics, Kuromoji readings, letras.com Custom Tab |
| F3 | S2 | — | pending | metadata matching, Room overlay, optional tag write, optional Spotify |

## Log

- **L1 (2026-12-01, user, verbatim):** "listo vamos a armar el plan para este repoductor de nuevo ya que el que tenia se perido, la app tenia la razon para qque funcionara con caniones locales y que puediera completar los metadatos de la canciones descargadas, como portaada, nombre, album, year, artista y perfil de spotify o youtube, estaba mas enfocada para uso personal, que tambien encontrara las letras de las canciones y las sincornizara, mas que todo para las cncienes japonesas con su funcionalidad de alternar entre hiragana y katakana, para eso ya ahii servicios de letras, tambbein conectar o enviar a lla pagina de https://www.letras.com/ para el signfcado de la cancion, sobre las app de referncia tengo al nivel de personalizacion a metrolist, oto music, retro music, etc... mas que todo enfocada a la a las leras japonesas como lo hace metro list [Image #1], tambien usar material desing 3 y las ptracticas recomendada de android en su documenttacion para estos servicions y la arquitectura, si teien ddudas me trevisstas"
- **L2 (interview):** metadata → "Room + escribir opcional".
- **L3 (interview):** Japanese → "Original + línea elegible" (romaji / hiragana / katakana under the original line).
- **L4 (user, verbatim):** "Si pero no como princial se usa funetes din cllave y ya si el usuario (yo) me logeo o vinvuolo con spotify devellopers para obtner eso datos presisos"
- **L5 (user, verbatim):** "Primeroo reporductos luego letras y por ultimo metadatos" · "sí, apruebo con minSdk 30, arranca F0" · uncommitted toolchain upgrade → "Commit aparte primero".
- **L6:** Metrolist screenshot reference: artwork-derived gradient + palette, active lyric line large/highlighted, inactive dimmed, romaji below in smaller type; track row with artwork, title, artist, tonal pill buttons; wide pill play button with label; bottom row of tonal icon buttons (queue, sleep, shuffle, lyrics, repeat, more). Oto Music / Retro Music not yet observed (screenshots pending from user).
- **L7 (user, verbatim):** "No pudes buscar en internet como es la interfaz de esas app, por ejemplo agunos tiene repo de git o plataforma web o las que aprecen en la play store, de ahi puedes sacar las rreferecniaas visuales". Research (2026-12-01): Metrolist (fork screenshots, pre-Expressive): active lyric line bright/semi-bold, inactive dim, edge fade; pill slider; circular filled play; tonal round action buttons; bottom actions Queue/Sleep/Lyrics; 3-item bottom bar; queue highlights current row with tonal container; customizable player/thumbnail/miniplayer/background styles, fonts, icons. Retro Music: 10 now-playing styles (Normal, Adaptive, Blur, Material...), ~28dp rounded cover, squircle tonal play button, blurred-artwork background mode, lyrics "over cover" vs "replace cover", themes white/dark/black + accent + Material You. Oto Music: no screenshots found; text only: light/dark/AMOLED, accent colors, several now-playing themes (blur, glow, Material You), widgets, synced lyrics editing, tag editing. F1 direction: player style as a setting, background modes (surface / blur / artwork color), large primary play button, lyrics over/replace cover.
- **L8:** F0 found pre-existing UI bugs left for F1: player time labels swapped (duration left, percent shown as time right); AllSongs bottom-bar next button called previous (fixed in T2).
- **L9:** T3 notes: library refresh runs when the Songs screen opens (no ContentObserver yet; add when F1 needs live updates). Instrumented tests uninstall the app, so permissions/onboarding must be redone after `connectedDebugAndroidTest`.
- **L10 (verifier, F0):** S1 PASS, S7 PARTIAL -> blocker: stale/released controller could be installed when disconnect() ran after the future completed but before its callback. Fixed with a future-identity guard; position now holds last value across reconnects. Recheck: unit tests + assemble green; emulator 3 rapid background/resume cycles then pause OK. Race probe test NOT added: PlayerConnection would need an injectable controller factory/executor plus Robolectric/mocks (new test deps); deferred. Non-blocking follow-ups for F1: render loadState (empty library message), WAKE_MODE_LOCAL, optional controller allow-list in onGetSession, onDisconnected reconnect.
- **L11 (F0 review, 2026-12-01):** RDD review granted, lenses resilience+reliability, approved and acknowledged (lineage review-ece195a23e84e59a, base 7064f38..68ae991). Advisory, non-blocking: R4-001/R3-002 connection failure or service death never recovers; R4-002 commands queued before a stop run later; R3-003 empty MediaStore read (e.g. permission revoked) wipes the cache; R3-004 no ViewModel tests; R3-001 rejected (both sliders use 0..100, verified in AudioPlayerScreen/AllSongsScreen `trackRange = 0f..100f`). Folded into F1-T1.
- **L12 (user, verbatim):** "cuando termine la revisión arranca F1"
