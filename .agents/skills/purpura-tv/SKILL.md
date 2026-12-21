---
name: purpura-tv
description: >
  Guía de una página del proyecto Purpura Android TV: arquitectura, comandos
  cortos, entorno en E:\Android, reglas de foco D-pad y qué no tocar.
---

# Purpura TV — Guía rápida del repo

## Qué es
Cliente ligero y no oficial de Twitch para Android TV / Google TV (Kotlin + Jetpack Compose for TV + Media3). Referencia funcional (solo lectura): `C:\Users\rumpl\Dev\purpura` (NO copiar código Windows/egui/Streamlink/DPAPI).

## Entorno (todo pesado en `E:\`)
- `JAVA_HOME=E:\Android\jdk-21` · `ANDROID_HOME=E:\Android\Sdk` · `GRADLE_USER_HOME=E:\Android\.gradle` · `ANDROID_AVD_HOME=E:\Android\.android\avd`.
- Nunca escribir cachés, SDKs ni emuladores en `C:\`.
- `android` CLI disponible en `E:\Android\cli\android.exe`.

## Comandos (usar salida corta)
- Verificación obligatoria (tras bootstrap Gradle): `powershell -ExecutionPolicy Bypass -File .\verificar.ps1`
- Si corres Gradle a mano: `.\gradlew.bat <tarea> --console=plain --quiet` y lee **solo los errores**, nunca el log completo.

## Reglas de arquitectura y foco TV
1. UI 100% enfocada a control remoto (D-pad: arriba/abajo/izq/der/OK/Atrás) con `androidx.tv:tv-material`; nunca usar Leanback clásico ni controles solo táctiles.
2. Foco siempre visible, determinista y restaurable (`focusRestorer`, sin trampas de foco ni foco perdido al navegar o abrir/cerrar overlay del reproductor).
3. El `Player` de Media3 vive en un state holder ligado al ciclo de vida, nunca instanciado dentro de un `@Composable`.
4. Ligereza: cero trabajo pesado en el hilo principal, sin recomposiciones ociosas sobre vídeo en reproducción, tokens cifrados con Android Keystore (nunca en claro ni en logs).
5. Idioma de la UI, commits (`feat:`, `fix:`, `refactor:`) y PRs: **español**.

## Qué NO tocar sin permiso del arquitecto
- `gradle/libs.versions.toml`, dependencias nuevas, `AndroidManifest.xml`, permisos o `minSdk`/`targetSdk`.
- Archivos fuera de la lista exacta declarada en la spec.
- Nunca abrir ni fusionar PRs ni hacer push a `main` desde un obrero.
