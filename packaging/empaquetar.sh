#!/usr/bin/env bash
# Genera el instalador de DeliFast Print con jpackage, con Java incluido (el negocio no instala nada más).
#
#   Linux:            ./packaging/empaquetar.sh   -> target/instaladores/delifast-print_<versión>_amd64.deb
#   Windows (Git Bash): ./packaging/empaquetar.sh -> target/instaladores/DeliFastPrint-<versión>.msi
#
# Requisitos: JDK 21 (con jpackage). En Linux, dpkg-deb y fakeroot. En Windows, WiX Toolset 3.
# Lo mismo hace el workflow .github/workflows/release.yml al publicar una etiqueta vX.Y.Z.
set -euo pipefail
cd "$(dirname "$0")/.."

./mvnw -q -B -DskipTests package
VERSION=$(sed -n 's/^version=//p' target/classes/dev/carlosmoran/delifast/print/version.properties | tr -d '\r')

rm -rf target/jpackage-input target/instaladores
mkdir -p target/jpackage-input target/instaladores
cp target/delifast-print.jar target/jpackage-input/

# Módulos que usa (jdeps) + charsets (PC858 para la impresora), TLS con curvas elípticas y formatos en español.
MODULOS="java.base,java.desktop,java.logging,java.net.http,java.sql,jdk.httpserver,jdk.charsets,jdk.crypto.ec,jdk.localedata,jdk.zipfs"

COMUNES=(
  --input target/jpackage-input
  --main-jar delifast-print.jar
  --main-class dev.carlosmoran.delifast.print.app.Main
  --name "DeliFast Print"
  --app-version "$VERSION"
  --vendor "DeliFast"
  --copyright "Carlos Morán"
  --description "Imprime los tickets de los pedidos de DeliFast"
  --add-modules "$MODULOS"
  --jlink-options "--strip-debug --no-man-pages --no-header-files --compress=zip-6"
  --java-options "-Dfile.encoding=UTF-8 -Xmx192m"
  --dest target/instaladores
)

case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*)
    # Instalación por usuario: sin permisos de administrador y sin aviso de UAC (las actualizaciones
    # se instalan solas). El UUID de actualización no debe cambiar nunca: así una versión nueva
    # reemplaza a la anterior.
    jpackage "${COMUNES[@]}" --type msi \
      --icon packaging/windows/delifast-print.ico \
      --win-per-user-install \
      --win-menu --win-menu-group "DeliFast" \
      --win-shortcut \
      --win-upgrade-uuid "d8a7a06f-b2e9-44ca-adea-26e9c754bf89"
    # Nombre sin espacios para el enlace de descarga del panel.
    mv "target/instaladores/DeliFast Print-$VERSION.msi" "target/instaladores/DeliFastPrint-$VERSION.msi"
    ;;
  *)
    jpackage "${COMUNES[@]}" --type deb \
      --icon packaging/linux/delifast-print.png \
      --linux-package-name delifast-print \
      --linux-deb-maintainer "carlos@carlosmoran.dev" \
      --linux-menu-group "Office" \
      --linux-app-category "misc" \
      --linux-shortcut
    ;;
esac

ls -la target/instaladores
