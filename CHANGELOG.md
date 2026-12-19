# Changelog - Iris: Wallpaper Core

**Versión actual recomendada:** 3.5.4 (Build 42)

## Version 3.5.4 (Build 42) - 18 de diciembre de 2026

### Reproducción de video en Samsung/Exynos
- Activamos el **fallback de decodificadores** de ExoPlayer: si el decodificador principal falla (por ejemplo `OMX.Exynos.avc.dec` al configurar H.264 720x1280), el reproductor prueba automáticamente el siguiente decodificador disponible, incluido software.
- Se registra en los logs de diagnóstico la lista de decodificadores AVC disponibles en el dispositivo, para saber si hay alternativa cuando falle el hardware.
- Si todos los decodificadores fallan, se muestra el primer cuadro del video y se reporta el error exacto a Crashlytics/logs.
- Al borrar el paquete activo ahora se aplica el nuevo paquete activo de inmediato, evitando que quede la foto vieja del paquete borrado.
- Esta versión incluye además todas las correcciones de 3.5.3: compras Pro instantáneas, paquetes iniciales persistentes, intervalo de actualización correcto, cambio de ciudad inmediato, favoritos locales corregidos, mejor limpieza de imágenes temporales, menos ruido en Crashlytics, descargas de packs con límites y arreglos de caché/estadísticas.

### Correcciones incluidas de 3.5.3
- Corregida una descarga infinita de imágenes remotas en el fondo animado.
- Las suscripciones/compra de Iris Pro se activan al instante y se refrescan al volver a la app.
- Los paquetes iniciales se guardan correctamente: crear o borrar paquetes ya no pierde los predeterminados.
- La próxima actualización usa el intervalo configurado y muestra correctamente cuando las actualizaciones están desactivadas.
- Elegir una ciudad actualiza el clima y el fondo al instante.
- Favoritos locales de video ya no intentan descargarse de internet; si falta elegir un horario/clima se muestra un aviso.
- Mejor limpieza automática de imágenes temporales/recortadas que ya no usa ninguna regla.
- El proceso del fondo animado ya no inicializa cobros ni alarmas duplicadas; reintentos de video limitados.
- Menos errores de red reportados a Crashlytics y claves de diagnóstico más seguras.
- Descargas de paquetes con límite de concurrencia y tamaño máximo de imagen.

## Version 3.5.4 (Build 42) - December 18, 2026

### Video playback on Samsung/Exynos
- Enabled ExoPlayer **decoder fallback**: if the primary decoder fails (for example `OMX.Exynos.avc.dec` while configuring H.264 720x1280), the player automatically tries the next available decoder, including software decoders.
- The diagnostics log now lists the available AVC decoders on the device, so we can tell whether an alternative exists when the hardware decoder fails.
- If every decoder fails, the video's first frame is shown and the exact error is reported to Crashlytics/logs.
- Deleting the active pack now applies the new active pack immediately so the deleted pack's old wallpaper does not remain.
- This release also includes all fixes from 3.5.3: instant Pro purchases, persisted initial packs, correct update interval, immediate city changes, fixed local video favorites, better temp image cleanup, less Crashlytics noise, bounded pack downloads and cache/stat fixes.

### Fixes included from 3.5.3
- Fixed an infinite download loop for remote images on the live wallpaper.
- Iris Pro purchases/subscriptions unlock instantly and refresh when returning to the app.
- Initial packs are saved correctly: adding/deleting packs no longer loses defaults.
- Next update time uses the configured interval and displays correctly when updates are off.
- Choosing a city updates weather and wallpaper immediately.
- Local video favorites no longer try to download from the internet; shows a clear message if no slot is selected.
- Improved cleanup of unused temporary/cropped images.
- Live wallpaper process no longer initializes duplicate billing/alarms; video retries are capped.
- Fewer network errors reported to Crashlytics and safer diagnostic keys.
- Pack downloads limited in concurrency and maximum image size.

## Version 3.5.3 (Build 41) - 18 de diciembre de 2026

### Correcciones y estabilidad
- Corregida una descarga infinita de imágenes remotas en el fondo animado.
- Las suscripciones/compra de Iris Pro ahora se activan al instante y se refrescan al volver a la app.
- Los paquetes iniciales ahora se guardan correctamente: crear o borrar paquetes ya no pierde los predeterminados.
- La próxima actualización usa el intervalo configurado y se muestra correctamente cuando las actualizaciones están desactivadas.
- Elegir una ciudad ahora actualiza el clima y el fondo al instante.
- Favoritos locales de video ya no intentan descargarse de internet; si falta elegir un horario/clima se muestra un aviso claro.
- Mejor limpieza automática de imágenes temporales/recortadas que ya no usa ninguna regla.
- Más estabilidad en segundo plano: el proceso del fondo animado ya no inicializa cobros ni alarmas duplicadas, los reintentos de video están limitados y el reproductor retoma correctamente.
- Menos errores de red reportados a Crashlytics y claves de diagnóstico más seguras.
- Descargas de paquetes con límite de concurrencia y tamaño máximo de imagen.
- Correcciones misceláneas: conteo de reglas sin contar vacías, caché de búsquedas sin duplicados y liberación correcta de miniaturas de video.

