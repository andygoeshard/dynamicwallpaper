# Privacy Policy - Iris: Wallpaper Core

**Developer:** Andrés Aquino  
**Support contact:** andreslumty@gmail.com  
**Last updated:** December 17, 2026

Iris: Wallpaper Core (the "Application") is a personalization tool designed with user privacy as a priority. This policy explains what data the Application processes, why, and with whom it is shared.

## 1. Overview and Local Processing

Iris works under a local processing model. Your settings, image "Packs", custom rules, wallpaper history, downloaded images and cached videos/GIFs are stored on your device. We do not operate our own servers and we do not collect or view your personal photos or videos.

The Application does not require an account. Most features work without sending personal data anywhere.

## 2. Data Processed by the Application

### 2.1 Location data

To synchronize the wallpaper with weather conditions and location-based packs, the Application may process location data:

- **Precise and approximate location (GPS/network):** if you grant permission, coordinates are accessed to obtain the current weather and to evaluate location-based rules/packs, including during background wallpaper updates.
- **Background location:** if you grant it, it is used only so scheduled wallpaper updates can evaluate location-based rules while the app is in the background.
- **Manual city search:** if you do not want to use GPS, you can search for a city manually. The search query is sent to Open-Meteo's geocoding service.
- **Weather processing:** coordinates are sent anonymously to the Open-Meteo API solely to obtain the weather forecast and sun times.
- **Local storage:** the last known location, city name and location-based places you create are stored locally on your device. We do not maintain a server-side history of your movements.

You can deny location permission; in that case, manual city selection and non-location features remain available.

### 2.2 Photos, videos and files

- **System pickers:** the Application uses Android system pickers (Photo Picker and Storage Access Framework / document pickers) so you choose which photos, videos, GIFs or folders the app can access. It does not request broad `READ_MEDIA_IMAGES` or `READ_MEDIA_VIDEO` permissions.
- **Local processing:** media you select is processed on your device. Videos and animated images may be copied to the app's internal storage so they can be played by the live wallpaper service without relying on temporary permissions. Temporary or unreferenced copies are cleaned up periodically.
- **Random folder:** if you use the random gallery feature, you grant access to a folder through the system folder picker; the app only accesses files inside the folder you selected.
- **Downloaded wallpapers:** images downloaded from search or predefined packs are stored in the app's storage and may also be saved to your device's Pictures gallery (for example, `Pictures/Iris`) so you can access them outside the app.
- **No upload:** your personal photos and videos are never uploaded, shared or viewed by the developer.

### 2.3 External content providers

When you use the Search or Predefined Packs features, the Application makes network requests to third-party image providers such as **Unsplash, Pexels and Pixabay**. These requests include the search terms and standard technical information (such as IP address and device/network metadata) necessary to deliver the content, and are subject to each provider's own privacy policy. We do not send your identity or account information to these providers. Remote images and videos are downloaded over HTTPS.

### 2.4 Purchases and subscriptions

The Application offers optional paid subscriptions ("Iris Pro") managed through **Google Play Billing**. Google processes your payment and billing information; we do not receive or store your card details. The Application only stores locally whether your premium entitlement is active. Google's handling of payment data is governed by Google's privacy policy.

### 2.5 Crash reports and diagnostics

The Application uses **Google Firebase Crashlytics** to detect crashes and technical problems, including failures when applying or playing video/GIF wallpapers. Crashlytics may collect:

- crash stack traces and non-fatal error reports;
- app version, operating system version, device model and technical device state;
- diagnostic log messages and custom diagnostic keys (for example, whether the live wallpaper was active, which rule was being applied, and the technical path/URI of the media involved);
- technical installation identifiers used by Firebase Crashlytics.

These diagnostics help us fix bugs. We do not use Crashlytics for advertising or behavioral profiling. Technical data may be processed by Google in other countries, subject to Google's privacy policy and applicable safeguards.

