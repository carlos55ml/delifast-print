package dev.carlosmoran.delifast.print.ui;

import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;

/** Logotipo DeliFast (componente "Logo" de Figma): tres líneas de velocidad + "Deli" en rojo y "Fast" en naranja cursiva. */
final class Logo extends JComponent {

    private static final float BASE = 30.77f;
    private static final float[] ANCHOS = {13.846f, 20f, 10.769f};

    private final float tamano;

    Logo(float tamano) {
        this.tamano = tamano;
        setAlignmentX(0f);
    }

    @Override
    public Dimension getPreferredSize() {
        float e = tamano / BASE;
        Font deli = Tema.logo(tamano, false);
        Font fast = Tema.logo(tamano, true);
        FontMetrics a = getFontMetrics(deli);
        FontMetrics b = getFontMetrics(fast);
        int ancho = Math.round(20 * e + 6.154f * e + a.stringWidth("Deli") + b.stringWidth("Fast")) + 4;
        return new Dimension(ancho, Math.round(tamano * 1.4f));
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        Iconos.suavizar(g2);
        float e = tamano / BASE;
        float alto = getHeight();
        float altoLinea = 3.846f * e;
        float hueco = 3.846f * e;
        float bloque = 3 * altoLinea + 2 * hueco;
        float y = (alto - bloque) / 2f;
        float anchoMax = 20f * e;
        for (float ancho : ANCHOS) {
            float w = ancho * e;
            float x = anchoMax - w;
            g2.setPaint(new GradientPaint(x, 0, Tema.ROJO, x + w, 0, Tema.NARANJA));
            g2.fill(new RoundRectangle2D.Float(x, y, w, altoLinea, 2.308f * e * 2, 2.308f * e * 2));
            y += altoLinea + hueco;
        }
        Font deli = Tema.logo(tamano, false);
        Font fast = Tema.logo(tamano, true);
        FontMetrics fm = g2.getFontMetrics(deli);
        float xTexto = anchoMax + 6.154f * e;
        float base = (alto + fm.getAscent() - fm.getDescent()) / 2f + 1;
        g2.setFont(deli);
        g2.setColor(Tema.ROJO);
        g2.drawString("Deli", xTexto, base);
        g2.setFont(fast);
        g2.setColor(Tema.NARANJA);
        g2.drawString("Fast", xTexto + fm.stringWidth("Deli") - 0.02f * tamano, base);
        g2.dispose();
    }
}