## Version 3.5.3 (Build 41) - December 18, 2026

### Fixes and stability
- Fixed an infinite download loop for remote images on the live wallpaper.
- Iris Pro purchases/subscriptions now unlock instantly and refresh when returning to the app.
- Initial packs are now saved correctly: adding or deleting packs no longer loses the default ones.
- The next update time uses the configured interval and displays correctly when updates are disabled.
- Choosing a city now updates weather and wallpaper immediately.
- Local video favorites no longer try to download from the internet; a clear message is shown if no time/weather slot is selected.
- Improved automatic cleanup of temporary/cropped images no longer referenced by any rule.
- Better background stability: the live wallpaper process no longer initializes duplicate billing or alarms, video retries are capped and playback state recovers properly.
- Fewer network errors reported to Crashlytics and safer diagnostic keys.
- Pack downloads are limited in concurrency and maximum image size.
- Miscellaneous fixes: rule counts ignore empty entries, search cache avoids duplicates, and video thumbnails release resources correctly.

## Version 3.5.2 (Build 40) - 18 de diciembre de 2026

### Reproducción de video mejorada
- Reemplazamos el reproductor del fondo animado por **ExoPlayer (Media3)** para mejorar la compatibilidad con reels y videos descargados de Instagram u otras fuentes.
- El video ahora se escala para cubrir la pantalla y se reproduce en bucle.
- Desactivamos la pista de audio del video en el fondo de pantalla para evitar fallos de reproducción y consumo innecesario.
- Si un video sigue sin poder reproducirse en el dispositivo, se muestra su primer cuadro y se registra el código de error para diagnóstico.
- Agregamos más logs del reproductor (estado, primer cuadro, errores) para detectar problemas de formato o códec.

## Version 3.5.2 (Build 40) - December 18, 2026

### Improved video playback
- Replaced the animated wallpaper player with **ExoPlayer (Media3)** to improve compatibility with reels and videos downloaded from Instagram and other sources.
- Videos are now scaled to cover the screen and loop continuously.
- Disabled the video audio track for wallpapers to avoid playback failures and unnecessary resource usage.
- If a video still cannot be played on the device, its first frame is shown and the error code is logged for diagnostics.
- Added more player logs (state, first frame, errors) to identify format or codec issues.

## Version 3.5.1 (Build 39) - 17 de diciembre de 2026

### Videos descargados y compatibilidad
- Mejoramos la detección de videos descargados de Instagram u otras fuentes que llegan con nombre sin extensión o tipo de archivo genérico: ahora se reconoce el contenido real del archivo, no solo el nombre.
- El selector de videos ahora también muestra archivos descargados guardados con tipo genérico `application/octet-stream`.
- Mejoramos la verificación de reproducción: ya no depende de que el archivo informe una duración; ahora comprueba que tenga una pista de video real.
- Si un video no se puede reproducir en el dispositivo, la app muestra su primer cuadro como fondo estático en lugar de dejar el fondo vacío.
- Agregamos más diagnósticos de selección y reproducción de video para detectar problemas de compatibilidad.
- Si no hay conexión, se usa el último clima conocido para que las reglas de clima sigan funcionando correctamente.

## Version 3.5.1 (Build 39) - December 17, 2026

### Downloaded videos and compatibility
- Improved detection of videos downloaded from Instagram and other sources that have extension-less names or a generic file type: the app now inspects the actual file contents, not just the name.
- The video picker now also shows downloaded files saved with the generic `application/octet-stream` type.
- Improved playback validation: it no longer depends on the file reporting a duration and now checks for a real video track.
- If a video cannot be played on the device, the app shows its first frame as a static wallpaper instead of leaving the wallpaper empty.
- Added more video selection and playback diagnostics to help identify compatibility issues.
- When offline, the last known weather is reused so weather-based rules keep working correctly.

## Version 3.5 (Build 37) - 17 de diciembre de 2026

### Fondos de video y GIF
- Mejoramos la forma en que Iris cambia entre fotos, videos y GIFs cuando cambia el clima o la hora.
- Ahora se elige una sola regla ganadora por actualización, evitando que una imagen reemplace un video o GIF de forma impredecible.
- Los videos y GIFs elegidos para reglas se copian al almacenamiento interno de la app para que funcionen sin depender de permisos temporales.
- Los GIF y WebP animados se reproducen correctamente en el fondo animado.
- Las copias de video se reutilizan y limpian automáticamente para no llenar el almacenamiento.
- Si aplicás una regla de video/GIF pero Iris no está configurado como fondo animado, la app te lo avisa para que puedas activarlo.
- Si elegís un video manualmente, las actualizaciones de solo imágenes ya no lo reemplazan.

