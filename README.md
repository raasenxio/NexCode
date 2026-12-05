
<!--
NEXCODE
Tu código. Tu entorno.
-->

<h1 align="center">
  <br>
  <b>⚡ NEXCODE</b>
  <br>
</h1>

<h3 align="center">Tu código. Tu entorno.</h3>

<h4 align="center">
  Un entorno de desarrollo integrado (IDE) profesional,
  diseñado especialmente para dispositivos Android.
  <br>
  Desarrollado con Kotlin y Jetpack Compose.
</h4>

<p align="center">
  <img src="https://img.shields.io/badge/Plataforma-Android-1689E8?logo=android&logoColor=white" alt="Android">
  <img src="https://img.shields.io/badge/Lenguaje-Kotlin-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Interfaz-Jetpack%20Compose-4285F4" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/SDK%20Mínimo-26-35A9FF" alt="SDK mínimo">
  <img src="https://img.shields.io/badge/Estado-En%20desarrollo-orange" alt="En desarrollo">
</p>

<p align="center">
  <a href="#acerca-de">Acerca de</a> |
  <a href="#características">Características</a> |
  <a href="#compatibilidad">Compatibilidad</a> |
  <a href="#descargas">Descargas</a> |
  <a href="#instalación">Instalación</a> |
  <a href="#tecnologías">Tecnologías</a> |
  <a href="#arquitectura">Arquitectura</a> |
  <a href="#hoja-de-ruta">Hoja de ruta</a> |
  <a href="#contribuciones">Contribuciones</a> |
  <a href="#licencia">Licencia</a>
</p>

---

## Acerca de

**NEXCODE** es un entorno de desarrollo integrado (IDE) móvil, creado para ofrecer una experiencia de programación profesional directamente desde dispositivos Android.

Inspirado en la organización y el flujo de trabajo de entornos de desarrollo modernos como Visual Studio Code, NEXCODE busca ofrecer una interfaz propia, una arquitectura modular y una experiencia adaptada a dispositivos móviles.

El objetivo del proyecto es transformar los teléfonos Android en entornos de desarrollo portátiles, donde los usuarios puedan administrar proyectos, editar código fuente y acceder a herramientas de programación.

### Nuestra filosofía

- Funcionamiento local como prioridad.
- Sin publicidad.
- Sin suscripciones obligatorias.
- Sin cuentas obligatorias para la edición local.
- Sin restricciones artificiales de funcionalidades.
- Administración privada de archivos.
- Arquitectura modular y fácil de mantener.
- Experiencia profesional de programación móvil.

## Características

NEXCODE está organizado en cinco áreas principales de desarrollo.

### ESPACIO DE TRABAJO

- Crear y administrar proyectos.
- Explorar archivos y directorios.
- Crear archivos y carpetas.
- Renombrar y eliminar documentos.
- Copiar y mover archivos.
- Abrir proyectos existentes.
- Administrar documentos recientes.

### EDITOR DE CÓDIGO

- Resaltado de sintaxis.
- Numeración de líneas.
- Pestañas para múltiples documentos.
- Selección y edición de código.
- Deshacer y rehacer cambios.
- Buscar y reemplazar texto.
- Sangría automática.
- Tamaño de fuente configurable.
- Resaltado de línea actual.
- Desplazamiento horizontal y vertical.

### TERMINAL

- Consola integrada.
- Entrada de comandos.
- Historial de comandos.
- Resultados de ejecución.
- Mensajes de error.
- Administración de sesiones.

### EXTENSIONES

- Arquitectura modular de extensiones.
- Compatibilidad con lenguajes.
- Formateadores de código.
- Herramientas de desarrollo.
- Integraciones adicionales.

### CONFIGURACIÓN

- Temas oscuro y claro.
- Personalización de colores.
- Preferencias del editor.
- Configuración de fuentes.
- Preferencias de guardado automático.
- Configuración de almacenamiento.
- Opciones de recuperación de sesiones.

*Las funcionalidades se desarrollarán progresivamente. Su disponibilidad dependerá del avance de cada módulo.*

## Compatibilidad

NEXCODE está diseñado para funcionar en teléfonos inteligentes con Android.

| Requisito | Especificación |
|---|---|
| Plataforma | Android |
| Versión mínima | Android 8.0 Oreo |
| SDK mínimo | API 26 |
| Lenguaje | Kotlin |
| Framework de interfaz | Jetpack Compose |
| Nombre del paquete | com.nexcode.ide |
| Tipo de aplicación | Android nativa |

### Requisitos recomendados

- Android 8.0 o superior.
- Espacio disponible en el almacenamiento interno.
- Memoria RAM suficiente para proyectos grandes.
- Conexión a Internet para descargar herramientas o dependencias externas.

La edición y administración de archivos locales están diseñadas para funcionar sin conexión a Internet.

## Descargas

Puedes descargar NEXCODE desde la sección oficial de versiones de GitHub.

<p align="center">
  <a href="../../releases">
    <img src="https://img.shields.io/badge/Descargar-NEXCODE%20APK-1689E8?style=for-the-badge&logo=android&logoColor=white" alt="Descargar NEXCODE">
  </a>
