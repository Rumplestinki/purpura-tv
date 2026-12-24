---
name: purpura-tv
description: >
  Guía de una página del proyecto Purpura Android TV: arquitectura, comandos
  cortos, entorno por variables, reglas de foco D-pad y qué no tocar.
---

# Purpura TV — Guía rápida del repo

## Qué es
Cliente ligero y no oficial de Twitch para Android TV / Google TV (`dev.purpura.tv`, Kotlin + Jetpack Compose for TV + Media3). Hermano de Purpura (Windows): no copiar código de escritorio (egui/Streamlink/DPAPI).

## Estructura y paquetes
- Módulo único `:app` (`compileSdk`/`targetSdk` 36, `minSdk` 26), catálogo en `gradle/libs.versions.toml`. Sin Hilt: `PurpuraApp` (`Application`, Coil 3 sobre `ClienteHttp`) crea los servicios a mano y lanza `restaurar()` de la sesión al arrancar.
- `MainActivity` monta `AppPurpura()` (`ui/AppPurpura.kt`: `NavigationDrawer` lateral, destino de canal y `BackHandler`). `ui.canal.CanalActivity` abre el canal sobre la app, fuera del menú lateral.
- `datos.auth`: Device Code, tokens en Keystore y `GestorSesion` (`StateFlow<EstadoSesion>`). Escribir en el chat pide un permiso extra que se autoriza con QR/código (`enviar_chat_permiso_*`).
- `datos.chat`: `ClienteChatTwitch` (IRC WebSocket, pasa a anónimo si falla la auth), `EnviadorChat` (escribir), `HistorialChat` (al entrar y tras un corte recupera los mensajes que faltan y junta las sanciones), emotes/insignias/bits y las preferencias del chat: `PreferenciaHistorialChat`, `PreferenciaGifChat` (GIF animados), `PreferenciaEsquinaChat` (esquina del chat superpuesto).
- `datos.avisos` y `ui.avisos`: `VigilanteDirectos` detecta directos nuevos de los canales que sigues y `AnfitrionAvisos` muestra la tarjeta (también sobre el mosaico); se activa en `PreferenciaAvisosDirecto`.
- `datos.helix`, `siguiendo`, `seguidos`, `explorar`, `busqueda`, `canal`, `progreso`, `actualizacion`: Helix y repositorios (reintento único en 401), progreso de VODs (máx. 20) y actualizador de APK (la versión vive en `gradle.properties`).
- `datos.portada`: `RepositorioPortada` arma la portada de Inicio (destacados y filas variadas). `datos.seguidos`: `RepositorioCanalesSeguidos` alimenta las pestañas de Siguiendo.
- `datos.catalogo`: `RepositorioCatalogo` da a Explorar la primera página desde `ClienteCatalogoWeb` (GraphQL pública de la web, sin token de la cuenta: espectadores, etiquetas e idioma) y sigue con Helix; si la web falla, todo sale de Helix con menos filtros.
- `ui.*` por pantalla (`inicio`, `siguiendo`, `explorar`, `categoria`, `buscar`, `canal`, `ajustes`, `reproductor`, `mosaico`): ViewModels con `StateFlow`. `inicio`: portada con `CarruselDestacados` y `FilasPortada` (`PortadaViewModel`). `siguiendo`: `BarraPestanas` con `TabResumen`/`TabEnVivo`/`TabVideos`/`TabCategorias`/`TabCanales` (`SiguiendoViewModel`, `SeguidosViewModel`). `explorar`: categorías o canales en vivo con filtros (`PanelFiltro`, `FiltrosExplorar`) y `RejillaExplorar`. `categoria`: `CategoriaActivity` abre la categoría en su propia pantalla (igual que `CanalActivity`, fuera del menú lateral); Atrás vuelve a donde estabas.
- `ui.comun`: piezas compartidas — `TarjetaDirecto`, `TarjetaVideo`, `TarjetaCategoria`, `FilaTarjetas`/`FilaDirectos`/`RejillaTarjetas`, `BarraPestanas`, `FilaEtiquetas`, esqueletos de carga, `RestauradorFoco`; también `DimensionesPantalla`, `TamanoInterfaz` (la densidad se cambia por fuera de `ProveedorDimensionesPantalla`, nunca dentro), `pulsacionOk` (OK corto/largo) e `ignorarOkHastaNuevaPulsacion` (menús abiertos con OK largo). `RitmoFlechas` frena las repeticiones de una flecha mantenida (una instancia por activity, desde `dispatchKeyEvent`) para que el foco no salte de columna. `ui.explorar.FocoRejilla`: funciones puras para subir/bajar de fila en una rejilla. `ui.theme`: acentos y paleta en `LocalPaletaApariencia`.
- `ui.reproductor`: `CapaControles`, `PanelChat` (sin foco, `LazyColumn` invertido; `PanelChatSuperpuesto`), `ViewModelChat` (máx. 150 mensajes), `ModoChat` (Lado a lado / Superpuesto / Oculto) y `PanelEscribirChat`.
- `player`: `ReproductorActivity` (`ExoPlayer` en `onStart`/`onStop`), `PoliticaRecuperacion` (lógica pura, probable con reloj virtual), `player.latencia` y `player.stream` (`StreamResolver` con `OrigenStream` directo/VOD/clip; GQL + Usher HLS).
- `player.mosaico` y `ui.mosaico`: `GestorMosaico`/`EstadoMosaico` (hasta 4 directos, 1 principal con audio). El menú del mosaico sale de funciones puras en `player/mosaico/MenuMosaico.kt` (botones, orden y recuadros marcados) y se dibuja en `ui/mosaico/BarraMenuMosaico.kt`.
- `app/src/test/java/dev/purpura/tv/...`: JUnit. `TextosUnificadosTest` falla si vuelve una palabra descartada en `strings*.xml` (vídeo, en directo, dispositivo, añadir, vetado, decodificar).

