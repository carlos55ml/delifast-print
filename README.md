# DeliFast Print

Programa de escritorio que imprime los tickets de los pedidos de DeliFast en las impresoras térmicas
del negocio. Se instala en el ordenador del mostrador, se vincula una vez con un código desde el panel
y a partir de ahí imprime solo: al **aceptar** un pedido, al **crear** un pedido por teléfono y cuando
alguien pulsa **Reimprimir** o **Imprimir prueba** en el panel.

- Conexión siempre **saliente** a `https://api.delifast.es` (long polling): no hay que abrir puertos ni
  tocar el router.
- Varias impresoras por ordenador y varios tickets por pedido: cada impresora tiene en el panel su tipo
  de ticket (**completo** o **parcial** (solo las categorías elegidas)), papel de 80 o 58 mm y copias.
- Todo se configura en la web (Configuración › Impresoras). El programa solo enseña el estado.
- Icono en la bandeja del sistema: verde conectado, amarillo reconectando, rojo error. Se inicia con el
  ordenador y avisa cuando hay versión nueva.

Diseño de las ventanas: Figma, página "Web: pantallas y flujo", P01 (vincular), P02 (impresoras) y
P03 (estado). Contrato de la API: `docs/api/openapi.yaml` del backend, v0.13.0, etiqueta
"Agente de impresión" (rutas `/agente/**`).

## Cómo funciona

```
 Panel web (dueño)            API DeliFast (Spring Boot)               DeliFast Print (PC del negocio)
 ───────────────────          ──────────────────────────               ───────────────────────────────
                               POST /agente/vinculacion        ◀────── pide código (ABCD-2345) → P01
 N16: escribe el código ─────▶ confirmar vinculación
                               POST /agente/vinculacion/token  ◀────── recoge el token dfp_… (cada 3 s)
                               PUT  /agente/impresoras         ◀────── impresoras que ve el ordenador
 N18: tipo, categorías…  ────▶ guarda la configuración
 Aceptar pedido          ────▶ crea un trabajo por impresora
                               GET  /agente/trabajos?esperar=25 ◀───── long polling (también es el latido)
                               POST /agente/trabajos/{id}/resultado ◀─ IMPRESO / ERROR "Sin papel"
```

El backend manda el ticket en JSON (`TrabajoImpresion.ticket`) y el programa lo pinta con su plantilla
en ESC/POS (página de códigos PC858: ñ, tildes y €), con negritas, doble tamaño y corte de papel.

- **Sin duplicados:** si el backend vuelve a entregar un trabajo ya impreso (porque no le llegó el
  resultado), no se imprime otra vez; solo se repite el resultado.
- **Reintentos:** 3 intentos con 5 s entre ellos antes de informar ERROR al panel.
- **Una cola por impresora:** un atasco en la de cocina no retrasa la principal.
- **401:** si el dueño quita el ordenador en el panel, el programa borra el token y vuelve a P01.

## Impresoras

| Conexión | Cómo se usa | Clave que se envía al backend |
| --- | --- | --- |
| Instalada en el sistema (USB, o de red con driver) | Se le mandan los bytes en bruto (RAW) con `javax.print` | `SISTEMA:<nombre en el sistema>` |
| De red sin driver | TCP al puerto 9100. Se buscan solas en la subred al arrancar (o en el menú del icono) | `RED:<host>:<puerto>` |
| Virtual (desarrollo) | Guarda cada ticket en `~/.delifast-print/tickets` (`.bin` ESC/POS y `.txt` de vista previa) | `SISTEMA:DeliFast impresora virtual` |

En Windows conviene que la térmica tenga instalado su driver (o el "Generic / Text Only") para que
aparezca como impresora del sistema.

## Desarrollo

Requisitos: JDK 21. Maven va incluido (`./mvnw`).

```bash
./mvnw test                                     # pruebas (incluye un flujo completo contra el backend simulado)
./mvnw package                                  # target/delifast-print.jar (con dependencias)
java -jar target/delifast-print.jar --simulado  # sin backend: ver abajo
```

### Modo simulado

`--simulado` arranca un backend en memoria con los mismos endpoints `/agente/**` y un mini panel web
(la dirección sale por consola y en el botón "Vincular en la web"). Desde ese panel se confirma el
código, se configuran las impresoras, se acepta un pedido de ejemplo, se lanza una prueba, se quita el
ordenador o se publica una versión nueva. Activa también la impresora virtual, así que se puede probar
todo sin impresora. Guarda su configuración aparte, en `~/.delifast-print/simulado`.

Otras opciones:

| Opción | Para qué |
| --- | --- |
| `--api=URL --panel=URL` | Otra API o panel (p. ej. `--api=http://localhost:8080 --panel=http://localhost:3000`) |
| `--oculto` | Arranca solo con el icono de la bandeja (lo usa el inicio con el ordenador) |

Sin escritorio (por ejemplo en un servidor) funciona por consola: enseña el código y el estado.

### Configuración local

`~/.delifast-print/config.json` (solo lo puede leer el usuario): URL de la API, token del agente,
negocio, impresoras de red encontradas y `impresoraArchivo` (impresora virtual). Registro en
`~/.delifast-print/delifast-print.0.log`.

## Instaladores

`./packaging/empaquetar.sh` genera el instalador con jpackage y Java incluido (el negocio no instala nada
más):

- **Windows:** `DeliFastPrint-<versión>.msi`, instalación por usuario (sin permisos de administrador),
  acceso en el menú Inicio y en el escritorio. Necesita WiX Toolset 3.
- **Linux:** `delifast-print_<versión>_amd64.deb` (en `/opt/delifast-print`).

El workflow `.github/workflows/release.yml` pasa las pruebas en cada push y, al subir una etiqueta
`vX.Y.Z` (igual a la versión del `pom.xml`), genera los dos instaladores y los publica en GitHub
Releases. El backend anuncia la última versión en `GET /agente/actualizacion`; el programa lo consulta
al arrancar y cada 24 h y ofrece instalarla desde el icono de la bandeja (en Windows descarga el `.msi`,
lo instala sin preguntas y vuelve a abrirse).

El instalador de Windows no está firmado: la primera vez Windows SmartScreen avisa ("Más información" ›
"Ejecutar de todas formas"). Se quita con un certificado de firma de código.

## Estructura

```
dev.carlosmoran.delifast.print
├── app            Main (arranque, instancia única), Agente (vincular, long polling), inicio con el ordenador
├── config         Configuración local (~/.delifast-print/config.json)
├── api            Cliente HTTP de /agente/** y modelos JSON del contrato
├── impresoras     Sistema (RAW), Red (9100), Archivo (virtual), detector y escáner de red
├── tickets        Plantillas completo y parcial (COMPLETO y COCINA en la API) → ESC/POS (y texto para la vista previa)
├── trabajos       Colas por impresora, reintentos, sin duplicados, historial de P03
├── ui             Ventana P01/P02/P03 (Swing + FlatLaf) y bandeja del sistema
├── actualizacion  Comprobación e instalación de versiones nuevas
└── simulado       Backend simulado con mini panel (--simulado y pruebas)
```

Librerías: FlatLaf 3.8 (+ fuente Inter), Jackson 3.3. Tipografía Poppins (SIL OFL, en
`src/main/resources/.../fuentes`) para los títulos y el logotipo, como en Figma.
