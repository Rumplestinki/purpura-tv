# Purpura TV

Cliente ligero y no oficial de Twitch para **Android TV / Google TV**, inspirado en [Purpura](https://github.com/Rumplestinki/purpura) (escritorio Windows).

## Stack
- **Kotlin + Jetpack Compose for TV** (`androidx.tv:tv-material`, 10-foot UI / D-pad)
- **Media3 / ExoPlayer** para reproducción HLS de baja latencia
- **API oficial Helix** de Twitch (Device Code Flow) + IRC + emotes 7TV / BTTV / FFZ

## Entorno local (Windows · SSD `E:\`)
- `JAVA_HOME=E:\Android\jdk-21`
- `ANDROID_HOME=E:\Android\Sdk`
- `ANDROID_USER_HOME=E:\Android\.android`
- `ANDROID_AVD_HOME=E:\Android\.android\avd`
- `GRADLE_USER_HOME=E:\Android\.gradle`
- Android CLI: `E:\Android\cli\android.exe`

## Client ID de Twitch
Para iniciar sesión con Device Code Flow registra una aplicación de tipo **Público** en [dev.twitch.tv/console](https://dev.twitch.tv/console) (no requiere `client_secret`) y define la variable de entorno `TWITCH_CLIENT_ID` antes de compilar:

```powershell
$env:TWITCH_CLIENT_ID = "<tu-client-id>"
```

Si prefieres configurarlo por proyecto, también puedes añadir `TWITCH_CLIENT_ID=<tu-client-id>` en `local.properties` (ignorado por Git). Si no se configura, la app compila igualmente y muestra el aviso correspondiente en **Ajustes**.

## Compilar y verificar
Con las variables de entorno apuntando a `E:\` (`JAVA_HOME`, `ANDROID_HOME` y `GRADLE_USER_HOME`), ejecuta desde la raíz del repositorio en PowerShell 5.1:

```powershell
.\verificar.ps1
```

El script ejecuta `.\gradlew.bat assembleDebug lintDebug testDebugUnitTest --console=plain --quiet`, guarda la salida completa en `build\verificar.log` y genera el APK de depuración en `app\build\outputs\apk\debug\`.

## Versión rápida para la TV
La compilación de depuración va lenta en la TV box. Para probar con la app optimizada (R8 y recursos reducidos):

```powershell
.\verificar.ps1 -Rapida
adb install -r app\build\outputs\apk\release\app-release.apk
```

Imprime `OK` y la ruta y tamaño del APK. Está firmada con la clave local de depuración, por lo que se instala encima de la versión actual conservando la sesión; **no sirve para publicar**.
