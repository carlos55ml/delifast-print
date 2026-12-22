package dev.carlosmoran.delifast.print.app;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import dev.carlosmoran.delifast.print.api.ApiException;
import dev.carlosmoran.delifast.print.api.ClienteApi;
import dev.carlosmoran.delifast.print.api.Modelos.EstadoResultado;
import dev.carlosmoran.delifast.print.api.Modelos.EstadoVinculacion;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraConfigurada;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraDetectada;
import dev.carlosmoran.delifast.print.api.Modelos.ResultadoTrabajo;
import dev.carlosmoran.delifast.print.api.Modelos.SolicitudVinculacion;
import dev.carlosmoran.delifast.print.api.Modelos.TrabajoImpresion;
import dev.carlosmoran.delifast.print.api.Modelos.Vinculacion;
import dev.carlosmoran.delifast.print.config.AlmacenConfiguracion;
import dev.carlosmoran.delifast.print.config.Configuracion;
import dev.carlosmoran.delifast.print.impresoras.DetectorImpresoras;
import dev.carlosmoran.delifast.print.impresoras.EscanerRed;
import dev.carlosmoran.delifast.print.impresoras.Impresora;
import dev.carlosmoran.delifast.print.trabajos.HistorialTrabajos;
import dev.carlosmoran.delifast.print.trabajos.ProcesadorTrabajos;
import dev.carlosmoran.delifast.print.tickets.GeneradorTicket;

/**
 * Núcleo del programa, sin interfaz: vincula el ordenador, informa de las impresoras y recoge los
 * trabajos con long polling. La ventana y la bandeja solo escuchan sus cambios de {@link Instantanea}.
 */
