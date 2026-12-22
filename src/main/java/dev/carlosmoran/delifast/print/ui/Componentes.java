package dev.carlosmoran.delifast.print.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextPane;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;

/** Piezas de las ventanas P01–P03 con el aspecto de Figma. */
final class Componentes {

    static final int MARGEN = 32;

    private Componentes() {
    }

    /** Párrafo con ajuste de línea automático. */
    static JTextPane parrafo(String texto, Font fuente, Color color) {
        JTextPane panel = new JTextPane();
        panel.setEditable(false);
        panel.setFocusable(false);
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder());
        panel.setMargin(new Insets(0, 0, 0, 0));
        panel.setFont(fuente);
        panel.setForeground(color);
        SimpleAttributeSet interlineado = new SimpleAttributeSet();
        StyleConstants.setLineSpacing(interlineado, 0.15f);
        panel.getStyledDocument().setParagraphAttributes(0, 0, interlineado, false);
        panel.setText(texto);
        panel.setAlignmentX(0f);
        return panel;
    }

    static JLabel etiqueta(String texto, Font fuente, Color color) {
        JLabel etiqueta = new JLabel(texto);
        etiqueta.setFont(fuente);
        etiqueta.setForeground(color);
        etiqueta.setAlignmentX(0f);
        // Poppins sobresale un poco del ancho que calcula Swing: sin este margen se corta la última letra.
        etiqueta.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 3));
        return etiqueta;
    }

    static JPanel columna() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        panel.setAlignmentX(0f);
        return panel;
    }

    static java.awt.Component hueco(int alto) {
        return Box.createRigidArea(new Dimension(0, alto));
    }

    /** Ocupa todo el ancho disponible en un BoxLayout vertical. */
    static <T extends JComponent> T anchoCompleto(T componente) {
        componente.setAlignmentX(0f);
        componente.setMaximumSize(new Dimension(Integer.MAX_VALUE, componente.getPreferredSize().height));
        return componente;
    }

    // --- Botones ---

    /** Botón principal con el degradado de la marca (rojo → naranja). */
    static JButton botonDegradado(String texto) {
        JButton boton = new BotonPintado(texto, true);
        boton.setForeground(Color.WHITE);
        return boton;
    }

    /** Botón secundario: contorno y texto rojos. */
    static JButton botonContorno(String texto) {
        JButton boton = new BotonPintado(texto, false);
        boton.setForeground(Tema.ROJO);
        return boton;
    }

    private static final class BotonPintado extends JButton {
        private final boolean degradado;

        BotonPintado(String texto, boolean degradado) {
            super(texto);
            this.degradado = degradado;
            setFont(Tema.texto(Font.BOLD, 15f));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(200, 44));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            setAlignmentX(0f);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Iconos.suavizar(g2);
            int w = getWidth();
            int h = getHeight();
            var forma = new RoundRectangle2D.Float(0.75f, 0.75f, w - 1.5f, h - 1.5f, 16, 16);
            boolean pulsado = getModel().isPressed();
            boolean encima = getModel().isRollover();
            if (degradado) {
                Color a = pulsado ? Tema.ROJO.darker() : Tema.ROJO;
                Color b = pulsado ? Tema.NARANJA.darker() : Tema.NARANJA;
                g2.setPaint(new GradientPaint(0, 0, a, w, 0, b));
                g2.fill(forma);
                if (encima && !pulsado) {
                    g2.setColor(new Color(255, 255, 255, 28));
                    g2.fill(forma);
                }
            } else {
                g2.setColor(pulsado ? Tema.ROJO_CLARO : encima ? new Color(0xFFF6F5) : Color.WHITE);
                g2.fill(forma);
                g2.setColor(Tema.ROJO);
                g2.setStroke(new BasicStroke(1.5f));
                g2.draw(forma);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    // --- Pastillas de estado ---

    /** Pastilla redondeada con icono y texto ("Conectado · Pepe Burger", "Impreso"...). */
    static final class Pastilla extends JLabel {
        private Color fondo;

        Pastilla() {
            setFont(Tema.texto(Font.PLAIN, 13f));
            setIconTextGap(7);
            setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 12));
            setAlignmentX(0f);
        }

        void mostrar(Icon icono, String texto, Color colorTexto, Color colorFondo) {
            setIcon(icono);
            setText(texto);
            setForeground(colorTexto);
            fondo = colorFondo;
            repaint();
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (fondo != null) {
                Graphics2D g2 = (Graphics2D) g.create();
                Iconos.suavizar(g2);
                g2.setColor(fondo);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    // --- Tarjeta gris redondeada ---

    static JPanel tarjeta() {
        JPanel panel = new JPanel(new BorderLayout(14, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                Iconos.suavizar(g2);
                g2.setColor(Tema.FONDO_TARJETA);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 14, 14));
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        panel.setAlignmentX(0f);
        return panel;
    }

    // --- Pestañas (texto con subrayado rojo, como en Figma) ---

    static final class Pestanas extends JComponent {
        private final List<String> titulos;
        private final List<Integer> posiciones = new ArrayList<>();
        private final List<Integer> anchos = new ArrayList<>();
        private final IntConsumer alCambiar;
        private int seleccionada;

        Pestanas(List<String> titulos, IntConsumer alCambiar) {
            this.titulos = titulos;
            this.alCambiar = alCambiar;
            setFont(Tema.texto(Font.BOLD, 15f));
            setAlignmentX(0f);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    for (int i = 0; i < posiciones.size(); i++) {
                        if (e.getX() >= posiciones.get(i) && e.getX() <= posiciones.get(i) + anchos.get(i)) {
                            seleccionar(i);
                        }
                    }
                }
            });
        }

        void seleccionar(int indice) {
            if (indice != seleccionada) {
                seleccionada = indice;
                repaint();
                alCambiar.accept(indice);
            }
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(300, 34);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, 34);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Iconos.suavizar(g2);
            FontMetrics fm = g2.getFontMetrics(getFont());
            g2.setFont(getFont());
            int alto = getHeight();
            g2.setColor(Tema.BORDE);
            g2.fillRect(0, alto - 1, getWidth(), 1);
            posiciones.clear();
            anchos.clear();
            int x = 0;
            for (int i = 0; i < titulos.size(); i++) {
                String titulo = titulos.get(i);
                int ancho = fm.stringWidth(titulo);
                posiciones.add(x);
                anchos.add(ancho);
                boolean activa = i == seleccionada;
                g2.setColor(activa ? Tema.ROJO : Tema.TEXTO_SECUNDARIO);
                g2.drawString(titulo, x, alto - 12);
                if (activa) {
                    g2.fill(new RoundRectangle2D.Float(x, alto - 3, ancho, 3, 3, 3));
                }
                x += ancho + 28;
            }
            g2.dispose();
        }
    }

    // --- Interruptor (switch verde de Figma) ---

    static final class Interruptor extends JComponent {
        private boolean activado;
        private final java.util.function.Consumer<Boolean> alCambiar;

        Interruptor(boolean activado, java.util.function.Consumer<Boolean> alCambiar) {
            this.activado = activado;
            this.alCambiar = alCambiar;
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    setActivado(!Interruptor.this.activado);
                    Interruptor.this.alCambiar.accept(Interruptor.this.activado);
                }
            });
        }

        void setActivado(boolean valor) {
            activado = valor;
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(44, 24);
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Iconos.suavizar(g2);
            g2.setColor(activado ? Tema.EXITO : new Color(0xC8C8C8));
            g2.fill(new RoundRectangle2D.Float(0, 0, 44, 24, 24, 24));
            g2.setColor(Color.WHITE);
            int x = activado ? 22 : 2;
            g2.fillOval(x, 2, 20, 20);
            g2.dispose();
        }
    }

    /** Fila horizontal sin márgenes, alineada a la izquierda. */
    static JPanel fila(int hueco) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, hueco, 0));
        panel.setOpaque(false);
        panel.setAlignmentX(0f);
        return panel;
    }
}
