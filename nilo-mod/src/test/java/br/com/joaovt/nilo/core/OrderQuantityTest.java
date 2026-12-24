package br.com.joaovt.nilo.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderQuantityTest {
    @Test
    void acceptsDecimalLimits() {
        assertAll(
                () -> assertEquals(1, OrderQuantity.parse("1")),
                () -> assertEquals(63, OrderQuantity.parse("63")),
                () -> assertEquals(64, OrderQuantity.parse("64")),
                () -> assertEquals(639, OrderQuantity.parse("639")),
                () -> assertEquals(640, OrderQuantity.parse(String.valueOf(WoodOrder.MAX_LOGS)))
        );
    }

    @Test
    void acceptsExamplesWithExternalSpacesAndCase() {
        assertAll(
                () -> assertEquals(42, OrderQuantity.parse("  42\t")),
                () -> assertEquals(128, OrderQuantity.parse("2p")),
                () -> assertEquals(128, OrderQuantity.parse(" 2P ")),
                () -> assertEquals(137, OrderQuantity.parse("2P+9")),
                () -> assertEquals(137, OrderQuantity.parse("2p + 9")),
                () -> assertEquals(640, OrderQuantity.parse("10p")),
                () -> assertEquals(64, OrderQuantity.parse("1 pack")),
                () -> assertEquals(128, OrderQuantity.parse("  2 PACKS  ")),
                () -> assertEquals(640, OrderQuantity.parse("10 packs"))
        );
    }

    @Test
    void acceptsStackAndRemainderLimits() {
        assertAll(
                () -> assertEquals(64, OrderQuantity.parse("1p+0")),
                () -> assertEquals(127, OrderQuantity.parse("1p+63")),
                () -> assertEquals(639, OrderQuantity.parse("9p+63")),
                () -> assertEquals(640, OrderQuantity.parse("10p+0")),
                () -> assertEquals(577, OrderQuantity.parse("9p+1"))
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", " ", "0", "00", "-1", "+1", "-64", "1.0", "1,0", "1_0", "1e2",
            "641", "999999999999999999999999999999", "2147483648",
            "p", "p+1", "0p", "11p", "0p+1", "11p+0", "1p+64", "1p+999999999999999999999",
            "10p+1", "10p+63", "1p+", "1p++1", "1p+ 1 + 1", "2p-1", "2p + -1",
            "2 p", "2 p + 9", "2p 9", "1p64", "1p +", "2pack", "1packs", "0 packs",
            "11 packs", "1 pack + 1", "2 pack", "1 packs", "1 pack s", "pack", "packs",
            "2 pack 1", "2p+1 extra", "١٢", "１２", "2p+١"
    })
    void rejectsInvalidInput(String text) {
        assertThrows(IllegalArgumentException.class, () -> OrderQuantity.parse(text));
    }

    @Test
    void rejectsNull() {
        assertThrows(IllegalArgumentException.class, () -> OrderQuantity.parse(null));
    }
}
