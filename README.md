<div align="center">

<img src="app/src/main/res/drawable-nodpi/zipush_logo.png" alt="Logo de Zipush" width="120" />

# Zipush

**Tu GitHub completo, desde el móvil.**

Sube carpetas y ZIP, edita código, revisa Actions y publica releases.<br />
Sin Termux y sin ordenador.

<a href="https://zipush.pages.dev"><img src="capturas/Boton.png" alt="Visita la web: zipush.pages.dev" width="330" /></a>

[![Versión](https://img.shields.io/github/v/release/DylanPGP/Zipush?style=flat-square&label=versi%C3%B3n&color=black)](https://github.com/DylanPGP/Zipush/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/DylanPGP/Zipush/android-build.yml?style=flat-square&label=build)](https://github.com/DylanPGP/Zipush/actions/workflows/android-build.yml)
![Android](https://img.shields.io/badge/Android-8.0%2B-black?style=flat-square&logo=android&logoColor=white)
[![Licencia](https://img.shields.io/badge/licencia-AGPL--3.0-black?style=flat-square)](LICENSE)

<a href="https://zapstore.dev/apps/com.zipush.app"><img align="middle" src="https://zapstore.dev/public/get-it-on-zapstore.svg" alt="Get it on Zapstore" height="50" /></a>
<a href="https://rookieenough.github.io/Orion-Data/app/?id=zipush"><img align="middle" src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png" alt="Get it on Orion Store" height="50" /></a>
<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2FDylanPGP%2FZipush"><img align="middle" src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="73" /></a>

[Descargar](https://github.com/DylanPGP/Zipush/releases/latest) · [Reportar un error](https://github.com/DylanPGP/Zipush/issues)

</div>

---

## Capturas

| Inicio | Subir | Código | Releases |
| :---: | :---: | :---: | :---: |
| <img src="capturas/inicio.png" alt="Pantalla de inicio" width="200" /> | <img src="capturas/subir.png" alt="Pantalla para subir archivos" width="200" /> | <img src="capturas/codigo.png" alt="Visor de código" width="200" /> | <img src="capturas/releases.png" alt="Pantalla de releases" width="200" /> |

## Características

- **Subir:** carpetas, ZIP o archivos sueltos, con aviso de conflictos y de archivos sensibles.
- **Repositorios:** crea, edita y elimina archivos, carpetas y ramas.
- **Código:** visor y editor con colores de sintaxis y búsqueda.
- **Descargar:** pega un enlace y guarda el repositorio en ZIP, o solo una carpeta o un archivo.
- **Actions:** ejecuta workflows, lee los logs y recibe avisos cuando terminan.
- **Releases:** publícalas y mira cuántas descargas tienen.
- **Varias cuentas**, tema claro y oscuro, y 4 idiomas: español, inglés, portugués y ruso.

## Instalación

1. Instálala desde [Zapstore](https://zapstore.dev/apps/com.zipush.app), agrégala en Obtainium con la URL de este repositorio o descarga el APK desde [Releases](https://github.com/DylanPGP/Zipush/releases/latest).
2. Si usas el APK, ábrelo y permite la instalación si Android lo pide.
3. Conecta tu cuenta con un token de GitHub. La app te lleva a la página para crearlo.

## Permisos del token

Zipush acepta los dos tipos de token de GitHub. Da solo los permisos que vayas a usar.

### Fine-grained (`github_pat_…`)

Eliges qué repositorios puede ver. Es la opción más segura.

| Permiso | Nivel | Para qué |
| --- | --- | --- |
| Metadata | Lectura | Ver tus repositorios (GitHub lo añade solo) |
| Contents | Escritura | Archivos, subidas, descargas y releases |
| Actions | Escritura | Ver y ejecutar workflows |
| Workflows | Escritura | Subir archivos a `.github/workflows` |
| Issues y Pull requests | Lectura | Ver sus listas y totales |
| Administration | Escritura | *Opcional:* crear, renombrar o eliminar repositorios |
| Starring | Escritura | *Opcional:* dar estrellas |
| Profile | Escritura | *Opcional:* editar tu perfil |

### Classic (`ghp_…`)

Más simple, pero alcanza todos tus repositorios. Úsalo si colaboras en repositorios de otra persona.

| Scope | Para qué |
| --- | --- |
| `repo` | Repositorios, archivos, subidas, releases y Actions |
| `workflow` | Subir archivos a `.github/workflows` |
| `user` | *Opcional:* editar tu perfil |
| `delete_repo` | *Opcional:* eliminar repositorios |

## Privacidad

- El token se guarda **cifrado en tu móvil** y solo se envía a GitHub.
- Sin anuncios, sin rastreadores y sin servidores propios.
- Las notificaciones son opcionales y vienen desactivadas.

## Licencia

Distribuido bajo la licencia [GNU AGPL v3.0](LICENSE).

<div align="center">

Creado por [DylanPGP](https://github.com/DylanPGP)

<sub>Zipush es un proyecto independiente, sin relación con GitHub, Inc.</sub>

</div>