### Reglas y programación
- Las reglas de hora fija ahora funcionan por paquete y se reprograman correctamente si cambiás la zona horaria o la hora del dispositivo.
- Si una actualización programada se retrasa (por ejemplo, por ahorro de batería), igual se aplica la regla de la hora fija correspondiente.
- Borrar una regla de hora fija para la pantalla de inicio o bloqueo ya no cancela la alarma de la otra.
- Ahora se pueden crear y borrar reglas de temperatura desde la interfaz.
- Las reglas de temperatura respetan el estado de Iris Pro.
- Agregamos la opción de borrar todas las reglas de cada categoría.
- Al instalar un paquete sobre uno existente ahora podés elegir entre Combinar reglas o Reemplazar reglas, con confirmación antes de reemplazar.
- Mejoramos el resumen de próximos cambios para mostrar también qué se aplicó por última vez.

### Almacenamiento y rendimiento
- Nueva sección de almacenamiento de videos en Configuración, con tamaño usado y limpieza manual.
- Limpieza automática de copias internas que ya no usa ninguna regla.
- Copias de videos deduplicadas: elegir el mismo archivo dos veces no ocupa espacio dos veces.
- El fondo animado responde más rápido a los cambios y no hace trabajo innecesario con la pantalla apagada.

### Privacidad, Play Store y diagnóstico
- Usamos los selectores del sistema de Android para fotos, videos, GIFs y carpetas, sin pedir permisos amplios de galería.
- Eliminamos los permisos READ_MEDIA_IMAGES, READ_MEDIA_VIDEO y READ_EXTERNAL_STORAGE para cumplir la política de Google Play.
- El álbum aleatorio ahora usa una carpeta elegida por el usuario con el selector del sistema.
- Agregamos reportes de fallos y errores técnicos con Firebase Crashlytics, enfocados en problemas de fondos animados y reproducción.
- Nueva opción en Configuración para compartir o borrar logs de diagnóstico.
- Actualizamos nuestra Política de Privacidad para reflejar los servicios y funciones actuales.

### Correcciones
- Eliminamos notificaciones falsas de error como "Job was cancelled" cuando el sistema pausa una actualización normal.
- Corregimos errores de horarios en dispositivos con idiomas o zonas horarias especiales.
- Mejoramos la confiabilidad general de las actualizaciones en segundo plano.

---

## Version 3.5 (Build 37) - December 17, 2026

### Video and GIF wallpapers
- Improved switching between photos, videos and GIFs when the weather or time changes.
- A single winning rule is now selected per update, preventing images and videos from overwriting each other unpredictably.
- Videos and GIFs selected for rules are copied to internal app storage so they do not depend on temporary permissions.
- Animated GIFs and WebPs now play correctly on the live wallpaper.
- Video copies are reused and cleaned up automatically to save storage space.
- If a video/GIF rule is applied while Iris is not set as the live wallpaper, the app now lets you know so you can activate it.
- Manually selected videos are no longer replaced by image-only scheduled updates.

### Rules and scheduling
- Fixed-time rules are now stored per pack and reschedule correctly when the device time zone or clock changes.
- Delayed background updates still apply the matching fixed-time rule.
- Deleting a fixed-time home or lock rule no longer cancels the alarm for the other target.
- Temperature rules can now be created and deleted from the UI.
- Temperature rules respect the Iris Pro status.
- Added a "Clear all" action for each rule category.
- When installing a pack over an existing one, you can now choose between Merge rules and Replace rules, with a confirmation before replacing.
- Improved the upcoming changes summary to also show the last applied item.

### Storage and performance
- New video storage section in Settings with usage size and manual cleanup.
- Automatic cleanup of unused internal copies.
- Deduplicated video copies: choosing the same file twice no longer uses double the space.
- The live wallpaper reacts faster to changes and avoids unnecessary work while the screen is off.

### Privacy, Play Store and diagnostics
- We now use Android system pickers for photos, videos, GIFs and folders, without requesting broad gallery permissions.
- Removed READ_MEDIA_IMAGES, READ_MEDIA_VIDEO and READ_EXTERNAL_STORAGE permissions to comply with Google Play policy.
- The random gallery now uses a user-selected folder through the system folder picker.
- Added crash and technical error reporting with Firebase Crashlytics, focused on animated wallpaper and playback issues.
- New Settings option to share or clear diagnostic logs.
- Updated our Privacy Policy to reflect the current services and features.

### Fixes
- Fixed false error notifications such as "Job was cancelled" when the system pauses a normal background update.
- Fixed time-related issues on devices with special languages or time zones.
- General reliability improvements for background updates.

---

## Notas cortas para Google Play Store

### Español

Novedades en Iris 3.5.4: videos más compatibles en Samsung/Exynos y reproducción en bucle, correcciones al borrar paquetes, compras Pro instantáneas, paquetes iniciales guardados, mejor limpieza de almacenamiento, actualizaciones más confiables y menos errores. También selectores del sistema para fotos/videos y logs de diagnóstico.

### English

What's new in Iris 3.5.4: more compatible video playback on Samsung/Exynos with looping, fixed pack deletion, instant Pro purchases, saved initial packs, better storage cleanup, more reliable updates and fewer errors. Plus system pickers for photos/videos and diagnostic logs.