The Application also writes a local diagnostic log on your device. This log is not sent automatically by the developer; it is only shared if you choose to use the "Share diagnostic logs" option in Settings, which opens Android's system share sheet.

### 2.6 Notifications and background work

The Application may schedule local background work and show local notifications, for example to update the wallpaper, notify you of errors, or remind you to activate the live wallpaper for videos/GIFs. These notifications are generated on your device and are not marketing messages.

## 3. Data Sharing

We do not sell your personal data and we do not share it with advertisers or data brokers. Limited processing is performed by:

- **Google Play services / Google Play Billing** for app distribution, purchases and subscriptions;
- **Google Firebase Crashlytics** for crash and error diagnostics;
- **Open-Meteo** for weather forecasts and city geocoding;
- **Unsplash, Pexels and Pixabay** for image search and predefined packs.

These providers may process technical data in other countries according to their own privacy policies and applicable legal safeguards. The Application does not contain advertising SDKs or behavioral analytics SDKs.

## 4. Data Retention and Deletion

- Local data (settings, packs, rules, history, downloaded images, cached videos/GIFs and local diagnostic logs) remains on your device until you delete it in the app, clear the app's storage, or uninstall the Application.
- You can delete unreferenced videos and local diagnostic logs from the app's settings.
- Crashlytics data is retained by Google according to Firebase's retention policies. You can contact us at the email below to request deletion of crash diagnostic data we can associate with your installation, or to ask any privacy question.
- Active subscriptions can be managed or cancelled through Google Play.

## 5. Security

We use HTTPS for connections to external services and keep app data in the Application's private storage. No method of electronic storage or transmission is 100% secure, but we take reasonable measures to protect the information processed by the Application.

## 6. Children's Privacy

The Application is not directed to children under 13 years of age. We do not knowingly collect personal information from children. If you believe a child has provided personal information, please contact us so we can take appropriate action.

## 7. Your Rights

Depending on your country (including the EEA, UK and Argentina), you may have rights to access, correct, delete, restrict or object to the processing of your personal data, and to lodge a complaint with a data protection authority. Because most data is stored only on your device, you can exercise many of these rights directly by deleting the app's data or uninstalling the Application. For data processed by third-party providers, please review their privacy policies. You can also contact us at **andreslumty@gmail.com**.

## 8. Changes to This Policy

We may update this policy from time to time to reflect changes in the Application or legal requirements. We will update the "Last updated" date above. Significant changes will be reflected in the Application or its store listing.

## 9. Contact

For any questions about this policy or the operation of the Application, contact:

**Andrés Aquino**  
andreslumty@gmail.com

---

# Política de Privacidad - Iris: Wallpaper Core

**Desarrollador:** Andrés Aquino  
**Contacto de soporte:** andreslumty@gmail.com  
**Última actualización:** 17 de diciembre de 2026

Iris: Wallpaper Core (la "Aplicación") es una herramienta de personalización diseñada con la privacidad del usuario como prioridad. Esta política explica qué datos procesa la Aplicación, con qué finalidad y con quién se comparten.

## 1. Descripción general y procesamiento local

Iris funciona bajo un modelo de procesamiento local. Tus configuraciones, "Packs" de imágenes, reglas personalizadas, historial de fondos, imágenes descargadas y videos/GIFs en caché se almacenan en tu dispositivo. No operamos servidores propios ni recolectamos ni vemos tus fotos o videos personales.

La Aplicación no requiere una cuenta. La mayoría de las funciones funcionan sin enviar datos personales a ningún servidor.

## 2. Datos que procesa la Aplicación

### 2.1 Datos de ubicación

Para sincronizar el fondo de pantalla con las condiciones meteorológicas y los packs basados en ubicación, la Aplicación puede procesar datos de ubicación:

