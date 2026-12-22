package dev.carlosmoran.delifast.print.simulado;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import dev.carlosmoran.delifast.print.api.ClienteApi;
import dev.carlosmoran.delifast.print.api.Modelos.ActualizacionAgente;
import dev.carlosmoran.delifast.print.api.Modelos.EstadoResultado;
import dev.carlosmoran.delifast.print.api.Modelos.EstadoVinculacion;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraConfigurada;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraDetectada;
import dev.carlosmoran.delifast.print.api.Modelos.InformeImpresoras;
import dev.carlosmoran.delifast.print.api.Modelos.LineaTicket;
import dev.carlosmoran.delifast.print.api.Modelos.ModificacionLinea;
import dev.carlosmoran.delifast.print.api.Modelos.ListaImpresoras;
import dev.carlosmoran.delifast.print.api.Modelos.ListaTrabajos;
import dev.carlosmoran.delifast.print.api.Modelos.Motivo;
import dev.carlosmoran.delifast.print.api.Modelos.NegocioRef;
import dev.carlosmoran.delifast.print.api.Modelos.NegocioTicket;
import dev.carlosmoran.delifast.print.api.Modelos.ClienteTicket;
import dev.carlosmoran.delifast.print.api.Modelos.PedidoTicket;
import dev.carlosmoran.delifast.print.api.Modelos.ResultadoTrabajo;
import dev.carlosmoran.delifast.print.api.Modelos.SolicitudToken;
import dev.carlosmoran.delifast.print.api.Modelos.SolicitudVinculacion;
import dev.carlosmoran.delifast.print.api.Modelos.Ticket;
import dev.carlosmoran.delifast.print.api.Modelos.TipoTicket;
import dev.carlosmoran.delifast.print.api.Modelos.TrabajoImpresion;
import dev.carlosmoran.delifast.print.api.Modelos.Vinculacion;

/**
 * Backend simulado en memoria con los endpoints {@code /agente/**} del contrato v0.13.0, más un mini
 * panel HTML en {@code /} para confirmar el código, configurar impresoras y lanzar pedidos de ejemplo.
 * Sirve para desarrollar y enseñar el agente sin el backend real ({@code --simulado}) y para los tests.
 */
public class ServidorSimulado implements AutoCloseable {

    private static final String ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    private final SecureRandom azar = new SecureRandom();
    private final AtomicLong ids = new AtomicLong(1);
    private final AtomicLong numeroPedido = new AtomicLong(41);
    private final HttpServer servidor;

    // Estado (protegido por "this")
    private final Map<String, VinculacionPendiente> porClave = new HashMap<>();
    private final Map<String, String> tokens = new HashMap<>(); // token → nombre del agente
    private final Map<String, ImpresoraSimulada> impresoras = new LinkedHashMap<>(); // clave → impresora
    private final List<TrabajoSimulado> trabajos = new ArrayList<>();
    private String versionPublicada = "1.0.0";
    private int desconexiones;

    /** Veces que un agente ha avisado de que se cierra (POST /agente/desconexion). */
    public synchronized int desconexiones() {
        return desconexiones;
    }

    private static final class VinculacionPendiente {
        String codigo;
        String clave;
        String nombreEquipo;
        OffsetDateTime expira;
        String nombreConfirmado;
        String token;
        boolean entregado;
    }

    public static final class ImpresoraSimulada {
        public long id;
        public String clave;
        public String nombre;
        public TipoTicket tipoTicket;
        public int anchoPapel = 80;
        public int copias = 1;
        public boolean activa;
        public List<String> categorias = new ArrayList<>();

        ImpresoraConfigurada comoAgente() {
            return new ImpresoraConfigurada(id, clave, nombre, tipoTicket != null, tipoTicket, anchoPapel, copias, activa);
        }
    }

    public static final class TrabajoSimulado {
        public TrabajoImpresion trabajo;
        public String estado = "PENDIENTE";
        public String error;
    }

