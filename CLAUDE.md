# DeliFast Print

Agente de impresión de DeliFast (Java 21 + Maven, Swing/FlatLaf, sin Spring). Ver README.md.

- Commits solo como `Carlos Moran <carlos@carlosmoran.dev>` (autor y committer), sin trailers de Claude.
  Se trabaja en `main`.
- El contrato de `/agente/**` manda: `docs/api/openapi.yaml` del backend (v0.13.0, etiqueta
  "Agente de impresión"). Si cambia, actualizar `api/Modelos.java`, `simulado/ServidorSimulado.java` y las pruebas.
- Versiones de librerías y su documentación siempre con Context7 (o Maven Central) antes de tocar el pom.
- Textos de la interfaz en español; diseño en Figma (P01, P02, P03 de la página "Web: pantallas y flujo").
- Antes de subir: `./mvnw test`. Para probar a mano sin backend: `java -jar target/delifast-print.jar --simulado`.
