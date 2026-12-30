package dev.carlosmoran.delifast.print.trabajos;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.logging.Level;
import java.util.logging.Logger;

import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraConfigurada;
import dev.carlosmoran.delifast.print.api.Modelos.Motivo;
import dev.carlosmoran.delifast.print.api.Modelos.ResultadoTrabajo;
import dev.carlosmoran.delifast.print.api.Modelos.TipoTicket;
import dev.carlosmoran.delifast.print.api.Modelos.TrabajoImpresion;
import dev.carlosmoran.delifast.print.impresoras.ErrorImpresion;
import dev.carlosmoran.delifast.print.impresoras.Impresora;
import dev.carlosmoran.delifast.print.impresoras.ImpresoraArchivo;
import dev.carlosmoran.delifast.print.tickets.GeneradorTicket;

/**
 * Imprime los trabajos que llegan del backend.
 * <ul>
 *   <li>Una cola por impresora: los tickets de una misma impresora salen en orden y un atasco en la de
 *   cocina no retrasa la principal.</li>
 *   <li>Sin duplicados: si el backend vuelve a entregar un {@code id} (porque no le llegó el resultado),
 *   no se imprime otra vez; solo se repite el resultado.</li>
 *   <li>Hasta 3 intentos, con 5 s entre ellos, antes de informar ERROR (lo que espera el contrato).</li>
 * </ul>
 */
public class ProcesadorTrabajos implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ProcesadorTrabajos.class.getName());

    public static final int INTENTOS = 3;
    private static final int RECORDADOS = 500;

    private final GeneradorTicket generador;
    private final HistorialTrabajos historial;
    private final BiConsumer<Long, ResultadoTrabajo> informarResultado;
    private final Duration pausaReintento;
    private final ZoneId zona;

    private final Map<Long, ExecutorService> colas = new ConcurrentHashMap<>();
    /** id → resultado ({@code null} mientras se está imprimiendo). */
    private final Map<Long, Optional<ResultadoTrabajo>> vistos = Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, Optional<ResultadoTrabajo>> mayor) {
                    return size() > RECORDADOS;
                }
            });

    private volatile LongFunction<ImpresoraConfigurada> configuracionPorId = id -> null;
    private volatile Function<String, Impresora> impresoraPorClave = clave -> null;

    public ProcesadorTrabajos(GeneradorTicket generador, HistorialTrabajos historial,
                              BiConsumer<Long, ResultadoTrabajo> informarResultado, Duration pausaReintento) {
        this.generador = generador;
        this.historial = historial;
        this.informarResultado = informarResultado;
        this.pausaReintento = pausaReintento;
        this.zona = ZoneId.systemDefault();
    }

    /** Qué impresora local corresponde a cada {@code impresoraId} del backend. */
    public void usarImpresoras(LongFunction<ImpresoraConfigurada> configuracionPorId,
                               Function<String, Impresora> impresoraPorClave) {
        this.configuracionPorId = configuracionPorId;
        this.impresoraPorClave = impresoraPorClave;
    }

    /** Encola el trabajo y vuelve enseguida. */
    public void recibir(TrabajoImpresion trabajo) {
        Optional<ResultadoTrabajo> anterior;
        synchronized (vistos) {
            anterior = vistos.get(trabajo.id());
            if (anterior == null) {
                vistos.put(trabajo.id(), Optional.empty());
            }
        }
        if (anterior != null) {
            // Ya impreso (o imprimiéndose): no se repite el ticket.
            anterior.ifPresent(resultado -> informarResultado.accept(trabajo.id(), resultado));
            return;
        }
        long cola = trabajo.impresoraId() == null ? -1 : trabajo.impresoraId();
        colas.computeIfAbsent(cola, c -> Executors.newSingleThreadExecutor(Thread.ofVirtual()
                        .name("impresora-" + c).factory()))
                .execute(() -> procesar(trabajo));
    }

    void procesar(TrabajoImpresion trabajo) {
        ImpresoraConfigurada config = trabajo.impresoraId() == null ? null
                : configuracionPorId.apply(trabajo.impresoraId());
        String nombreImpresora = config != null ? config.nombre() : "Impresora " + trabajo.impresoraId();
        RegistroTrabajo registro = new RegistroTrabajo(trabajo.id(), pedido(trabajo), trabajo.tipoTicket(),
                trabajo.motivo(), nombreImpresora, LocalTime.now(zona), RegistroTrabajo.Estado.IMPRIMIENDO, null);
        historial.anotar(registro);

        ResultadoTrabajo resultado;
        String ultimoError = null;
        int intento = 0;
        while (true) {
            intento++;
            try {
                imprimir(trabajo, config);
                resultado = ResultadoTrabajo.impreso();
                historial.anotar(registro.con(RegistroTrabajo.Estado.IMPRESO, null));
                break;
            } catch (ErrorImpresion | RuntimeException e) {
                ultimoError = e instanceof ErrorImpresion ? e.getMessage() : "Error inesperado: " + e.getMessage();
                String registroTexto = "Trabajo " + trabajo.id() + ", intento " + intento + ": " + ultimoError
                        + (e.getCause() != null ? " (" + e.getCause().getMessage() + ")" : "");
                if (e instanceof ErrorImpresion) {
                    LOG.warning(registroTexto);
                } else {
                    LOG.log(Level.WARNING, registroTexto, e);
                }
                if (intento >= INTENTOS) {
                    resultado = ResultadoTrabajo.error(ultimoError);
                    historial.anotar(registro.con(RegistroTrabajo.Estado.ERROR, ultimoError));
                    break;
                }
                historial.anotar(registro.con(RegistroTrabajo.Estado.REINTENTANDO, ultimoError + " · reintentando"));
                if (!esperar()) {
                    return;
                }
            }
        }
        vistos.put(trabajo.id(), Optional.of(resultado));
        informarResultado.accept(trabajo.id(), resultado);
    }

    private void imprimir(TrabajoImpresion trabajo, ImpresoraConfigurada config) throws ErrorImpresion {
        if (config == null || config.clave() == null) {
            throw new ErrorImpresion("Este ordenador no tiene la impresora " + trabajo.impresoraId());
        }
        Impresora impresora = impresoraPorClave.apply(config.clave());
        if (impresora == null) {
            throw new ErrorImpresion("El ordenador no encuentra la impresora «" + config.nombre()
                    + "» (¿apagada o desconectada?)");
        }
        byte[] datos = generador.escPos(trabajo);
        String nombreTrabajo = "DeliFast " + pedido(trabajo)
                + (trabajo.tipoTicket() == TipoTicket.COCINA ? " parcial" : " completo");
        if (impresora instanceof ImpresoraArchivo archivo) {
            archivo.guardar(datos, generador.texto(trabajo), nombreTrabajo);
        } else {
            impresora.imprimir(datos, nombreTrabajo);
        }
    }

    private boolean esperar() {
        try {
            Thread.sleep(pausaReintento);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static String pedido(TrabajoImpresion trabajo) {
        if (trabajo.motivo() == Motivo.PRUEBA) {
            return "Prueba";
        }
        var pedido = trabajo.ticket() == null ? null : trabajo.ticket().pedido();
        if (pedido == null) {
            return "#?";
        }
        return "#" + (pedido.numero() != null ? pedido.numero() : pedido.id());
    }

    @Override
    public void close() {
        colas.values().forEach(ExecutorService::shutdownNow);
        colas.clear();
    }
}