## Entorno
- Variables: `JAVA_HOME` (JDK 21), `ANDROID_HOME`, `GRADLE_USER_HOME`, `ANDROID_AVD_HOME`; apuntan a un disco con espacio, no al de sistema.
- `TWITCH_CLIENT_ID`: Gradle lo lee de la variable de entorno `TWITCH_CLIENT_ID` (o respaldo en `local.properties`) hacia `BuildConfig.TWITCH_CLIENT_ID`; si falta compila con `""`. Nunca imprimir ni registrar su valor.
- No escribir cachés, SDKs ni emuladores en el disco de sistema.

## Verificación (usar salida corta)
- Los obreros **no lanzan Gradle**: se sube la rama (`git push -u origin <rama>`) y GitHub corre `.github/workflows/verificar.yml` (`verificar`: debug, lint y pruebas; `rapida`: release con R8). Resultado: `gh run list -R Rumplestinki/purpura-tv --branch <rama> -L 1`; si falla, `gh run view <id> -R Rumplestinki/purpura-tv --log-failed | tail -60`.
- `.\verificar.ps1` sigue para uso local del dueño: valida el entorno, corre `assembleDebug lintDebug testDebugUnitTest` y deja el log en `build\verificar.log`. A mano: `.\gradlew.bat <tarea> --console=plain --quiet`, leyendo **solo los errores**.
- El repo es público: ni datos personales ni detalles de fallos de seguridad en commits, PRs o comentarios.

## Reglas de arquitectura y foco TV
1. UI 100% enfocada a control remoto (D-pad: arriba/abajo/izq/der/OK/Atrás) con `androidx.tv:tv-material`; nunca usar Leanback clásico ni controles solo táctiles. Muchos controles de TV box solo tienen flechas, OK, Atrás, Inicio y volumen: nada puede depender de Menú, Mute ni Play/Pausa.
2. Foco siempre visible, determinista y restaurable (`focusRestorer` en contenido y `onEnter` + `FocusRequester` por `Destino` en el menú lateral para enfocar el destino actual sin saltar al primer ítem; al elegir destino el foco vuelve al contenido; Atrás en el contenido abre el menú con el foco en la sección actual; con el menú abierto pide confirmar la salida, y Atrás en ese diálogo cancela).
3. El `Player` de Media3 vive en un state holder ligado al ciclo de vida, nunca instanciado dentro de un `@Composable`.
4. Ligereza: cero trabajo pesado en el hilo principal, sin recomposiciones ociosas sobre video en reproducción, tokens cifrados con Android Keystore (nunca en claro ni en logs).
5. Idioma de la UI (`strings*.xml`; una palabra por concepto: «en vivo», «video», «aparato»), commits (`feat:`, `fix:`, `chore:`, `refactor:`) y PRs: **español**.
6. Endpoints no oficiales de Twitch solo detrás de `StreamResolver` (nunca dispersos por UI o reproductor).
7. UI responsiva: toda UI usa `DimensionesPantalla`; nada de anchos fijos grandes; probar en 720p, 1080p y 4K.

## Pruebas en emulador o TV con sesión
- No reiniciar, apagar ni matar el emulador (`adb emu kill`), ni usar `-read-only`, `-wipe-data` o una segunda instancia; si hay que apagarlo, `adb -s <serial> shell reboot -p`.
- Instalar siempre con `adb -s <serial> install -r <apk>`. Prohibido desinstalar, `pm clear`, borrar datos, pulsar «Cerrar sesión» o correr `connectedAndroidTest` en un aparato con sesión iniciada.
- Comprobar con `uiautomator dump` que Ajustes muestra «Conectado» antes y después de cada prueba, y restaurar siempre `wm size reset` y `wm density reset`.
- Probar siempre OK largo con `input keyevent --duration 1500 DPAD_CENTER`, además de Menú.

## Qué NO tocar sin permiso del arquitecto
- `gradle/libs.versions.toml`, dependencias nuevas, `AndroidManifest.xml`, permisos o `minSdk`/`targetSdk`.
- Archivos fuera de la lista exacta declarada en la spec.
- Nunca abrir ni fusionar PRs ni hacer push a `main` desde un obrero.
