package dev.carlosmoran.delifast.print.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Lee y guarda la {@link Configuracion} en disco. El fichero tiene el token, así que solo lo lee el usuario. */
public class AlmacenConfiguracion {

    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    private final Path carpeta;
    private final Path fichero;

    public AlmacenConfiguracion(Path carpeta) {
        this.carpeta = carpeta;
        this.fichero = carpeta.resolve("config.json");
    }

    /** Carpeta por defecto: {@code ~/.delifast-print}. */
    public static Path carpetaPorDefecto() {
        return Path.of(System.getProperty("user.home"), ".delifast-print");
    }

    public Path carpeta() {
        return carpeta;
    }

    public synchronized Configuracion cargar() {
        if (!Files.exists(fichero)) {
            return new Configuracion();
        }
        try {
            return JSON.readValue(fichero.toFile(), Configuracion.class);
        } catch (JacksonException e) {
            // Un fichero roto no debe impedir arrancar: se guarda aparte y se empieza de cero.
            try {
                Files.move(fichero, carpeta.resolve("config.json.roto"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignorada) {
                // sin más
            }
            return new Configuracion();
        }
    }

    public synchronized void guardar(Configuracion configuracion) {
        try {
            Files.createDirectories(carpeta);
            Path temporal = carpeta.resolve("config.json.tmp");
            JSON.writeValue(temporal.toFile(), configuracion);
            soloPropietario(temporal);
            Files.move(temporal, fichero, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar la configuración en " + fichero, e);
        }
    }

    private static void soloPropietario(Path ruta) {
        try {
            Files.setPosixFilePermissions(ruta, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException e) {
            // En Windows la carpeta de usuario ya es privada.
        }
    }
}
