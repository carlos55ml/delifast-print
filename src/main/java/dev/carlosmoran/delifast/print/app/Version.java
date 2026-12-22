package dev.carlosmoran.delifast.print.app;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Versión del agente (la del pom, con formato {@code X.Y.Z}). */
public final class Version {

    public static final String ACTUAL = leer();

    private Version() {
    }

    private static String leer() {
        try (InputStream entrada = Version.class.getResourceAsStream("/dev/carlosmoran/delifast/print/version.properties")) {
            if (entrada != null) {
                Properties propiedades = new Properties();
                propiedades.load(entrada);
                String version = propiedades.getProperty("version", "").strip();
                if (version.matches("\\d+\\.\\d+\\.\\d+")) {
                    return version;
                }
            }
        } catch (IOException e) {
            // se usa la de respaldo
        }
        return "0.0.0";
    }
}
