package br.com.joaovt.nilo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.joaovt.nilo.core.SearchRing.Offset;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchRingTest {
    private static Offset o(int x, int z) {
        return new Offset(x, z);
    }

    @Test
    void centroRetornaApenasSetorCentral() {
        assertEquals(List.of(o(0, 0)), SearchRing.offsets(0, 1));
    }

    @Test
    void bordaAssimetricaUsaPrimeiroBlocoDeCadaSetor() {
        // +1 comeca em 8; -1 comeca em -9. Raio 8 alcanca o lado positivo, nao o negativo.
        assertEquals(List.of(o(1, 0), o(0, 1)), SearchRing.offsets(1, 8));
        assertEquals(List.of(o(0, -1), o(1, 0), o(0, 1), o(-1, 0)), SearchRing.offsets(1, 9));
    }

    @Test
    void ordemHorariaSemDuplicarCantos() {
        assertEquals(List.of(
                o(-2, -2), o(-1, -2), o(0, -2), o(1, -2), o(2, -2),
                o(2, -1), o(2, 0), o(2, 1), o(2, 2),
                o(1, 2), o(0, 2), o(-1, 2), o(-2, 2),
                o(-2, 1), o(-2, 0), o(-2, -1)), SearchRing.offsets(2, 100));
        assertEquals(List.of(o(2, 0), o(0, 2)), SearchRing.offsets(2, 24));
    }

    @Test
    void listaRetornadaEhImutavel() {
        List<Offset> setores = SearchRing.offsets(1, 9);
        assertThrows(UnsupportedOperationException.class, () -> setores.add(o(0, 0)));
        assertThrows(UnsupportedOperationException.class, setores::clear);
        List<Offset> vazia = SearchRing.offsets(64, 1000);
        assertTrue(vazia.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> vazia.add(o(0, 0)));
    }

    @Test
    void limiteDeRaio1000() {
        assertEquals(List.of(o(63, 0), o(0, 63)), SearchRing.offsets(63, 1000));
        assertTrue(SearchRing.offsets(63, 999).isEmpty());
        assertTrue(SearchRing.offsets(64, 1000).isEmpty());
    }

    @Test
    void parametrosInvalidosLancamIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> SearchRing.offsets(-1, 10));
        assertThrows(IllegalArgumentException.class, () -> SearchRing.offsets(65, 10));
        assertThrows(IllegalArgumentException.class, () -> SearchRing.offsets(0, 0));
        assertThrows(IllegalArgumentException.class, () -> SearchRing.offsets(0, 1001));
    }
}
