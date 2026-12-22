package dev.carlosmoran.delifast.print.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

import javax.swing.Icon;

/** Iconos dibujados a mano (impresora, check, aviso) para no depender de una librería de SVG. */
public final class Iconos {

    private Iconos() {
    }

    /** Icono de impresora de 24×24 escalado a {@code tamano}, opcionalmente con un punto de estado abajo a la derecha. */
    public static Icon impresora(int tamano, Color color, Color punto) {
        return new IconoDibujado(tamano, (g, s) -> pintarImpresora(g, s, color, punto));
    }

    public static Icon check(int tamano, Color color) {
        return new IconoDibujado(tamano, (g, s) -> {
            g.setColor(color);
            g.setStroke(new BasicStroke(s * 2.2f / 24f * 1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D p = new Path2D.Float();
            p.moveTo(s * 0.18, s * 0.52);
            p.lineTo(s * 0.40, s * 0.74);
            p.lineTo(s * 0.84, s * 0.28);
            g.draw(p);
        });
    }

    public static Icon aviso(int tamano, Color color) {
        return new IconoDibujado(tamano, (g, s) -> {
            g.setColor(color);
            g.setStroke(new BasicStroke(s * 1.8f / 24f * 1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D t = new Path2D.Float();
            t.moveTo(s * 0.5, s * 0.12);
            t.lineTo(s * 0.92, s * 0.86);
            t.lineTo(s * 0.08, s * 0.86);
            t.closePath();
            g.draw(t);
            g.drawLine(Math.round(s * 0.5f), Math.round(s * 0.40f), Math.round(s * 0.5f), Math.round(s * 0.60f));
            float r = s * 0.06f;
            g.fill(new java.awt.geom.Ellipse2D.Float(s * 0.5f - r, s * 0.72f - r, 2 * r, 2 * r));
        });
    }

    /** Imágenes de la impresora con punto de color para la bandeja y la ventana (varios tamaños). */
    public static List<Image> imagenes(Color punto) {
        return List.of(imagen(16, punto), imagen(24, punto), imagen(32, punto), imagen(48, punto), imagen(64, punto));
    }

    public static BufferedImage imagen(int tamano, Color punto) {
        BufferedImage img = new BufferedImage(tamano, tamano, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        suavizar(g);
        pintarImpresora(g, tamano, Tema.TEXTO, punto);
        g.dispose();
        return img;
    }

    private static void pintarImpresora(Graphics2D g, float s, Color color, Color punto) {
        float k = s / 24f;
        g.setColor(color);
        g.setStroke(new BasicStroke(2f * k, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // papel de arriba
        g.draw(new RoundRectangle2D.Float(7 * k, 3 * k, 10 * k, 5 * k, 1.5f * k, 1.5f * k));
        // cuerpo
        g.draw(new RoundRectangle2D.Float(3 * k, 8 * k, 18 * k, 9 * k, 3 * k, 3 * k));
        // ticket de abajo
        g.setColor(punto == null ? Color.WHITE : new Color(255, 255, 255, 255));
        g.fill(new RoundRectangle2D.Float(7 * k, 13 * k, 10 * k, 8 * k, 1.5f * k, 1.5f * k));
        g.setColor(color);
        g.draw(new RoundRectangle2D.Float(7 * k, 13 * k, 10 * k, 8 * k, 1.5f * k, 1.5f * k));
        if (punto != null) {
            float r = 4.2f * k;
            g.setColor(Color.WHITE);
            g.fill(new java.awt.geom.Ellipse2D.Float(24 * k - 2 * r - 1.2f * k, 24 * k - 2 * r - 1.2f * k,
                    2 * r + 2.4f * k, 2 * r + 2.4f * k));
            g.setColor(punto);
            g.fill(new java.awt.geom.Ellipse2D.Float(24 * k - 2 * r, 24 * k - 2 * r, 2 * r, 2 * r));
        }
    }

    static void suavizar(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    private interface Pintor {
        void pintar(Graphics2D g, float tamano);
    }

    private record IconoDibujado(int tamano, Pintor pintor) implements Icon {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.translate(x, y);
            suavizar(g2);
            pintor.pintar(g2, tamano);
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return tamano;
        }

        @Override
        public int getIconHeight() {
            return tamano;
        }
    }
}
