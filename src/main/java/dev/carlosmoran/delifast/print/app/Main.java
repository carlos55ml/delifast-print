package dev.carlosmoran.delifast.print.app;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import javax.swing.SwingUtilities;

import dev.carlosmoran.delifast.print.actualizacion.ComprobadorActualizaciones;
import dev.carlosmoran.delifast.print.api.Modelos.SistemaOperativo;
import dev.carlosmoran.delifast.print.config.AlmacenConfiguracion;
import dev.carlosmoran.delifast.print.config.Configuracion;
import dev.carlosmoran.delifast.print.simulado.ServidorSimulado;
import dev.carlosmoran.delifast.print.ui.BandejaSistema;
import dev.carlosmoran.delifast.print.ui.Escritorio;
import dev.carlosmoran.delifast.print.ui.Tema;
import dev.carlosmoran.delifast.print.ui.VentanaPrincipal;

/**
 * Arranque de DeliFast Print.
 *
 * <pre>
 *   delifast-print                 normal (api.delifast.es)
 *   delifast-print --oculto        solo el icono de la bandeja (lo usa el inicio con el ordenador)
 *   delifast-print --simulado      backend simulado en local + impresora virtual (desarrollo y demos)
 *   delifast-print --api=URL --panel=URL   otra API/panel (p. ej. http://localhost:8080)
 * </pre>
 */
public final class Main {

    private static final Logger LOG = Logger.getLogger(Main.class.getName());

    /** Puerto local para no abrir el programa dos veces (la segunda vez solo trae la ventana al frente). */
    private static final int PUERTO_INSTANCIA = 47_319;

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        List<String> argumentos = Arrays.asList(args);
        boolean simulado = argumentos.contains("--simulado");
        boolean oculto = argumentos.contains("--oculto");

        Path carpeta = AlmacenConfiguracion.carpetaPorDefecto();
        if (simulado) {
            carpeta = carpeta.resolve("simulado");
        }
        Files.createDirectories(carpeta);
        configurarRegistro(carpeta);

        Instancia instancia = reservarInstancia(simulado ? PUERTO_INSTANCIA + 1 : PUERTO_INSTANCIA);
        if (instancia == null) {
            LOG.info("DeliFast Print ya está abierto: se trae su ventana al frente");
            return;
        }

        AlmacenConfiguracion almacen = new AlmacenConfiguracion(carpeta);
        Configuracion config = almacen.cargar();
        ServidorSimulado servidor = null;
        if (simulado) {
            servidor = new ServidorSimulado(0).iniciar();
            config.apiUrl = servidor.url();
            config.panelUrl = servidor.url();
            config.impresoraArchivo = true;
            config.buscarImpresorasRed = false;
            config.desvincular(); // el simulado empieza siempre de cero
            LOG.info("Backend simulado en " + servidor.url());
            System.out.println("Panel simulado: " + servidor.url() + "  ·  tickets en " + carpeta.resolve("tickets"));
        }
        for (String argumento : argumentos) {
            if (argumento.startsWith("--api=")) {
                config.apiUrl = argumento.substring(6);
            } else if (argumento.startsWith("--panel=")) {
                config.panelUrl = argumento.substring(8);
            }
        }

        Agente agente = new Agente(almacen, config);
        // Al salir, cerrar sesión o apagar el ordenador: avisa al panel de que se desconecta.
        Runtime.getRuntime().addShutdownHook(new Thread(agente::close, "desconexion"));

        if (GraphicsEnvironment.isHeadless()) {
            // Sin escritorio (servidor o pruebas): todo por consola.
            agente.alCambiar(i -> System.out.println("[" + i.estado() + "] "
                    + (i.codigo() != null ? "Código " + i.codigo() + " · " + i.urlVinculacion() + " · " : "")
                    + (i.mensaje() == null ? "" : i.mensaje())));
            agente.iniciar();
            Thread.currentThread().join();
            return;
        }

        Tema.aplicar();
        InicioAutomatico inicio = new InicioAutomatico();
        if (!simulado && !config.inicioAutomaticoDecidido && System.getProperty("jpackage.app-path") != null) {
            // Instalado: por defecto arranca con el ordenador (se puede quitar en P02).
            inicio.cambiar(true);
            config.inicioAutomaticoDecidido = true;
            almacen.guardar(config);
        }