</p>

Visita la sección de versiones para encontrar el APK disponible más reciente.

Cada versión incluirá su número correspondiente y el archivo de instalación.

## Instalación

NEXCODE puede instalarse directamente en un teléfono Android. No necesitas Android Studio para instalar el APK.

### Paso 1 — Descargar

1. Ingresa a la sección oficial de <a href="../../releases">NEXCODE Releases</a>.
2. Selecciona la versión más reciente disponible.
3. Descarga el archivo con extensión `.apk`.

### Paso 2 — Instalar

1. Abre la carpeta de Descargas de tu dispositivo Android.
2. Busca el archivo APK de NEXCODE.
3. Pulsa sobre el archivo.
4. Si Android lo solicita, permite la instalación desde esa fuente.
5. Confirma la instalación.

### Paso 3 — Iniciar

1. Busca el ícono de NEXCODE en tu dispositivo.
2. Abre la aplicación.
3. Explora el entorno de desarrollo.
4. Comienza a crear y administrar tus proyectos.

<p align="center">
  <b>¡Todo listo para programar!</b>
</p>

> Descarga NEXCODE únicamente desde su repositorio oficial de GitHub.

## Tecnologías

| Tecnología | Utilidad |
|---|---|
| Kotlin | Lenguaje principal de programación |
| Jetpack Compose | Construcción de la interfaz |
| Android Studio | Entorno de desarrollo |
| Gradle | Sistema de compilación |
| DataStore | Almacenamiento de preferencias |
| Coroutines | Ejecución de tareas asíncronas |
| StateFlow | Administración reactiva del estado |

## Arquitectura

NEXCODE utiliza una arquitectura modular pensada para facilitar su escalabilidad, mantenimiento y separación de responsabilidades.

```text
NEXCODE/
│
├── app/
│
├── core/
│   ├── core-ui/
│   ├── core-storage/
│   └── core-model/
│
├── feature/
│   ├── feature-workspace/
│   ├── feature-editor/
│   ├── feature-terminal/
│   ├── feature-extensions/
│   └── feature-settings/
│
├── gradle/
│
├── .gitignore
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
└── settings.gradle.kts
```

### Descripción de los módulos

- **APP:** punto de entrada y configuración de la aplicación.
- **CORE-UI:** componentes compartidos de la interfaz.
- **CORE-STORAGE:** operaciones de archivos y almacenamiento.
- **CORE-MODEL:** modelos de datos compartidos.
- **FEATURE-WORKSPACE:** explorador de proyectos.
- **FEATURE-EDITOR:** motor de edición de código.
- **FEATURE-TERMINAL:** consola integrada.
- **FEATURE-EXTENSIONS:** administración de extensiones.
- **FEATURE-SETTINGS:** preferencias de la aplicación.

## Hoja de ruta

NEXCODE se desarrollará mediante ocho fases progresivas.

- [x] Creación del repositorio en GitHub.
- [x] Creación de la estructura inicial del proyecto.
- [ ] Fase 1 — Fundamentos.
- [ ] Fase 2 — Espacio de trabajo.
- [ ] Fase 3 — Editor de código.
- [ ] Fase 4 — Administrador de documentos.
- [ ] Fase 5 — Búsqueda global.
- [ ] Fase 6 — Terminal.
- [ ] Fase 7 — Extensiones.
- [ ] Fase 8 — Pruebas, optimización y distribución del APK.

La hoja de ruta se actualizará conforme avance el desarrollo y se verifique la implementación de cada funcionalidad.

## Privacidad y seguridad

NEXCODE considera la privacidad y la seguridad como principios fundamentales del proyecto.

- Sin transmisión no autorizada del código fuente.
- Sin cuentas obligatorias para la edición local.
- Respeto a los permisos de almacenamiento de Android.
- Administración segura de documentos locales.
- Sin recopilación innecesaria de información personal.
- Sin ejecución con privilegios elevados.

## Contribuciones

NEXCODE es un proyecto independiente creado con el propósito de ofrecer un entorno profesional de programación para Android.

Si te gusta este proyecto y quieres ayudar a que siga creciendo, puedes apoyarlo de diferentes maneras:

- ⭐ **Dale una estrella al repositorio:** ayuda a que más desarrolladores conozcan NEXCODE.
- Comparte el proyecto con amigos y comunidades de programación.
- Reporta errores y problemas técnicos.
- Propón nuevas funcionalidades y mejoras.
- Contribuye con código y colabora en el desarrollo.

Cada estrella, sugerencia y contribución hace la diferencia.

<p align="center">
  <b>¿Te gusta NEXCODE? ¡Dale una ⭐ a este repositorio!</b>
  <br>
  Tu apoyo impulsa el desarrollo continuo de este proyecto.
</p>

¡Gracias por formar parte de la comunidad NEXCODE!

## Licencia

La licencia del proyecto se especificará cuando se haya definido la decisión correspondiente.

---

<h2 align="center">⚡ NEXCODE</h2>

<p align="center">
  <b>Tu código. Tu entorno.</b>
  <br>
  Programa desde cualquier lugar. Construye sin límites.
</p>