public class Agente implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(Agente.class.getName());

    /** Segundos de espera del long polling (el contrato admite 0..30). */
    static final int ESPERA_TRABAJOS = 25;
    private static final Duration CADA_INFORME = Duration.ofMinutes(10);
    private static final Duration CADA_REVISION_LOCAL = Duration.ofSeconds(60);
    private static final long[] PAUSAS_RECONEXION_MS = {2_000, 5_000, 10_000, 30_000};

    public enum Estado {
        /** Pidiendo el código o esperando a que el dueño lo confirme (P01). */
        VINCULANDO,
        /** Vinculado y conectado; imprime lo que llega (P02/P03, bandeja verde). */
        CONECTADO,
        /** Vinculado pero sin conexión con la API; reintentando (bandeja amarilla). */
        RECONECTANDO,
        /** Conectado, pero el último ticket no se pudo imprimir (bandeja roja). */
        ERROR
    }

    /** Lo que la interfaz necesita pintar. */
    public record Instantanea(Estado estado, String codigo, OffsetDateTime codigoExpiraEn, String urlVinculacion,
                              String negocio, String mensaje, List<Impresora> impresorasLocales,
                              List<ImpresoraConfigurada> impresorasPanel) {
    }

    private final AlmacenConfiguracion almacen;
    private final Configuracion config;
    private final ClienteApi api;
    private final DetectorImpresoras detector;
    private final HistorialTrabajos historial = new HistorialTrabajos();
    private final ProcesadorTrabajos procesador;
    private final List<Consumer<Instantanea>> oyentes = new CopyOnWriteArrayList<>();
    private final ConcurrentLinkedQueue<Map.Entry<Long, ResultadoTrabajo>> resultadosPendientes =
            new ConcurrentLinkedQueue<>();

    private volatile boolean funcionando;
    private volatile Thread hilo;
    private volatile boolean renovarCodigo;
    /**
     * Mientras hay un long polling abierto no se interrumpe el hilo: el backend podría entregar trabajos a
     * una conexión ya cortada y tardarían 2 minutos en volver. Los cambios se aplican al volver la respuesta.
     */
    private volatile boolean enLongPolling;
    private volatile boolean informarYa;
    private volatile String errorImpresion;

    private volatile Instantanea actual;
    private volatile List<Impresora> locales = List.of();
    private volatile List<ImpresoraConfigurada> remotas = List.of();

    public Agente(AlmacenConfiguracion almacen, Configuracion config) {
        this(almacen, config, Duration.ofSeconds(5));
    }

    Agente(AlmacenConfiguracion almacen, Configuracion config, Duration pausaReintento) {
        this.almacen = almacen;
        this.config = config;
        this.api = new ClienteApi(() -> config.apiUrl, () -> config.token, Version.ACTUAL);
        this.detector = new DetectorImpresoras(() -> List.copyOf(config.impresorasRed), () -> config.impresoraArchivo,
                almacen.carpeta().resolve("tickets"));
        this.procesador = new ProcesadorTrabajos(new GeneradorTicket(), historial, this::informarResultado,
                pausaReintento);
        this.procesador.usarImpresoras(this::configuracionDe, this::localPorClave);
        this.actual = new Instantanea(config.estaVinculado() ? Estado.RECONECTANDO : Estado.VINCULANDO, null, null,
                null, config.negocioNombre, null, List.of(), List.of());
    }

    // --- API pública para la interfaz ---

    public void iniciar() {
        if (funcionando) {
            return;
        }
        funcionando = true;
        hilo = Thread.ofPlatform().daemon().name("agente").start(this::bucle);
        if (config.buscarImpresorasRed) {
            buscarImpresorasRed();
        }
    }

    public Instantanea instantanea() {
        return actual;
    }

    public HistorialTrabajos historial() {
        return historial;
    }

    public Configuracion configuracion() {
        return config;
    }

    public ClienteApi api() {
        return api;
    }

    public void alCambiar(Consumer<Instantanea> oyente) {
        oyentes.add(oyente);
        oyente.accept(actual);
    }

    /** Botón "Pedir otro código". */
    public void pedirOtroCodigo() {
        renovarCodigo = true;
        despertar();
    }

    /** Busca térmicas de red en segundo plano y, si hay nuevas, las informa al backend. */
    public void buscarImpresorasRed() {
        Thread.ofVirtual().name("escaner-red").start(() -> {
            List<String> encontradas = new EscanerRed().buscar();
            boolean nuevas = false;
            synchronized (config) {
                for (String direccion : encontradas) {
                    if (!config.impresorasRed.contains(direccion)) {
                        config.impresorasRed.add(direccion);
                        nuevas = true;
                    }
                }
            }
            if (nuevas) {
                guardar();
                informarYa = true;
                despertar();
            }
        });
    }

    /** Añade a mano una impresora de red ({@code host} o {@code host:puerto}). */
    public void anadirImpresoraRed(String direccion) {
        synchronized (config) {
            if (!config.impresorasRed.contains(direccion)) {
                config.impresorasRed.add(direccion);
            }
        }
        guardar();
        informarYa = true;
        despertar();
    }

    /** Olvida el token y vuelve a la pantalla de vincular. */
    public void desvincular() {
        config.desvincular();
        guardar();
        despertar();
    }

    private final java.util.concurrent.atomic.AtomicBoolean cerrado = new java.util.concurrent.atomic.AtomicBoolean();

    /** Para el agente y avisa al backend de que el ordenador se desconecta. Se puede llamar varias veces. */
    @Override
    public void close() {
        if (!cerrado.compareAndSet(false, true)) {
            return;
        }
        funcionando = false;
        despertar();
        procesador.close();
        if (config.estaVinculado()) {
            try {
                api.desconectar();
            } catch (ApiException e) {
                // Sin red o backend sin el endpoint (404): el panel lo verá desconectado a los 60 s.
                LOG.info("No se pudo avisar de la desconexión: " + e.getMessage());
            }
        }
    }

    // --- Bucle principal ---

    private void bucle() {
        while (funcionando) {
            try {
                if (config.estaVinculado()) {
                    trabajar();
                } else {
                    vincular();
                }
            } catch (InterruptedException e) {
                // despertado a propósito (cambio de estado o cierre)
                Thread.interrupted();
            } catch (RuntimeException e) {
                LOG.log(Level.SEVERE, "Error inesperado en el bucle del agente", e);
                dormirSinInterrupcion(5_000);
            }
        }
    }

    private void vincular() throws InterruptedException {
        int fallos = 0;
        while (funcionando && !config.estaVinculado()) {
            renovarCodigo = false;
            Vinculacion vinculacion;
            try {
                vinculacion = api.solicitarVinculacion(new SolicitudVinculacion(Sistema.nombreEquipo(),
                        Sistema.sistemaOperativo(), Version.ACTUAL));
                fallos = 0;
            } catch (ApiException e) {
                siInterrumpido();
                publicar(Estado.VINCULANDO, null, null, null, mensajeConexion(e));
                Thread.sleep(pausa(fallos++));
                continue;
            }
            vinculacion = conUrlDelPanel(vinculacion);
            publicar(Estado.VINCULANDO, vinculacion.codigo(), vinculacion.expiraEn(), vinculacion.urlVinculacion(),
                    "Esperando confirmación en el panel…");
            long intervalo = Math.max(1, Objects.requireNonNullElse(vinculacion.intervaloSegundos(), 3)) * 1000L;
            Instant caduca = vinculacion.expiraEn() != null ? vinculacion.expiraEn().toInstant()
                    : Instant.now().plus(Duration.ofMinutes(10));
            while (funcionando && !renovarCodigo && Instant.now().isBefore(caduca)) {
                Thread.sleep(intervalo);
                try {
                    EstadoVinculacion estado = api.consultarVinculacion(vinculacion.claveDispositivo());
                    if (estado.confirmada() && estado.token() != null) {
                        config.token = estado.token();
                        config.agenteId = estado.agenteId();
                        if (estado.negocio() != null) {
                            config.negocioId = estado.negocio().id();
                            config.negocioNombre = estado.negocio().nombre();
                        }
                        guardar();
                        LOG.info("Ordenador vinculado al negocio " + config.negocioNombre);
                        return;
                    }
                    publicar(Estado.VINCULANDO, vinculacion.codigo(), vinculacion.expiraEn(),
                            vinculacion.urlVinculacion(), "Esperando confirmación en el panel…");
                } catch (ApiException e) {
                    siInterrumpido();
                    if (e.codigoCaducado()) {
                        break; // se pide otro código
                    }
                    publicar(Estado.VINCULANDO, vinculacion.codigo(), vinculacion.expiraEn(),
                            vinculacion.urlVinculacion(), mensajeConexion(e));
                }
            }
        }
    }

    private void trabajar() throws InterruptedException {
        int fallos = 0;
        Instant ultimoInforme = Instant.EPOCH;
        Instant ultimaRevision = Instant.now();
        Set<String> clavesInformadas = Set.of();
        while (funcionando && config.estaVinculado()) {
            try {
                if (Instant.now().isAfter(ultimaRevision.plus(CADA_REVISION_LOCAL))) {
                    ultimaRevision = Instant.now();
                    if (!claves(detector.detectar()).equals(clavesInformadas)) {
                        informarYa = true;
                    }
                }
                if (informarYa || Instant.now().isAfter(ultimoInforme.plus(CADA_INFORME))) {
                    informarYa = false;
                    clavesInformadas = informarImpresoras();
                    ultimoInforme = Instant.now();
                }
                reenviarResultados();
                if (fallos > 0 || actual.estado() == Estado.RECONECTANDO) {
                    publicarConectado();
                }
                List<TrabajoImpresion> trabajos;
                enLongPolling = true;
                try {
                    trabajos = api.obtenerTrabajos(ESPERA_TRABAJOS);
                } finally {
                    enLongPolling = false;
                }
                fallos = 0;
                if (!trabajos.isEmpty()) {
                    // Nombres y configuración al día (el dueño puede haber cambiado algo en el panel). Es una
                    // petición por pedido; si falla se imprime con lo que ya se sabía.
                    try {
                        clavesInformadas = informarImpresoras();
                        ultimoInforme = Instant.now();
                    } catch (ApiException e) {
                        if (e.noAutorizado()) {
                            throw e;
                        }
                    }
                }
                for (TrabajoImpresion trabajo : trabajos) {
                    procesador.recibir(trabajo);
                }
            } catch (ApiException e) {
                siInterrumpido();
                if (e.noAutorizado()) {
                    LOG.warning("El token ya no vale: se vuelve a vincular");
                    config.desvincular();
                    guardar();
                    remotas = List.of();
                    publicar(Estado.VINCULANDO, null, null, null, "Este ordenador se quitó del panel. Vincúlalo de nuevo.");
                    return;
                }
                LOG.log(Level.INFO, "Sin conexión con la API: " + e.getMessage());
                informarYa = true;
                publicar(Estado.RECONECTANDO, null, null, null, mensajeConexion(e));
                Thread.sleep(pausa(fallos++));
            }
        }
    }

    private Set<String> informarImpresoras() {
        List<Impresora> detectadas = detector.detectar();
        List<ImpresoraDetectada> informe = detectadas.stream().map(Impresora::comoDetectada).limit(50).toList();
        remotas = api.informarImpresoras(Version.ACTUAL, informe);
        locales = detectadas;
        publicarConectado();
        return claves(detectadas);
    }

    private void informarResultado(long trabajoId, ResultadoTrabajo resultado) {
        errorImpresion = resultado.estado() == EstadoResultado.ERROR ? resultado.error() : null;
        publicarConectado();
        try {
            api.enviarResultado(trabajoId, resultado);
        } catch (ApiException e) {
            if (e.estado() == 404 || e.noAutorizado()) {
                return; // el trabajo ya no existe o el ordenador se desvinculó
            }
            resultadosPendientes.add(Map.entry(trabajoId, resultado));
        }
    }

    private void reenviarResultados() {
        List<Map.Entry<Long, ResultadoTrabajo>> pendientes = new ArrayList<>();
        Map.Entry<Long, ResultadoTrabajo> siguiente;
        while ((siguiente = resultadosPendientes.poll()) != null) {
            pendientes.add(siguiente);
        }
        for (int i = 0; i < pendientes.size(); i++) {
            var entrada = pendientes.get(i);
            try {
                api.enviarResultado(entrada.getKey(), entrada.getValue());
            } catch (ApiException e) {
                if (e.estado() != 404) {
                    resultadosPendientes.addAll(pendientes.subList(i, pendientes.size()));
                    throw e;
                }
            }
        }
    }

    // --- Auxiliares ---

    /**
     * Protección: si el backend devuelve un enlace a {@code localhost} (configuración de la URL de la web sin
     * poner) y la API no es local, se monta el enlace con la URL del panel de la configuración.
     */
    Vinculacion conUrlDelPanel(Vinculacion v) {
        String url = v.urlVinculacion();
        boolean apiLocal = esLocal(config.apiUrl);
        if (url != null && !esLocal(url)) {
            return v;
        }
        if (url != null && apiLocal) {
            return v;
        }
        String base = config.panelUrl.endsWith("/") ? config.panelUrl.substring(0, config.panelUrl.length() - 1)
                : config.panelUrl;
        String corregida = base + "/negocio/configuracion/impresoras?vincular="
                + java.net.URLEncoder.encode(v.codigo(), java.nio.charset.StandardCharsets.UTF_8);
        return new Vinculacion(v.codigo(), v.claveDispositivo(), v.expiraEn(), v.intervaloSegundos(), corregida);
    }

    private static boolean esLocal(String url) {
        try {
            String host = java.net.URI.create(url).getHost();
            return host == null || host.equals("localhost") || host.startsWith("127.") || host.equals("[::1]");
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private ImpresoraConfigurada configuracionDe(long impresoraId) {
        ImpresoraConfigurada encontrada = buscarRemota(impresoraId);
        if (encontrada == null) {
            // Llega un trabajo de una impresora que aún no conocemos: se piden de nuevo al backend.
            try {
                informarImpresoras();
                encontrada = buscarRemota(impresoraId);
            } catch (ApiException e) {
                LOG.info("No se pudo actualizar la lista de impresoras: " + e.getMessage());
            }
        }
        return encontrada;
    }

    private ImpresoraConfigurada buscarRemota(long impresoraId) {
        return remotas.stream().filter(r -> r.id() != null && r.id() == impresoraId).findFirst().orElse(null);
    }

    private Impresora localPorClave(String clave) {
        Impresora local = locales.stream().filter(i -> i.clave().equals(clave)).findFirst().orElse(null);
        if (local == null) {
            // Puede haberse conectado después del último informe.
            locales = detector.detectar();
            local = locales.stream().filter(i -> i.clave().equals(clave)).findFirst().orElse(null);
        }
        return local;
    }

    private static Set<String> claves(List<Impresora> impresoras) {
        return impresoras.stream().map(Impresora::clave).collect(Collectors.toSet());
    }

    private void publicarConectado() {
        String error = errorImpresion;
        publicar(error == null ? Estado.CONECTADO : Estado.ERROR, null, null, null, error);
    }

    private void publicar(Estado estado, String codigo, OffsetDateTime expira, String url, String mensaje) {
        Instantanea nueva = new Instantanea(estado, codigo, expira, url, config.negocioNombre, mensaje, locales, remotas);
        if (nueva.equals(actual)) {
            return;
        }
        actual = nueva;
        oyentes.forEach(o -> {
            try {
                o.accept(nueva);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Fallo en un oyente del agente", e);
            }
        });
    }

    private static String mensajeConexion(ApiException e) {
        if (e.sinConexion()) {
            return "Sin conexión con DeliFast. Reintentando…";
        }
        if (e.estado() == 429) {
            return "Demasiados intentos. Espera un momento…";
        }
        return "El servidor no responde bien (" + e.estado() + "). Reintentando…";
    }

    private static long pausa(int fallos) {
        return PAUSAS_RECONEXION_MS[Math.min(fallos, PAUSAS_RECONEXION_MS.length - 1)];
    }

    private void guardar() {
        try {
            synchronized (config) {
                almacen.guardar(config);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "No se pudo guardar la configuración", e);
        }
    }

    private void despertar() {
        Thread actualHilo = hilo;
        if (actualHilo != null && (!enLongPolling || !funcionando)) {
            actualHilo.interrupt();
        }
    }

    /** Una petición cortada por {@link #despertar()} no es un fallo de red. */
    private static void siInterrumpido() throws InterruptedException {
        if (Thread.interrupted()) {
            throw new InterruptedException();
        }
    }

    private static void dormirSinInterrupcion(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.interrupted();
        }
    }
}