        ServidorSimulado servidorFinal = servidor;
        SwingUtilities.invokeAndWait(() -> {
            VentanaPrincipal[] ventana = new VentanaPrincipal[1];
            Runnable salir = () -> {
                agente.close();
                if (servidorFinal != null) {
                    servidorFinal.close();
                }
                System.exit(0);
            };
            Runnable abrirPanel = () -> Escritorio.abrir(config.panelUrl.replaceAll("/$", "")
                    + "/negocio/configuracion/impresoras");
            Optional<BandejaSistema> bandeja = BandejaSistema.instalar(agente, () -> ventana[0].traerAlFrente(),
                    abrirPanel, salir);
            bandejaCreada = bandeja.orElse(null);
            boolean[] avisado = {false};
            ventana[0] = new VentanaPrincipal(agente, inicio, bandeja.isPresent() ? () -> {
                ventana[0].setVisible(false);
                if (!avisado[0]) {
                    // La X no cierra el programa: sigue imprimiendo. Se avisa una vez de cómo salir del todo.
                    avisado[0] = true;
                    bandeja.get().avisar("DeliFast Print sigue funcionando",
                            "Seguirá imprimiendo los tickets. Para cerrarlo del todo, usa Salir en el menú de este icono.");
                }
            } : salir);
            ventanaCreada = ventana[0];
            escucharOtrasInstancias(instancia.socket(), () -> SwingUtilities.invokeLater(ventana[0]::traerAlFrente));
            boolean mostrar = !oculto || !config.estaVinculado() || bandeja.isEmpty();
            ventana[0].setVisible(mostrar);
        });
        if (config.comprobarActualizaciones && !simulado) {
            ComprobadorActualizaciones[] comprobador = new ComprobadorActualizaciones[1];
            Runnable instalar = () -> Thread.ofVirtual().start(() -> {
                // Descarga y lanza el instalador; si se lanzó, se cierra para que pueda reemplazarse.
                if (comprobador[0].instalar(Escritorio::abrir)) {
                    System.exit(0);
                }
            });
            comprobador[0] = new ComprobadorActualizaciones(agente.api(), Version.ACTUAL, (nueva, alArrancar) -> {
                boolean sola = alArrancar && Sistema.sistemaOperativo() == SistemaOperativo.WINDOWS
                        && System.getProperty("jpackage.app-path") != null;
                if (sola) {
                    // Windows al arrancar: se instala sin preguntar (por usuario, sin aviso de UAC).
                    instalar.run();
                    return;
                }
                SwingUtilities.invokeLater(() -> {
                    ventanaCreada.mostrarActualizacion(nueva.ultimaVersion(), instalar);
                    avisarActualizacion(bandejaCreada, nueva.ultimaVersion(), instalar);
                });
            });
            comprobador[0].iniciar();
        }
        agente.iniciar();
    }

    private static volatile BandejaSistema bandejaCreada;
    private static volatile VentanaPrincipal ventanaCreada;

    private static void avisarActualizacion(BandejaSistema bandeja, String version, Runnable instalar) {
        if (bandeja == null) {
            return;
        }
        bandeja.avisar("Hay una versión nueva de DeliFast Print",
                "Versión " + version + ". Pulsa Actualizar en la ventana o en el menú de este icono.");
        bandeja.anadirOpcion("Actualizar a la versión " + version, instalar);
    }

    private static void configurarRegistro(Path carpeta) {
        try {
            FileHandler fichero = new FileHandler(carpeta.resolve("delifast-print.%g.log").toString(), 1_000_000, 3, true);
            fichero.setFormatter(new SimpleFormatter());
            fichero.setEncoding("UTF-8");
            Logger raiz = Logger.getLogger("");
            raiz.addHandler(fichero);
            raiz.setLevel(Level.INFO);
            System.setProperty("java.util.logging.SimpleFormatter.format", "%1$tF %1$tT %4$s %3$s: %5$s%6$s%n");
        } catch (IOException e) {
            System.err.println("No se pudo abrir el fichero de registro: " + e.getMessage());
        }
    }

    /** {@code socket} es null si el puerto lo usa otro programa (se arranca sin control de instancia única). */
    private record Instancia(ServerSocket socket) {
    }

    /** null si ya hay otro DeliFast Print abierto (y se le ha pedido que enseñe su ventana). */
    private static Instancia reservarInstancia(int puerto) {
        try {
            return new Instancia(new ServerSocket(puerto, 5, InetAddress.getLoopbackAddress()));
        } catch (IOException e) {
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), puerto);
                 OutputStream salida = socket.getOutputStream()) {
                salida.write("MOSTRAR\n".getBytes());
                return null;
            } catch (IOException otra) {
                return new Instancia(null);
            }
        }
    }

    private static void escucharOtrasInstancias(ServerSocket servidor, Runnable mostrar) {
        if (servidor == null) {
            return;
        }
        Thread.ofVirtual().name("instancia-unica").start(() -> {
            while (!servidor.isClosed()) {
                try (Socket cliente = servidor.accept(); InputStream entrada = cliente.getInputStream()) {
                    entrada.readNBytes(16);
                    mostrar.run();
                } catch (IOException e) {
                    return;
                }
            }
        });
    }
}