- **Ubicación precisa y aproximada (GPS/red):** si otorgás el permiso, se accede a las coordenadas para obtener el clima actual y evaluar reglas/packs basados en ubicación, incluso durante actualizaciones en segundo plano.
- **Ubicación en segundo plano:** si la otorgás, se usa únicamente para que las actualizaciones programadas puedan evaluar reglas basadas en ubicación mientras la app está en segundo plano.
- **Búsqueda manual de ciudad:** si no querés usar GPS, podés buscar una ciudad manualmente. La consulta se envía al servicio de geocodificación de Open-Meteo.
- **Procesamiento del clima:** las coordenadas se envían de forma anónima a la API de Open-Meteo únicamente para obtener el pronóstico del tiempo y los horarios de salida/puesta del sol.
- **Almacenamiento local:** la última ubicación conocida, el nombre de la ciudad y los lugares basados en ubicación que crees se guardan localmente en tu dispositivo. No mantenemos un historial de tus desplazamientos en servidores.

Podés denegar el permiso de ubicación; en ese caso, la selección manual de ciudad y las funciones que no dependen de ubicación siguen disponibles.

### 2.2 Fotos, videos y archivos

- **Selectores del sistema:** la Aplicación usa los selectores del sistema de Android (Photo Picker y Storage Access Framework / selectores de documentos) para que vos elijas qué fotos, videos, GIFs o carpetas puede acceder la app. No solicita permisos amplios `READ_MEDIA_IMAGES` ni `READ_MEDIA_VIDEO`.
- **Procesamiento local:** los archivos que seleccionás se procesan en tu dispositivo. Los videos e imágenes animadas pueden copiarse al almacenamiento interno de la app para que el servicio de fondo animado los reproduzca sin depender de permisos temporales. Las copias temporales o no referenciadas se limpian periódicamente.
- **Carpeta aleatoria:** si usás la función de galería aleatoria, otorgás acceso a una carpeta mediante el selector de carpetas del sistema; la app solo accede a archivos dentro de la carpeta que elegiste.
- **Fondos descargados:** las imágenes descargadas desde búsqueda o packs predefinidos se guardan en el almacenamiento de la app y pueden guardarse también en la galería de tu dispositivo (por ejemplo, `Pictures/Iris`) para que puedas acceder a ellas fuera de la app.
- **Sin subida:** tus fotos y videos personales nunca se suben, comparten ni son vistos por el desarrollador.

### 2.3 Proveedores externos de contenido

Cuando usás las funciones de Búsqueda o Packs Predefinidos, la Aplicación realiza solicitudes de red a proveedores externos de imágenes como **Unsplash, Pexels y Pixabay**. Estas solicitudes incluyen los términos de búsqueda e información técnica estándar (como la dirección IP y metadatos del dispositivo/red) necesarias para entregar el contenido, y se rigen por la política de privacidad de cada proveedor. No enviamos tu identidad ni datos de cuenta a estos proveedores. Las imágenes y videos remotos se descargan por HTTPS.

### 2.4 Compras y suscripciones

La Aplicación ofrece suscripciones opcionales de pago ("Iris Pro") gestionadas mediante **Google Play Billing**. Google procesa tu pago y tu información de facturación; nosotros no recibimos ni almacenamos los datos de tu tarjeta. La Aplicación solo guarda localmente si tu suscripción premium está activa. El tratamiento de los datos de pago por parte de Google se rige por la política de privacidad de Google.

### 2.5 Informes de fallos y diagnóstico

La Aplicación usa **Google Firebase Crashlytics** para detectar fallos y problemas técnicos, incluidos los errores al aplicar o reproducir fondos de video/GIF. Crashlytics puede recopilar:

- trazas de fallos (stack traces) e informes de errores no fatales;
- versión de la app, versión del sistema operativo, modelo del dispositivo y estado técnico del dispositivo;
- mensajes de log de diagnóstico y claves de diagnóstico personalizadas (por ejemplo, si el fondo animado estaba activo, qué regla se estaba aplicando y la ruta/URI técnica del archivo involucrado);
- identificadores técnicos de instalación utilizados por Firebase Crashlytics.

