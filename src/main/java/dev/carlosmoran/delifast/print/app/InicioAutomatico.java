package dev.carlosmoran.delifast.print.app;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import dev.carlosmoran.delifast.print.api.Modelos.SistemaOperativo;

/**
 * "Iniciar con el ordenador": en Windows, una entrada en {@code HKCU\...\Run}; en Linux, un
 * {@code .desktop} en {@code ~/.config/autostart}. Arranca con {@code --oculto} (solo el icono de la bandeja).
 */
public class InicioAutomatico {

    private static final Logger LOG = Logger.getLogger(InicioAutomatico.class.getName());
    private static final String CLAVE_RUN = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run";
    private static final String NOMBRE = "DeliFast Print";

    private final SistemaOperativo sistema = Sistema.sistemaOperativo();
    private final Optional<List<String>> orden = ordenDeArranque();

    /** Solo se puede activar si se sabe cómo volver a lanzar el programa (instalado, o desde el jar). */
    public boolean disponible() {
        return orden.isPresent();
    }

    public boolean activado() {
        if (!disponible()) {
            return false;
        }
        if (sistema == SistemaOperativo.WINDOWS) {
            return ejecutar(List.of("reg", "query", CLAVE_RUN, "/v", NOMBRE));
        }
        return Files.exists(ficheroLinux());
    }

    /** @return {@code true} si se pudo aplicar */
    public boolean cambiar(boolean activar) {
        if (!disponible()) {
            return false;
        }
        if (sistema == SistemaOperativo.WINDOWS) {
            if (!activar) {
                return ejecutar(List.of("reg", "delete", CLAVE_RUN, "/v", NOMBRE, "/f")) || !activado();
            }
            String linea = String.join(" ", orden.get().stream().map(InicioAutomatico::comillas).toList()) + " --oculto";
            return ejecutar(List.of("reg", "add", CLAVE_RUN, "/v", NOMBRE, "/t", "REG_SZ", "/d", linea, "/f"));
        }
        try {
            if (!activar) {
                Files.deleteIfExists(ficheroLinux());
                return true;
            }
            Files.createDirectories(ficheroLinux().getParent());
            String exec = String.join(" ", orden.get().stream().map(InicioAutomatico::comillas).toList()) + " --oculto";
            Files.writeString(ficheroLinux(), """
                    [Desktop Entry]
                    Type=Application
                    Name=DeliFast Print
                    Comment=Imprime los tickets de los pedidos de DeliFast
                    Exec=%s
                    X-GNOME-Autostart-enabled=true
                    Terminal=false
                    """.formatted(exec));
            return true;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo cambiar el inicio automático", e);
            return false;
        }
    }

    private static Path ficheroLinux() {
        String xdg = System.getenv("XDG_CONFIG_HOME");
        Path base = xdg != null && !xdg.isBlank() ? Path.of(xdg) : Path.of(System.getProperty("user.home"), ".config");
        return base.resolve("autostart").resolve("delifast-print.desktop");
    }

    /** Ejecutable instalado por jpackage o, en desarrollo, {@code java -jar delifast-print.jar}. */
    private static Optional<List<String>> ordenDeArranque() {
        String instalado = System.getProperty("jpackage.app-path");
        if (instalado != null && !instalado.isBlank()) {
            return Optional.of(List.of(instalado));
        }
        try {
            Path jar = Path.of(InicioAutomatico.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Optional<String> java = ProcessHandle.current().info().command();
            if (java.isPresent() && jar.toString().endsWith(".jar")) {
                List<String> orden = new ArrayList<>(List.of(java.get(), "-jar", jar.toString()));
                return Optional.of(orden);
            }
        } catch (Exception e) {
            // sin forma de relanzarlo
        }
        return Optional.empty();
    }

    private static String comillas(String parte) {
        return parte.contains(" ") ? "\"" + parte + "\"" : parte;
    }

    private static boolean ejecutar(List<String> orden) {
        try {
            Process proceso = new ProcessBuilder(orden).redirectErrorStream(true).start();
            proceso.getInputStream().transferTo(java.io.OutputStream.nullOutputStream());
            return proceso.waitFor() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
