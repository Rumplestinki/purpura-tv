# Purpura TV

Cliente ligero y **no oficial** de Twitch para **Android TV / Google TV**, pensado para el control remoto. Hermano de [Purpura](https://github.com/Rumplestinki/purpura) para Windows. **No está afiliado a Twitch.**

## Qué hace
- Directos de los canales que sigues y recomendados.
- Explorar por categorías y Buscar.
- Página del canal con videos y clips, y «Continuar viendo».
- Chat a un lado, superpuesto u oculto, con emotes de 7TV, BTTV y FFZ, y escribir en él.
- Mosaico de hasta 4 directos con chat y calidad por directo.
- Ajustes: tamaño de los menús, color de la app y aviso de directos.

## Instalar
1. Descarga el APK desde [Releases](../../releases) e instálalo en la tele (con Downloader o `adb install`). Android pedirá el permiso de instalar apps una sola vez.
2. Inicia sesión con el código QR o con el código corto.

**Actualizar:** Ajustes → Acerca de → Buscar actualizaciones.

## Cómo obtiene el video
La lista de canales y el chat usan las API oficiales de Twitch. El video usa la misma vía no oficial que la web de Twitch, así que puede dejar de funcionar si Twitch la cambia.

## Privacidad
- La sesión se guarda cifrada en la tele (Android Keystore).
- El historial del chat se pide a `recent-messages.robotty.de` enviando solo el nombre del canal; se puede apagar en Ajustes.
- Buscar versiones nuevas consulta GitHub sin enviar datos de tu cuenta.

## Compilar
Requisitos: JDK 21 y SDK de Android 36 (`JAVA_HOME` y `ANDROID_HOME`); `verificar.ps1` exige además `GRADLE_USER_HOME` (carpeta de caché de Gradle).

Para iniciar sesión necesitas tu propio Client ID: registra una aplicación de tipo **Público** en [dev.twitch.tv/console](https://dev.twitch.tv/console) (no requiere `client_secret`) y defínelo antes de compilar:

```powershell
$env:TWITCH_CLIENT_ID = "<tu-client-id>"
```

También puedes poner `TWITCH_CLIENT_ID=<tu-client-id>` en `local.properties` (ignorado por Git). Sin él la app compila, pero Ajustes muestra un aviso.

Desde la raíz del repositorio, en PowerShell:

```powershell
.\verificar.ps1
```

Ejecuta `assembleDebug lintDebug testDebugUnitTest`, guarda el log en `build\verificar.log` y deja el APK de depuración en `app\build\outputs\apk\debug\`.

**Versión rápida para la TV:** la compilación de depuración va lenta en una TV box. Con `.\verificar.ps1 -Rapida` se genera la versión optimizada (R8 y recursos reducidos) en `app\build\outputs\apk\release\`; instálala con `adb install -r`. Si no configuras firma, se firma con la clave local de depuración y **no sirve para publicar**.

**Firma opcional:** para firmar con tu propia clave, añade a `local.properties` las propiedades `purpura.firma.archivo`, `purpura.firma.clave`, `purpura.firma.alias` y `purpura.firma.claveAlias`.

## Licencia
[MIT](LICENSE).
