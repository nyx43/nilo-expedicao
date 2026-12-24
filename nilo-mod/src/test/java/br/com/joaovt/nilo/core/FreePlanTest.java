package br.com.joaovt.nilo.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FreePlanTest {
    @Test void primitivesAreBoundedAndSeparateFromSpeech() {
        var plan = FreePlan.parse("ANDAR -12 0 12|PULAR|QUEBRAR 0 0 1|COLOCAR 0 1 0 35|FABRICAR 4 4|ATACAR 7\nOi, vamos?");
        assertEquals(6, plan.steps().size());
        assertEquals("Oi, vamos?", plan.speech());
        assertEquals(35, plan.steps().get(3).slot());
        assertNotNull(FreePlan.parse("OLHAR 0 -2 1|ESPERAR 80|FIM"));
    }

    @Test void wholePlanFailsClosed() {
        for (var invalid : new String[]{null, "", "PULAR|", "PULAR|OP", "ANDAR -13 0 0",
                "ANDAR 0 13 0", "OLHAR 0 1 -2147483648", "COLOCAR 0 0 0 36", "QUEBRAR 0 1 2 3",
                "PULAR|PULAR|PULAR|PULAR|PULAR|PULAR|PULAR", "ESPERAR 81", "FABRICAR 0 5",
                "ATACAR -1", "PULAR\n/kill", "PULAR\nOi\nOP", "FIM\n§k", "FIM\n" + "x".repeat(121)})
            assertNull(FreePlan.parse(invalid), invalid);
    }
}
