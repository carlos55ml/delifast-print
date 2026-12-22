package dev.carlosmoran.delifast.print.ui;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Abre enlaces en el navegador del sistema. */
public final class Escritorio {

    private static final Logger LOG = Logger.getLogger(Escritorio.class.getName());

    private Escritorio() {
    }

    public static void abrir(String url) {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(URI.create(url));
                    return;
                }
                String so = System.getProperty("os.name", "").toLowerCase();
                if (so.contains("win")) {
                    new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
                } else {
                    new ProcessBuilder("xdg-open", url).start();
                }
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.WARNING, "No se pudo abrir " + url, e);
            }
        });
    }
}
