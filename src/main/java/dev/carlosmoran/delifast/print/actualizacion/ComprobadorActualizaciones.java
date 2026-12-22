package dev.carlosmoran.delifast.print.actualizacion;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import dev.carlosmoran.delifast.print.api.ApiException;
import dev.carlosmoran.delifast.print.api.ClienteApi;
import dev.carlosmoran.delifast.print.api.Modelos.ActualizacionAgente;
import dev.carlosmoran.delifast.print.api.Modelos.SistemaOperativo;
import dev.carlosmoran.delifast.print.app.Sistema;

/**
 * Pregunta al backend ({@code GET /agente/actualizacion}) al arrancar y cada 24 h si hay versión nueva.
 * En Windows, la que encuentra al arrancar se instala sola (sin preguntas ni permisos de administrador).
 * En el resto de casos se avisa en la ventana y en la bandeja, y se instala al pulsar "Actualizar"
 * (en Linux el sistema pide la contraseña de administrador).
 */
public class ComprobadorActualizaciones implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ComprobadorActualizaciones.class.getName());

    private final ClienteApi api;
    private final String version;
    private final BiConsumer<ActualizacionAgente, Boolean> alHaberNueva;
    private volatile boolean primeraComprobacion = true;
    private final ScheduledExecutorService programador = Executors.newSingleThreadScheduledExecutor(
            Thread.ofVirtual().name("actualizaciones").factory());
    private volatile ActualizacionAgente pendiente;

    /**
     * @param alHaberNueva recibe la versión nueva y si es la comprobación de al arrancar
     */
    public ComprobadorActualizaciones(ClienteApi api, String version,
                                      BiConsumer<ActualizacionAgente, Boolean> alHaberNueva) {
        this.api = api;
        this.version = version;
        this.alHaberNueva = alHaberNueva;
    }

    public void iniciar() {
        programador.scheduleAtFixedRate(this::comprobar, 20, TimeUnit.HOURS.toSeconds(24), TimeUnit.SECONDS);
    }

    public ActualizacionAgente pendiente() {
        return pendiente;
    }

    void comprobar() {
        boolean alArrancar = primeraComprobacion;
        primeraComprobacion = false;
        try {
            ActualizacionAgente respuesta = api.comprobarActualizacion(version, Sistema.sistemaOperativo());
            if (respuesta != null && respuesta.actualizar() && respuesta.url() != null) {
                boolean nueva = pendiente == null || !pendiente.ultimaVersion().equals(respuesta.ultimaVersion());
                pendiente = respuesta;
                if (nueva) {
                    alHaberNueva.accept(respuesta, alArrancar);
                }
            }
        } catch (ApiException | IllegalArgumentException e) {
            LOG.log(Level.FINE, "No se pudo comprobar si hay actualizaciones", e);
        }
    }

    /**
     * Descarga e instala la versión pendiente y vuelve a abrir el programa. Devuelve {@code true} si el
     * instalador se lanzó: el programa debe cerrarse para que se pueda reemplazar.
     * <ul>
     *   <li>Windows: {@code msiexec /passive} (instalación por usuario, sin permisos de administrador).</li>
     *   <li>Linux: {@code pkexec dpkg -i}: el sistema pide la contraseña de administrador en una ventana.</li>
     *   <li>Si no se puede (sin instalar con jpackage, sin pkexec, contraseña cancelada...), abre la descarga.</li>
     * </ul>
     */
    public boolean instalar(Consumer<String> abrirEnNavegador) {
        ActualizacionAgente actualizacion = pendiente;
        if (actualizacion == null) {
            return false;
        }
        String programa = System.getProperty("jpackage.app-path");
        boolean windows = Sistema.sistemaOperativo() == SistemaOperativo.WINDOWS;
        String extension = windows ? ".msi" : ".deb";
        if (programa == null || !actualizacion.url().endsWith(extension)) {
            abrirEnNavegador.accept(actualizacion.url());
            return false;
        }
        try {
            Path instalador = descargar(actualizacion, extension);
            if (windows) {
                // Al terminar se vuelve a abrir el programa instalado.
                String orden = "msiexec /i \"" + instalador + "\" /passive /norestart && start \"\" \""
                        + programa + "\" --oculto";
                new ProcessBuilder("cmd", "/c", orden).start();
                return true;
            }
            Process proceso = new ProcessBuilder("pkexec", "dpkg", "-i", instalador.toString())
                    .redirectErrorStream(true).start();
            String salida = new String(proceso.getInputStream().readAllBytes());
            if (proceso.waitFor() != 0) {
                // 126/127: contraseña cancelada o sin pkexec.
                throw new IOException("pkexec dpkg terminó con " + proceso.exitValue() + ": " + salida.strip());
            }
            // Se relanza cuando este proceso ya ha salido (si no, la instancia única lo cerraría).
            new ProcessBuilder("sh", "-c", "sleep 2; exec \"$0\" --oculto", programa).start();
            return true;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "No se pudo instalar la actualización; se abre la descarga", e);
            abrirEnNavegador.accept(actualizacion.url());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static Path descargar(ActualizacionAgente actualizacion, String extension)
            throws IOException, InterruptedException {
        Path fichero = Files.createTempFile("DeliFastPrint-" + actualizacion.ultimaVersion() + "-", extension);
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(15)).build();
        HttpResponse<InputStream> respuesta = http.send(HttpRequest.newBuilder(URI.create(actualizacion.url()))
                .timeout(Duration.ofMinutes(5)).build(), HttpResponse.BodyHandlers.ofInputStream());
        if (respuesta.statusCode() != 200) {
            throw new IOException("Descarga fallida: " + respuesta.statusCode());
        }
        try (InputStream cuerpo = respuesta.body()) {
            Files.copy(cuerpo, fichero, StandardCopyOption.REPLACE_EXISTING);
        }
        fichero.toFile().setReadable(true, false); // dpkg corre como root, pero por si acaso
        return fichero;
    }

    @Override
    public void close() {
        programador.shutdownNow();
    }
}
