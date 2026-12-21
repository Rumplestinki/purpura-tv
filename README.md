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

## Verificación
Ejecutar `.\verificar.ps1` (una vez generado el proyecto Gradle en Fase 1): corre build, lint y tests unitarios devolviendo solo `OK` o los primeros errores recortados.

## Compilar y verificar
Con las variables de entorno apuntando a `E:\` (`JAVA_HOME`, `ANDROID_HOME` y `GRADLE_USER_HOME`), ejecuta desde la raíz del repositorio en PowerShell 5.1:

```powershell
.\verificar.ps1
```

El script ejecuta `.\gradlew.bat assembleDebug lintDebug testDebugUnitTest --console=plain --quiet`, guarda la salida completa en `build\verificar.log` y genera el APK de depuración en `app\build\outputs\apk\debug\`.
