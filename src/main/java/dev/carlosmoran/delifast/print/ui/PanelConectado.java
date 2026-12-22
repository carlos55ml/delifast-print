package dev.carlosmoran.delifast.print.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;

import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraConfigurada;
import dev.carlosmoran.delifast.print.api.Modelos.TipoTicket;
import dev.carlosmoran.delifast.print.app.Agente;
import dev.carlosmoran.delifast.print.app.InicioAutomatico;
import dev.carlosmoran.delifast.print.impresoras.Impresora;
import dev.carlosmoran.delifast.print.trabajos.RegistroTrabajo;

/** P02 (pestaña Impresoras) y P03 (pestaña Estado) con la cabecera de conexión. */
final class PanelConectado extends JPanel {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final Agente agente;
    private final Componentes.Pastilla conexion = new Componentes.Pastilla();
    private final JPanel listaImpresoras = Componentes.columna();
    private final JPanel listaTrabajos = Componentes.columna();
    private final CardLayout tarjetas = new CardLayout();
    private final JPanel contenido = new JPanel(tarjetas);

    PanelConectado(Agente agente, InicioAutomatico inicio) {
        super(new BorderLayout());
        this.agente = agente;
        setBackground(Tema.BLANCO);
        setBorder(BorderFactory.createEmptyBorder(28, Componentes.MARGEN, 24, Componentes.MARGEN));

        JPanel cabecera = Componentes.columna();
        cabecera.add(new Logo(30.77f));
        cabecera.add(Componentes.hueco(24));
        cabecera.add(conexion);
        cabecera.add(Componentes.hueco(16));
        cabecera.add(new Componentes.Pestanas(List.of("Impresoras", "Estado"),
                i -> tarjetas.show(contenido, i == 0 ? "impresoras" : "estado")));
        cabecera.add(Componentes.hueco(14));
        add(cabecera, BorderLayout.NORTH);

        contenido.setOpaque(false);
        contenido.add(pestanaImpresoras(inicio), "impresoras");
        contenido.add(pestanaEstado(), "estado");
        add(contenido, BorderLayout.CENTER);

        agente.historial().alCambiar(registros -> javax.swing.SwingUtilities.invokeLater(() -> pintarTrabajos(registros)));
        pintarTrabajos(agente.historial().registros());
    }

    // --- P02 ---