    public ServidorSimulado(int puerto) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", puerto), 0);
        servidor.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        servidor.createContext("/", this::atender);
    }

    public ServidorSimulado iniciar() {
        servidor.start();
        return this;
    }

    public String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    @Override
    public void close() {
        servidor.stop(0);
    }

    // --- API para tests y para el mini panel ---

    /** Confirma el código como lo haría el dueño en N16. */
    public synchronized boolean confirmar(String codigo, String nombre) {
        for (VinculacionPendiente v : porClave.values()) {
            if (v.codigo.equalsIgnoreCase(codigo.strip()) && v.token == null && v.expira.isAfter(ahora())) {
                v.nombreConfirmado = nombre == null || nombre.isBlank() ? v.nombreEquipo : nombre;
                v.token = "dfp_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes(32));
                tokens.put(v.token, v.nombreConfirmado);
                return true;
            }
        }
        return false;
    }

    /** Último código pedido (para tests). */
    public synchronized String ultimoCodigo() {
        return porClave.values().stream().filter(v -> v.token == null).map(v -> v.codigo).reduce((a, b) -> b)
                .orElse(null);
    }

    /** Quita el ordenador (DELETE /negocio/impresion/agentes/{id}): sus tokens dejan de valer. */
    public synchronized void revocarTodo() {
        tokens.clear();
    }

    public synchronized List<ImpresoraSimulada> impresoras() {
        return new ArrayList<>(impresoras.values());
    }

    public synchronized void configurar(long impresoraId, String nombre, TipoTicket tipo, int ancho, int copias,
                                        boolean activa, List<String> categorias) {
        for (ImpresoraSimulada i : impresoras.values()) {
            if (i.id == impresoraId) {
                if (nombre != null && !nombre.isBlank()) {
                    i.nombre = nombre;
                }
                i.tipoTicket = tipo;
                i.anchoPapel = ancho;
                i.copias = copias;
                i.activa = activa;
                i.categorias = categorias == null ? List.of() : categorias;
            }
        }
    }

    /** Simula aceptar un pedido: un trabajo por impresora activa y configurada que tenga algo que imprimir. */
    public synchronized List<Long> aceptarPedidoDeEjemplo() {
        Ticket completo = ticketDeEjemplo(numeroPedido.incrementAndGet());
        List<Long> creados = new ArrayList<>();
        for (ImpresoraSimulada i : impresoras.values()) {
            if (!i.activa || i.tipoTicket == null) {
                continue;
            }
            Ticket ticket = i.tipoTicket == TipoTicket.COCINA ? paraCocina(completo, i.categorias) : completo;
            if (ticket.lineas().isEmpty()) {
                continue;
            }
            creados.add(encolar(i, ticket, Motivo.ACEPTACION));
        }
        notifyAll();
        return creados;
    }

    /** "Imprimir prueba" de N18; funciona aunque la impresora no esté configurada. */
    public synchronized long imprimirPrueba(long impresoraId) {
        ImpresoraSimulada impresora = impresoras.values().stream().filter(i -> i.id == impresoraId).findFirst()
                .orElseThrow();
        TipoTicket tipo = impresora.tipoTicket == null ? TipoTicket.COMPLETO : impresora.tipoTicket;
        Ticket ejemplo = ticketDeEjemplo(0);
        long id = encolar(impresora, tipo == TipoTicket.COCINA ? paraCocina(ejemplo, List.of()) : ejemplo,
                Motivo.PRUEBA, tipo);
        notifyAll();
        return id;
    }

    public synchronized List<TrabajoSimulado> trabajos() {
        return new ArrayList<>(trabajos);
    }

    public synchronized void publicarVersion(String version) {
        versionPublicada = version;
    }

    // --- HTTP ---

    private void atender(HttpExchange intercambio) throws IOException {
        try (intercambio) {
            String metodo = intercambio.getRequestMethod();
            String ruta = intercambio.getRequestURI().getPath();
            if (ruta.startsWith("/agente/")) {
                atenderAgente(intercambio, metodo, ruta);
            } else {
                PanelSimulado.atender(this, intercambio, metodo, ruta);
            }
        } catch (RuntimeException e) {
            responder(intercambio, 500, Map.of("detail", String.valueOf(e.getMessage())));
        }
    }

    private void atenderAgente(HttpExchange x, String metodo, String ruta) throws IOException {
        Map<String, String> query = query(x.getRequestURI().getRawQuery());
        if (metodo.equals("POST") && ruta.equals("/agente/vinculacion")) {
            SolicitudVinculacion s = leer(x, SolicitudVinculacion.class);
            responder(x, 201, nuevaVinculacion(s));
        } else if (metodo.equals("POST") && ruta.equals("/agente/vinculacion/token")) {
            SolicitudToken s = leer(x, SolicitudToken.class);
            consultarVinculacion(x, s.claveDispositivo());
        } else if (metodo.equals("GET") && ruta.equals("/agente/actualizacion")) {
            String version = query.getOrDefault("version", "0.0.0");
            String publicada;
            synchronized (this) {
                publicada = versionPublicada;
            }
            responder(x, 200, new ActualizacionAgente(publicada, mayor(publicada, version),
                    "https://github.com/carlos55ml/delifast-print/releases/latest"));
        } else if (autenticado(x) == null) {
            responder(x, 401, Map.of("title", "AgenteNoAutenticado", "detail", "Token no válido"));
        } else if (metodo.equals("POST") && ruta.equals("/agente/desconexion")) {
            synchronized (this) {
                desconexiones++;
            }
            responder(x, 204, null);
        } else if (metodo.equals("PUT") && ruta.equals("/agente/impresoras")) {
            InformeImpresoras informe = leer(x, InformeImpresoras.class);
            responder(x, 200, new ListaImpresoras(registrarImpresoras(informe)));
        } else if (metodo.equals("GET") && ruta.equals("/agente/trabajos")) {
            int esperar = Math.max(0, Math.min(30, Integer.parseInt(query.getOrDefault("esperar", "25"))));
            responder(x, 200, new ListaTrabajos(esperarTrabajos(esperar)));
        } else if (metodo.equals("POST") && ruta.matches("/agente/trabajos/\\d+/resultado")) {
            long id = Long.parseLong(ruta.split("/")[3]);
            ResultadoTrabajo resultado = leer(x, ResultadoTrabajo.class);
            synchronized (this) {
                trabajos.stream().filter(t -> t.trabajo.id() == id).findFirst().ifPresent(t -> {
                    t.estado = resultado.estado() == EstadoResultado.IMPRESO ? "IMPRESO" : "ERROR";
                    t.error = resultado.error();
                });
            }
            responder(x, 204, null);
        } else {
            responder(x, 404, Map.of("detail", "No existe " + metodo + " " + ruta));
        }
    }

    private synchronized Vinculacion nuevaVinculacion(SolicitudVinculacion s) {
        VinculacionPendiente v = new VinculacionPendiente();
        v.codigo = codigo();
        v.clave = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes(32));
        v.nombreEquipo = s.nombreEquipo();
        v.expira = ahora().plusMinutes(10);
        porClave.put(v.clave, v);
        return new Vinculacion(v.codigo, v.clave, v.expira, 1,
                url() + "/negocio/configuracion/impresoras?vincular=" + v.codigo);
    }

    private void consultarVinculacion(HttpExchange x, String clave) throws IOException {
        EstadoVinculacion estado;
        synchronized (this) {
            VinculacionPendiente v = porClave.get(clave);
            if (v == null || v.entregado) {
                responder(x, 404, Map.of("detail", "Clave no válida"));
                return;
            }
            if (v.token == null && v.expira.isBefore(ahora())) {
                responder(x, 410, Map.of("detail", "El código ha caducado"));
                return;
            }
            if (v.token == null) {
                estado = new EstadoVinculacion("PENDIENTE", null, null, null, null);
            } else {
                v.entregado = true;
                estado = new EstadoVinculacion("CONFIRMADA", 7L, v.nombreConfirmado, v.token,
                        new NegocioRef(3L, "Hamburguesería Pepe"));
            }
        }
        responder(x, 200, estado);
    }

    private synchronized String autenticado(HttpExchange x) {
        String cabecera = x.getRequestHeaders().getFirst("Authorization");
        if (cabecera == null || !cabecera.startsWith("Bearer ")) {
            return null;
        }
        return tokens.get(cabecera.substring(7));
    }

    private synchronized List<ImpresoraConfigurada> registrarImpresoras(InformeImpresoras informe) {
        for (ImpresoraDetectada d : informe.impresoras()) {
            impresoras.computeIfAbsent(d.clave(), clave -> {
                ImpresoraSimulada nueva = new ImpresoraSimulada();
                nueva.id = 10 + impresoras.size() + 1;
                nueva.clave = clave;
                nueva.nombre = d.nombreSistema() != null ? d.nombreSistema() : d.host();
                return nueva;
            });
        }
        return impresoras.values().stream().map(ImpresoraSimulada::comoAgente).toList();
    }

    private List<TrabajoImpresion> esperarTrabajos(int segundos) {
        long limite = System.currentTimeMillis() + segundos * 1000L;
        synchronized (this) {
            while (true) {
                List<TrabajoImpresion> pendientes = new ArrayList<>();
                for (TrabajoSimulado t : trabajos) {
                    if (t.estado.equals("PENDIENTE") && pendientes.size() < 20) {
                        t.estado = "ENVIADO";
                        pendientes.add(t.trabajo);
                    }
                }
                long falta = limite - System.currentTimeMillis();
                if (!pendientes.isEmpty() || falta <= 0) {
                    return pendientes;
                }
                try {
                    wait(falta);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return List.of();
                }
            }
        }
    }

    private long encolar(ImpresoraSimulada impresora, Ticket ticket, Motivo motivo) {
        return encolar(impresora, ticket, motivo, impresora.tipoTicket);
    }

    private long encolar(ImpresoraSimulada impresora, Ticket ticket, Motivo motivo, TipoTicket tipo) {
        TrabajoSimulado t = new TrabajoSimulado();
        t.trabajo = new TrabajoImpresion(500 + ids.getAndIncrement(), impresora.id, tipo, motivo, impresora.anchoPapel,
                impresora.copias, ahora(), ticket);
        trabajos.add(t);
        return t.trabajo.id();
    }

    // --- Datos de ejemplo ---

    static Ticket ticketDeEjemplo(long numero) {
        List<LineaTicket> lineas = List.of(
                new LineaTicket(2, "Burger clásica", "Hamburguesas", new BigDecimal("10.00"), new BigDecimal("20.00"),
                        List.of(new ModificacionLinea("OPCION", "Punto", "Al punto", null),
                                new ModificacionLinea("SIN", "Cebolla", null),
                                new ModificacionLinea("EXTRA", "Bacon", new BigDecimal("1.50")))),
                new LineaTicket(1, "Bocadillo de lomo con queso", "Bocadillos", new BigDecimal("5.20"),
                        new BigDecimal("5.20")),
                new LineaTicket(1, "Patatas gajo", "Entrantes", new BigDecimal("3.00"), new BigDecimal("3.00")),
                new LineaTicket(2, "Refresco de cola", "Bebidas", new BigDecimal("1.80"), new BigDecimal("3.60")));
        return new Ticket(
                new NegocioTicket("Hamburguesería Pepe", "C/ Sevilla 24 · Osuna", "955 820 123"),
                new PedidoTicket(1000 + numero, (int) numero, "DF-3-%06d".formatted(numero), ahora(),
                        numero % 2 == 0 ? "APP" : "NEGOCIO", 30),
                new ClienteTicket("Ana López", "612 345 678", "C/ Mayor 3, 2º B · Osuna"),
                lineas, "Llamar al timbre", new BigDecimal("31.80"), new BigDecimal("2.00"),
                new BigDecimal("33.80"), "EFECTIVO");
    }

    static Ticket paraCocina(Ticket t, List<String> categorias) {
        List<LineaTicket> lineas = t.lineas().stream()
                .filter(l -> categorias.isEmpty() || categorias.contains(l.categoria()))
                .filter(l -> categorias.isEmpty() ? !"Bebidas".equals(l.categoria()) : true)
                .map(l -> new LineaTicket(l.cantidad(), l.producto(), l.categoria(), null, null,
                        l.modificaciones().stream().map(m -> new ModificacionLinea(m.tipo(), m.grupo(), m.nombre(), null)).toList()))
                .toList();
        return new Ticket(t.negocio(), t.pedido(), null, lineas, t.nota(), null, null, null, null);
    }

    // --- Utilidades ---

    private String codigo() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                sb.append('-');
            }
            sb.append(ALFABETO.charAt(azar.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }

    private byte[] bytes(int n) {
        byte[] b = new byte[n];
        azar.nextBytes(b);
        return b;
    }

    private static OffsetDateTime ahora() {
        return OffsetDateTime.now(ZoneOffset.UTC).withNano(0);
    }

    static boolean mayor(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < 3; i++) {
            int c = Integer.compare(Integer.parseInt(x[i]), Integer.parseInt(y[i]));
            if (c != 0) {
                return c > 0;
            }
        }
        return false;
    }

    static Map<String, String> query(String crudo) {
        Map<String, String> valores = new HashMap<>();
        if (crudo == null || crudo.isEmpty()) {
            return valores;
        }
        for (String par : crudo.split("&")) {
            int igual = par.indexOf('=');
            String clave = URLDecoder.decode(igual < 0 ? par : par.substring(0, igual), StandardCharsets.UTF_8);
            String valor = igual < 0 ? "" : URLDecoder.decode(par.substring(igual + 1), StandardCharsets.UTF_8);
            valores.put(clave, valor);
        }
        return valores;
    }

    private static <T> T leer(HttpExchange x, Class<T> tipo) throws IOException {
        return ClienteApi.JSON.readValue(x.getRequestBody().readAllBytes(), tipo);
    }

    static void responder(HttpExchange x, int estado, Object cuerpo) throws IOException {
        if (cuerpo == null) {
            x.sendResponseHeaders(estado, -1);
            return;
        }
        byte[] bytes = ClienteApi.JSON.writeValueAsBytes(cuerpo);
        x.getResponseHeaders().set("Content-Type", estado >= 400 ? "application/problem+json" : "application/json");
        x.sendResponseHeaders(estado, bytes.length);
        try (OutputStream salida = x.getResponseBody()) {
            salida.write(bytes);
        }
    }
}
