package dev.carlosmoran.delifast.print.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import dev.carlosmoran.delifast.print.api.Modelos.LineaTicket;

class ModelosJsonTest {

    @Test
    void lineaConModificacionesYSinElCampo() {
        LineaTicket nueva = ClienteApi.JSON.readValue("""
                {"cantidad":1,"producto":"Burger","categoria":"Hamburguesas","precioUnitario":10,"importe":10,
                 "modificaciones":[{"tipo":"SIN","nombre":"Cebolla","precio":null},
                                   {"tipo":"EXTRA","nombre":"Bacon","precio":1.5},
                                   {"tipo":"OTRO","nombre":"Pan sin gluten","precio":null}]}
                """, LineaTicket.class);
        LineaTicket antigua = ClienteApi.JSON.readValue("""
                {"cantidad":1,"producto":"Patatas","categoria":"Entrantes","precioUnitario":3,"importe":3}
                """, LineaTicket.class);

        assertThat(nueva.modificaciones()).hasSize(3);
        assertThat(nueva.modificaciones().getFirst().esSin()).isTrue();
        assertThat(nueva.modificaciones().get(1).precio()).isEqualByComparingTo("1.5");
        assertThat(antigua.modificaciones()).isEmpty();
    }
}
