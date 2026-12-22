---
name: purpura-tv
description: >
  Guía de una página del proyecto Purpura Android TV: arquitectura, comandos
  cortos, entorno en E:\Android, reglas de foco D-pad y qué no tocar.
---

# Purpura TV — Guía rápida del repo

## Qué es
Cliente ligero y no oficial de Twitch para Android TV / Google TV (`dev.purpura.tv`, Kotlin + Jetpack Compose for TV + Media3). Referencia funcional (solo lectura): `C:\Users\rumpl\Dev\purpura` (NO copiar código Windows/egui/Streamlink/DPAPI).

## Estructura y paquetes
- Módulo único `:app` (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`), catálogo en `gradle/libs.versions.toml`.
- `dev.purpura.tv.PurpuraApp`: `Application` (`android:name=".PurpuraApp"`, `SingletonImageLoader.Factory` de Coil 3 sobre `ClienteHttp`) que instancia `ClienteDeviceCode`, `AlmacenTokensKeystore`, `GestorSesion`, `ClienteHelix`, `RepositorioDirectos`, `ProveedorEmotes` y `ClienteChatTwitch`, y lanza `restaurar()` al arrancar (sin Hilt).
- `dev.purpura.tv.MainActivity`: punto de entrada Compose (`LEANBACK_LAUNCHER`) que monta `AppPurpura()`.
- `dev.purpura.tv.datos.auth`: `ClienteDeviceCode`, `AlmacenTokensKeystore`, `GestorSesion` (`StateFlow<EstadoSesion>`) y `EstadoSesion`.
- `dev.purpura.tv.datos.chat`: `ClienteChatTwitch` (IRC WebSocket con paso a anónimo si falla auth), `ParserIrc`, `ProveedorEmotes` (7TV/BTTV/FFZ) y modelos/eventos de chat.
- `dev.purpura.tv.datos.helix`, `datos.siguiendo`, `datos.explorar`, `datos.busqueda`, `datos.canal` y `datos.progreso`: `ClienteHelix` (seguidos/populares/categorías/búsqueda/canal/VODs/clips), `RepositorioDirectos`, `RepositorioExplorar`, `RepositorioBusqueda`, `RepositorioCanal` (reintento único en 401; carga en paralelo) y `AlmacenProgreso` (máx. 20 VODs a medias).
- `dev.purpura.tv.ui`: `AppPurpura.kt` (`NavigationDrawer` lateral, contenido activo, destino de canal y `BackHandler`).
- `dev.purpura.tv.ui.siguiendo`, `ui.explorar`, `ui.buscar` y `ui.canal`: ViewModels `StateFlow` sin Hilt; `PantallaSiguiendo`, `PantallaExplorar`/`PantallaCategoria`, `PantallaBuscar` (debounce 400 ms, últimas 5 en `busquedas_recientes`) y `PantallaCanal` (`CanalViewModel`, pestañas Videos/Clips/Acerca de).
- `ui.canal.CanalActivity`: actividad propia del canal (se abre sobre la app, no dentro del menú lateral).
- `dev.purpura.tv.ui.navegacion` y `dev.purpura.tv.ui.ajustes`: `Destino`/`MenuLateral` y `PantallaAjustes` (cuenta de Twitch con QR, código corto y foco D-pad).
- `dev.purpura.tv.ui.comun`: `DimensionesPantalla` (medidas responsivas), `TarjetaDirecto`, `FilaDirectos`, `PantallaProvisional`.
- `ui.comun.TamanoInterfaz` (Compacto/Normal/Grande): la densidad se cambia por fuera de `ProveedorDimensionesPantalla`, nunca dentro.
- `ui.comun.pulsacionOk` (`Modifier`: OK corto/largo con accesibilidad) e `ignorarOkHastaNuevaPulsacion` (`GuardiaPulsacionLarga`: menús abiertos con OK largo).
- `dev.purpura.tv.ui.theme`: `AcentoApp` (6 acentos y paleta), `AlmacenApariencia` (`StateFlow` en `SharedPreferences` `apariencia`), `PurpuraTvTheme` y `Color.kt` (`FondoOled`, `SuperficieOscura`, `AcentoPurpura`, `AcentoPurpuraClaro`, `AcentoTenue`, `TextoSobreAcento` leen `LocalPaletaApariencia`).
- `dev.purpura.tv.ui.inicio`: `PantallaInicio.kt` (pantalla inicial con foco D-pad al abrir y fila «Continuar viendo»).
- `dev.purpura.tv.ui.reproductor`: `PantallaReproductor.kt`, `CapaControles.kt` (calidad y botón Chat), `ListasControles.kt` (listas de calidad y ajustes de chat de la capa), `PanelChat.kt` (sin foco, `LazyColumn` invertido; `PanelChatSuperpuesto` = modo Superpuesto con margen derecho), `ViewModelChat.kt` (máx. 150 mensajes) y `EstadoChat.kt` (`ModoChat` Lado a lado / Superpuesto / Oculto en `chat_modo`).
- `dev.purpura.tv.player`: `ReproductorActivity` (`ExoPlayer` en `onStart`/`onStop`), `EstadoReproductor`, `ClienteHttp`, `SesionMedios` (`MediaSession` con mandos según `OrigenStream`), `PoliticaRecuperacion` (lógica pura de atrasos/baches de red, probable con reloj virtual) y `MedidorRed` (recuerda la última velocidad medida).
- `dev.purpura.tv.player.mosaico` y `ui.mosaico`: `MosaicoActivity`, `GestorMosaico`/`EstadoMosaico`/`PreferenciasMosaico`/`CapacidadDispositivo`/`DetectorTirones`, `PantallaMosaico`/`DisposicionMosaico`, `PantallaSeleccionMosaico` (hasta 4 directos, 1 principal con audio, calidad secundaria, `mosaico_max_estable`, `mosaico_posicion`).
- `EtiquetasMosaicoActividad`/`ControladorEtiquetasMosaico`: etiquetas de los directos del mosaico (5 s, leídas de forma diferida). `ui.mosaico.ChatMosaico`: columna de chat del mosaico (usa `PanelChat` con título `Chat · canal`, sin foco; solo el directo con sonido).
- `dev.purpura.tv.player.stream`: `StreamResolver` (`OrigenStream`: directo, VOD y clip), `ResolvedorTwitchGql` (GQL + Usher HLS para directos/VODs y MP4 firmado para clips) y `ParserPlaylistMaestra`.
- `app/src/test/java/dev/purpura/tv/...`: pruebas unitarias JUnit.

## Entorno (todo pesado en `E:\`)
- `JAVA_HOME=E:\Android\jdk-21` · `ANDROID_HOME=E:\Android\Sdk` · `GRADLE_USER_HOME=E:\Android\.gradle` · `ANDROID_AVD_HOME=E:\Android\.android\avd`.
- `TWITCH_CLIENT_ID`: Gradle lo lee de la variable de entorno `TWITCH_CLIENT_ID` (o respaldo en `local.properties`) hacia `BuildConfig.TWITCH_CLIENT_ID`; si falta compila con `""`. Nunca imprimir ni registrar su valor.
- Nunca escribir cachés, SDKs ni emuladores en `C:\`.
- `android` CLI disponible en `E:\Android\cli\android.exe`.

## Comandos (usar salida corta)
- Verificación obligatoria: `.\verificar.ps1` (o `powershell -ExecutionPolicy Bypass -File .\verificar.ps1`). Valida `E:\`, ejecuta `assembleDebug lintDebug testDebugUnitTest`, guarda el log en `build\verificar.log` e imprime solo `OK` o las primeras 30 líneas de error.
- APK debug resultante: `app\build\outputs\apk\debug\`.
- Si corres Gradle a mano: `.\gradlew.bat <tarea> --console=plain --quiet` y lee **solo los errores**, nunca el log completo.

## Reglas de arquitectura y foco TV
1. UI 100% enfocada a control remoto (D-pad: arriba/abajo/izq/der/OK/Atrás) con `androidx.tv:tv-material`; nunca usar Leanback clásico ni controles solo táctiles. Muchos controles de TV box solo tienen flechas, OK, Atrás, Inicio y volumen: nada puede depender de Menú, Mute ni Play/Pausa.
2. Foco siempre visible, determinista y restaurable (`focusRestorer` en contenido y `onEnter` + `FocusRequester` por `Destino` en el menú lateral para enfocar el destino actual sin saltar al primer ítem; al elegir destino el foco vuelve al contenido; Atrás en el contenido abre el menú con el foco en la sección actual; con el menú abierto pide confirmar la salida, y Atrás en ese diálogo cancela).
3. El `Player` de Media3 vive en un state holder ligado al ciclo de vida, nunca instanciado dentro de un `@Composable`.
4. Ligereza: cero trabajo pesado en el hilo principal, sin recomposiciones ociosas sobre vídeo en reproducción, tokens cifrados con Android Keystore (nunca en claro ni en logs).
5. Idioma de la UI (`strings.xml`), commits (`feat:`, `fix:`, `chore:`, `refactor:`) y PRs: **español**.
6. Endpoints no oficiales de Twitch solo detrás de `StreamResolver` (nunca dispersos por UI o reproductor).
7. UI responsiva: toda UI usa `DimensionesPantalla`; nada de anchos fijos grandes; probar en 720p, 1080p y 4K.

## Emulador y sesión del dueño
- `purpura_tv_36` corre en `5554` (`-no-snapshot`) con la sesión real del dueño. Nunca reiniciar, apagar ni matar el emulador (`adb emu kill`), ni usar `-read-only`, `-wipe-data` o una segunda instancia; si alguna vez hay que apagarlo, usar `adb -s emulator-5554 shell reboot -p`.
- Instalar siempre con `adb -s emulator-5554 install -r <apk>`. Prohibido desinstalar, `pm clear`, borrar datos o pulsar «Cerrar sesión». Dejarlo encendido al terminar.
- Comprobar con `uiautomator dump` que Ajustes muestra «Conectado» antes y después de cada prueba, y restaurar siempre `wm size reset` y `wm density reset`.
- Probar siempre OK largo con `input keyevent --duration 1500 DPAD_CENTER`, además de Menú.

## Qué NO tocar sin permiso del arquitecto
- `gradle/libs.versions.toml`, dependencias nuevas, `AndroidManifest.xml`, permisos o `minSdk`/`targetSdk`.
- Archivos fuera de la lista exacta declarada en la spec.
- Nunca abrir ni fusionar PRs ni hacer push a `main` desde un obrero.