    private JPanel pestanaImpresoras(InicioAutomatico inicio) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);

        JPanel arriba = Componentes.columna();
        arriba.add(Componentes.etiqueta("Impresoras de este ordenador", Tema.subtitulo(17f), Tema.TEXTO));
        arriba.add(Componentes.hueco(12));
        panel.add(arriba, BorderLayout.NORTH);
        panel.add(desplazable(listaImpresoras), BorderLayout.CENTER);

        JPanel abajo = Componentes.columna();
        abajo.add(Componentes.hueco(12));
        abajo.add(Componentes.parrafo("Elige en el panel qué ticket saca cada impresora. Puedes cerrar esta ventana: "
                + "DeliFast Print sigue funcionando en la bandeja del sistema.", Tema.texto(Font.PLAIN, 13f),
                Tema.TEXTO_SECUNDARIO));
        abajo.add(Componentes.hueco(14));

        JPanel fila = Componentes.fila(0);
        fila.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        Componentes.Interruptor interruptor = new Componentes.Interruptor(inicio.activado(), activar -> {
            if (!inicio.cambiar(activar)) {
                javax.swing.JOptionPane.showMessageDialog(this, "No se pudo cambiar el inicio automático.",
                        "DeliFast Print", javax.swing.JOptionPane.WARNING_MESSAGE);
            }
        });
        interruptor.setEnabled(inicio.disponible());
        fila.add(interruptor);
        JLabel texto = Componentes.etiqueta("   Iniciar con el ordenador", Tema.texto(Font.PLAIN, 15f), Tema.TEXTO);
        fila.add(texto);
        fila.setVisible(inicio.disponible());
        abajo.add(fila);
        abajo.add(Componentes.hueco(16));

        JButton panelWeb = Componentes.botonContorno("Abrir el panel de DeliFast");
        panelWeb.addActionListener(e -> Escritorio.abrir(urlPanel()));
        abajo.add(panelWeb);
        panel.add(abajo, BorderLayout.SOUTH);
        return panel;
    }

    private String urlPanel() {
        String base = agente.configuracion().panelUrl;
        return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + "/negocio/configuracion/impresoras";
    }

    private void pintarImpresoras(Agente.Instantanea i) {
        listaImpresoras.removeAll();
        Map<String, ImpresoraConfigurada> porClave = i.impresorasPanel().stream()
                .filter(r -> r.clave() != null)
                .collect(Collectors.toMap(ImpresoraConfigurada::clave, Function.identity(), (a, b) -> a));
        if (i.impresorasLocales().isEmpty()) {
            listaImpresoras.add(Componentes.parrafo("Todavía no se ve ninguna impresora. Conéctala y enciéndela: "
                    + "aparecerá aquí sola en un minuto.", Tema.texto(Font.PLAIN, 14f), Tema.TEXTO_SECUNDARIO));
            listaImpresoras.add(Componentes.hueco(8));
            JButton buscar = enlace("Buscar impresoras de red");
            buscar.addActionListener(e -> agente.buscarImpresorasRed());
            listaImpresoras.add(buscar);
        }
        for (Impresora local : i.impresorasLocales()) {
            ImpresoraConfigurada remota = porClave.get(local.clave());
            boolean renombrada = remota != null && remota.nombre() != null && !remota.nombre().equals(local.nombre());
            // Con el nombre del panel ("Impresora cocina") de título, el del sistema pasa al detalle.
            String titulo = renombrada ? remota.nombre() : local.nombre();
            String origen = renombrada && local instanceof dev.carlosmoran.delifast.print.impresoras.ImpresoraSistema
                    ? local.nombre() : local.descripcion();
            String detalle = origen + " · " + resumenPanel(remota);
            listaImpresoras.add(tarjeta(Iconos.impresora(24, Tema.TEXTO, null), titulo, detalle, null));
            listaImpresoras.add(Componentes.hueco(12));
        }
        listaImpresoras.revalidate();
        listaImpresoras.repaint();
    }

    private static String resumenPanel(ImpresoraConfigurada remota) {
        if (remota == null) {
            return "enviando al panel…";
        }
        if (!remota.configurada()) {
            return "sin configurar en el panel";
        }
        String tipo = remota.tipoTicket() == TipoTicket.COCINA ? "Ticket de cocina" : "Ticket completo";
        return remota.activa() ? tipo : tipo + " (desactivada)";
    }

    // --- P03 ---

    private JPanel pestanaEstado() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        JPanel arriba = Componentes.columna();
        arriba.add(Componentes.etiqueta("Últimos trabajos", Tema.subtitulo(17f), Tema.TEXTO));
        arriba.add(Componentes.hueco(12));
        panel.add(arriba, BorderLayout.NORTH);
        panel.add(desplazable(listaTrabajos), BorderLayout.CENTER);

        JPanel leyenda = Componentes.columna();
        leyenda.add(Componentes.hueco(14));
        leyenda.add(Componentes.etiqueta("Icono en la bandeja del sistema", Tema.subtitulo(16f), Tema.TEXTO));
        leyenda.add(Componentes.hueco(10));
        JPanel iconos = Componentes.fila(0);
        iconos.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        iconos.add(elementoLeyenda(Tema.EXITO, "Conectado"));
        iconos.add(elementoLeyenda(Tema.AVISO, "Reconectando"));
        iconos.add(elementoLeyenda(Tema.ERROR, "Error o sin conexión"));
        leyenda.add(iconos);
        panel.add(leyenda, BorderLayout.SOUTH);
        return panel;
    }

    private static JLabel elementoLeyenda(Color punto, String texto) {
        JLabel etiqueta = Componentes.etiqueta(texto, Tema.texto(Font.PLAIN, 12.5f), Tema.TEXTO_SECUNDARIO);
        etiqueta.setIcon(Iconos.impresora(20, Tema.TEXTO, punto));
        etiqueta.setIconTextGap(6);
        etiqueta.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 12));
        return etiqueta;
    }

    private void pintarTrabajos(List<RegistroTrabajo> registros) {
        listaTrabajos.removeAll();
        if (registros.isEmpty()) {
            listaTrabajos.add(Componentes.parrafo("Aún no se ha impreso nada. Los tickets aparecerán aquí al aceptar "
                    + "pedidos o al imprimir una prueba desde el panel.", Tema.texto(Font.PLAIN, 14f),
                    Tema.TEXTO_SECUNDARIO));
        }
        for (RegistroTrabajo r : registros) {
            Componentes.Pastilla insignia = new Componentes.Pastilla();
            switch (r.estado()) {
                case IMPRESO -> insignia.mostrar(Iconos.check(14, Tema.EXITO_TEXTO), "Impreso", Tema.EXITO_TEXTO,
                        Tema.EXITO_FONDO);
                case IMPRIMIENDO -> insignia.mostrar(Iconos.impresora(14, Tema.AVISO_TEXTO, null), "Imprimiendo…",
                        Tema.AVISO_TEXTO, Tema.AVISO_FONDO);
                case REINTENTANDO, ERROR -> insignia.mostrar(Iconos.aviso(14, Tema.ERROR), recortar(r.mensaje(), 26),
                        Tema.ERROR, Tema.ERROR_FONDO);
            }
            if (r.mensaje() != null) {
                insignia.setToolTipText(r.mensaje());
            }
            listaTrabajos.add(tarjeta(null, r.titulo(), r.impresora() + " · " + HORA.format(r.hora()), insignia));
            listaTrabajos.add(Componentes.hueco(12));
        }
        listaTrabajos.revalidate();
        listaTrabajos.repaint();
    }

    // --- Comunes ---

    void mostrar(Agente.Instantanea i) {
        String negocio = i.negocio() == null ? "" : " · " + i.negocio();
        switch (i.estado()) {
            case CONECTADO -> conexion.mostrar(Iconos.check(14, Tema.EXITO_TEXTO), "Conectado" + negocio,
                    Tema.EXITO_TEXTO, Tema.EXITO_FONDO);
            case RECONECTANDO -> conexion.mostrar(Iconos.aviso(14, Tema.AVISO_TEXTO),
                    i.mensaje() == null ? "Conectando…" : i.mensaje(), Tema.AVISO_TEXTO, Tema.AVISO_FONDO);
            case ERROR -> conexion.mostrar(Iconos.aviso(14, Tema.ERROR),
                    "Error al imprimir · mira la pestaña Estado", Tema.ERROR, Tema.ERROR_FONDO);
            default -> {
                // VINCULANDO se pinta en PanelVincular
            }
        }
        pintarImpresoras(i);
    }

    private static JPanel tarjeta(Icon icono, String titulo, String detalle, java.awt.Component derecha) {
        JPanel tarjeta = Componentes.tarjeta();
        if (icono != null) {
            tarjeta.add(new JLabel(icono), BorderLayout.WEST);
        }
        JPanel textos = Componentes.columna();
        JLabel principal = Componentes.etiqueta(titulo, Tema.texto(Font.BOLD, 15f), Tema.TEXTO);
        JLabel secundario = Componentes.etiqueta(detalle, Tema.texto(Font.PLAIN, 13f), Tema.TEXTO_SECUNDARIO);
        for (JLabel etiqueta : new JLabel[] {principal, secundario}) {
            etiqueta.setMinimumSize(new Dimension(0, etiqueta.getPreferredSize().height));
            etiqueta.setToolTipText(etiqueta.getText());
        }
        textos.setMinimumSize(new Dimension(0, 0));
        textos.add(principal);
        textos.add(Componentes.hueco(3));
        textos.add(secundario);
        tarjeta.add(textos, BorderLayout.CENTER);
        if (derecha != null) {
            JPanel envoltorio = new JPanel(new java.awt.GridBagLayout());
            envoltorio.setOpaque(false);
            envoltorio.add(derecha);
            tarjeta.add(envoltorio, BorderLayout.EAST);
        }
        tarjeta.setMaximumSize(new Dimension(Integer.MAX_VALUE, tarjeta.getPreferredSize().height));
        return tarjeta;
    }

    /** Contenido de la lista: ocupa siempre el ancho visible (los textos largos se recortan con "…"). */
    private static final class AnchoFijo extends JPanel implements javax.swing.Scrollable {
        AnchoFijo() {
            super(new BorderLayout());
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle visible, int orientacion, int direccion) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle visible, int orientacion, int direccion) {
            return visible.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    private static JScrollPane desplazable(JPanel lista) {
        JPanel envoltorio = new AnchoFijo();
        envoltorio.setOpaque(false);
        envoltorio.add(lista, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(envoltorio, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    private static JButton enlace(String texto) {
        JButton boton = new JButton(texto);
        boton.setFont(Tema.texto(Font.BOLD, 14f));
        boton.setForeground(Tema.ROJO);
        boton.setBorderPainted(false);
        boton.setContentAreaFilled(false);
        boton.setFocusPainted(false);
        boton.setBorder(BorderFactory.createEmptyBorder());
        boton.setAlignmentX(0f);
        boton.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        return boton;
    }

    private static String recortar(String texto, int maximo) {
        if (texto == null) {
            return "";
        }
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
    }
}
