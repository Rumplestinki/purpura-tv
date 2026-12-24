# Purpura TV

Cliente ligero y **no oficial** de Twitch para **Android TV / Google TV**, pensado para el control remoto. Hermano de [Purpura](https://github.com/Rumplestinki/purpura) para Windows. **No está afiliado a Twitch.**

## Qué hace
- **Inicio** con directos destacados y filas variadas: canales que podrían gustarte, categorías, drops, clips y «Continuar viendo».
- **Siguiendo** con pestañas: Resumen, En vivo, Videos, Categorías y Canales, con los próximos directos de tus canales.
- **Explorar** por categorías o canales en vivo, con filtros por etiqueta e idioma y orden; y **Buscar**.
- Página del canal con videos y clips; en videos y clips, mantén ◀ o ▶ para moverte cada vez más rápido.
- Chat a un lado, superpuesto en cualquiera de las 4 esquinas u oculto, con insignias, menciones resaltadas, bits con su icono, avisos de subs, rachas y moderación, emotes de 7TV, BTTV y FFZ, GIF quietos o animados (estos desde Android 9), y escribir en él.
- Mosaico de hasta 4 directos con chat y calidad por directo o de todos los demás a la vez; agrega, quita o cambia el principal sin salir.
- Ajustes: tamaño de los menús, color de la app y aviso de directos.

## Instalar
Descarga la última versión desde <https://github.com/Rumplestinki/purpura-tv/releases/latest>. El archivo es `purpura-tv.apk` (pesa unos 3 MB) y requiere **Android 8.0 o posterior**.

Purpura TV no está en Google Play, así que Android puede avisar de que viene de fuera de la tienda. Descárgala solo desde esta página.

### Desde la tele
1. Instala **Downloader by AFTVnews** desde Google Play en la tele (si no aparece, busca «aftvnews»).
2. Abre Downloader, escribe el código **1008970** y pulsa «Go». Puede salir unos segundos una página con el enlace: espera y la descarga empieza sola.
3. La primera vez, Android pide permitir que Downloader instale apps: actívalo y vuelve atrás.
4. Pulsa «Instalar».

El código abre `https://github.com/Rumplestinki/purpura-tv/releases/latest/download/purpura-tv.apk`, que siempre es la última versión.

### Desde una computadora
Con la depuración activada en la tele, descarga el `.apk` e instálalo con `adb`:

```sh
adb connect <ip-de-la-tele>:5555
adb install purpura-tv.apk
```

### Iniciar sesión
Abre la app, ve a **Ajustes** y escanea el código QR con el celular o escribe el código en `twitch.tv/activate`. Cada persona usa su propia cuenta de Twitch y no hay que configurar nada más.

**Actualizar:** Ajustes → Acerca de → Buscar actualizaciones.

## Probado en
- **Xiaomi TV Box S (3.ª generación):** Google TV con Android 14 y 2 GB de RAM. Funciona bien: directos a 1080p60, chat y mosaico de 4 directos.

En otros aparatos con Android TV o Google TV debería funcionar, pero todavía no se ha probado. Si la pruebas en otro dispositivo, puedes contar cómo va en [Issues](../../issues).

## Cómo obtiene el video
La lista de canales y el chat usan las API oficiales de Twitch. El video usa la misma vía no oficial que la web de Twitch, así que puede dejar de funcionar si Twitch la cambia. Los filtros y espectadores de Explorar salen de la misma lista pública que usa la web de Twitch, sin tu cuenta; si no responde, Explorar sigue funcionando con la API oficial, con menos filtros.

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
