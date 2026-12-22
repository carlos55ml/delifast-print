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
import dev.carlosmoran.delifast.print.app.Version;

/** Ventana de DeliFast Print: P01 mientras no está vinculado; P02/P03 después. */
public final class VentanaPrincipal extends JFrame {

    private final CardLayout pantallas = new CardLayout();
    private final JPanel raiz = new JPanel(pantallas);
    private final PanelVincular vincular;
    private final PanelConectado conectado;
    private Agente.Estado ultimoEstado;
    private final JPanel avisoActualizacion = new JPanel(new java.awt.BorderLayout(12, 0));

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
        JPanel contenido = new JPanel(new java.awt.BorderLayout());
        contenido.setBackground(Tema.BLANCO);
        contenido.add(raiz, java.awt.BorderLayout.CENTER);
        javax.swing.JLabel version = new javax.swing.JLabel("DeliFast Print " + Version.ACTUAL,
                javax.swing.SwingConstants.RIGHT);
        version.setFont(Tema.texto(java.awt.Font.PLAIN, 12f));
        version.setForeground(new java.awt.Color(0x9A9A9A));
        version.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 32, 10, 32));
        contenido.add(version, java.awt.BorderLayout.SOUTH);
        avisoActualizacion.setVisible(false);
        contenido.add(avisoActualizacion, java.awt.BorderLayout.NORTH);
        setContentPane(contenido);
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

    /** Barra amarilla arriba: "Hay una versión nueva (1.0.3)" + botón Actualizar. */
    public void mostrarActualizacion(String version, Runnable actualizar) {
        avisoActualizacion.removeAll();
        avisoActualizacion.setBackground(Tema.AVISO_FONDO);
        avisoActualizacion.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 32, 10, 24));
        javax.swing.JLabel texto = new javax.swing.JLabel("Hay una versión nueva: " + version);
        texto.setFont(Tema.texto(java.awt.Font.BOLD, 13f));
        texto.setForeground(Tema.AVISO_TEXTO);
        avisoActualizacion.add(texto, java.awt.BorderLayout.CENTER);
        javax.swing.JButton boton = new javax.swing.JButton("Actualizar");
        boton.setFont(Tema.texto(java.awt.Font.BOLD, 13f));
        boton.addActionListener(e -> {
            boton.setEnabled(false);
            boton.setText("Actualizando…");
            actualizar.run();
            // Si se cancela (p. ej. la contraseña en Linux), el programa sigue abierto: se puede reintentar.
            javax.swing.Timer reintento = new javax.swing.Timer(20_000, ev -> {
                boton.setEnabled(true);
                boton.setText("Actualizar");
            });
            reintento.setRepeats(false);
            reintento.start();
        });
        avisoActualizacion.add(boton, java.awt.BorderLayout.EAST);
        avisoActualizacion.setVisible(true);
        avisoActualizacion.revalidate();
        avisoActualizacion.repaint();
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
