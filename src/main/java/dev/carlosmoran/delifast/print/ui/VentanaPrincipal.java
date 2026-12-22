package dev.carlosmoran.delifast.print.ui;

import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import dev.carlosmoran.delifast.print.app.Agente;
import dev.carlosmoran.delifast.print.app.InicioAutomatico;

/** Ventana de DeliFast Print: P01 mientras no está vinculado; P02/P03 después. */
public final class VentanaPrincipal extends JFrame {

    private final CardLayout pantallas = new CardLayout();
    private final JPanel raiz = new JPanel(pantallas);
    private final PanelVincular vincular;
    private final PanelConectado conectado;
    private Agente.Estado ultimoEstado;

    /**
     * @param alCerrar qué hacer al pulsar la X: con bandeja del sistema solo se oculta; sin ella, se sale
     */
    public VentanaPrincipal(Agente agente, InicioAutomatico inicio, Runnable alCerrar) {
        super("DeliFast Print");
        setIconImages(iconos());
        vincular = new PanelVincular(agente);
        conectado = new PanelConectado(agente, inicio);
        raiz.add(vincular, "vincular");
        raiz.add(conectado, "conectado");
        setContentPane(raiz);
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                alCerrar.run();
            }
        });
        setSize(new Dimension(480, 680));
        setMinimumSize(new Dimension(420, 560));
        setLocationRelativeTo(null);
        agente.alCambiar(i -> SwingUtilities.invokeLater(() -> mostrar(i)));
    }

    private void mostrar(Agente.Instantanea i) {
        if (i.estado() == Agente.Estado.VINCULANDO) {
            vincular.mostrar(i);
            pantallas.show(raiz, "vincular");
            if (ultimoEstado != null && ultimoEstado != Agente.Estado.VINCULANDO) {
                traerAlFrente(); // se ha desvinculado: hay que verlo
            }
        } else {
            conectado.mostrar(i);
            pantallas.show(raiz, "conectado");
        }
        ultimoEstado = i.estado();
    }

    /** Icono de la aplicación (impresora blanca sobre el degradado de la marca). */
    private static java.util.List<java.awt.Image> iconos() {
        try (var entrada = VentanaPrincipal.class.getResourceAsStream("/dev/carlosmoran/delifast/print/iconos/app.png")) {
            if (entrada != null) {
                java.awt.image.BufferedImage original = javax.imageio.ImageIO.read(entrada);
                return java.util.stream.IntStream.of(16, 24, 32, 48, 64, 128, 256)
                        .mapToObj(t -> (java.awt.Image) original.getScaledInstance(t, t, java.awt.Image.SCALE_SMOOTH))
                        .toList();
            }
        } catch (java.io.IOException e) {
            // se usa el dibujado
        }
        return Iconos.imagenes(null);
    }

    public void traerAlFrente() {
        if (!isVisible()) {
            setVisible(true);
        }
        setExtendedState(getExtendedState() & ~Frame.ICONIFIED);
        toFront();
        requestFocus();
    }
}