Estos diagnósticos nos ayudan a corregir errores. No usamos Crashlytics para publicidad ni para perfilado de comportamiento. Los datos técnicos pueden ser procesados por Google en otros países, según la política de privacidad de Google y las garantías aplicables.

La Aplicación también escribe un log de diagnóstico local en tu dispositivo. Ese log no se envía automáticamente al desarrollador; solo se comparte si vos elegís la opción "Compartir logs de diagnóstico" en Configuración, que abre el selector de compartir del sistema Android.

### 2.6 Notificaciones y trabajo en segundo plano

La Aplicación puede programar trabajo local en segundo plano y mostrar notificaciones locales, por ejemplo para actualizar el fondo de pantalla, avisarte de errores o recordarte activar el fondo animado para videos/GIFs. Estas notificaciones se generan en tu dispositivo y no son mensajes de marketing.

## 3. Compartición de datos

No vendemos tus datos personales ni los compartimos con anunciantes o corredores de datos. Realizan un procesamiento limitado:

- **Google Play services / Google Play Billing** para la distribución de la app y las compras/suscripciones;
- **Google Firebase Crashlytics** para diagnósticos de fallos y errores;
- **Open-Meteo** para pronósticos del clima y geocodificación de ciudades;
- **Unsplash, Pexels y Pixabay** para búsqueda de imágenes y packs predefinidos.

Estos proveedores pueden procesar datos técnicos en otros países según sus propias políticas de privacidad y las garantías legales aplicables. La Aplicación no contiene SDKs de publicidad ni de analítica de comportamiento.

## 4. Conservación y eliminación de datos

- Los datos locales (configuraciones, packs, reglas, historial, imágenes descargadas, videos/GIFs en caché y logs de diagnóstico locales) permanecen en tu dispositivo hasta que los borres en la app, borres los datos de la app o desinstales la Aplicación.
- Podés borrar videos no usados y logs de diagnóstico locales desde la configuración de la app.
- Los datos de Crashlytics son conservados por Google según las políticas de retención de Firebase. Podés escribirnos al correo de abajo para solicitar la eliminación de datos de diagnóstico que podamos asociar con tu instalación, o para hacer cualquier consulta de privacidad.
- Las suscripciones activas se pueden gestionar o cancelar desde Google Play.

## 5. Seguridad

Usamos HTTPS para las conexiones con servicios externos y mantenemos los datos de la app en el almacenamiento privado de la Aplicación. Ningún método de almacenamiento o transmisión electrónica es 100 % seguro, pero tomamos medidas razonables para proteger la información procesada por la Aplicación.

## 6. Privacidad de los menores

La Aplicación no está dirigida a menores de 13 años. No recopilamos conscientemente información personal de menores. Si considerás que un menor proporcionó información personal, contactanos para que podamos tomar las medidas correspondientes.

## 7. Tus derechos

Según tu país (incluidos el EEE, Reino Unido y Argentina), podés tener derecho a acceder, rectificar, eliminar, limitar u oponerte al tratamiento de tus datos personales, y a presentar una reclamación ante una autoridad de protección de datos. Como la mayor parte de los datos se guarda solo en tu dispositivo, podés ejercer muchos de estos derechos directamente borrando los datos de la app o desinstalando la Aplicación. Para los datos procesados por proveedores externos, revisá sus políticas de privacidad. También podés contactarnos a **andreslumty@gmail.com**.

## 8. Cambios en esta política

Podemos actualizar esta política ocasionalmente para reflejar cambios en la Aplicación o requisitos legales. Actualizaremos la fecha de "Última actualización" arriba. Los cambios significativos se reflejarán en la Aplicación o su ficha de la tienda.

## 9. Contacto

Para cualquier duda sobre esta política o el funcionamiento de la Aplicación, escribinos a:

**Andrés Aquino**  
andreslumty@gmail.com
