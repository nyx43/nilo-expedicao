package br.com.joaovt.nilo.core;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static br.com.joaovt.nilo.core.CompanionBrain.Action.*;
import static br.com.joaovt.nilo.core.CompanionBrain.Order.*;
import br.com.joaovt.nilo.core.CompanionBrain.Decision;
import br.com.joaovt.nilo.core.CompanionBrain.Snapshot;

class CompanionBrainTest {
    private final CompanionBrain brain = new CompanionBrain();

    @Test void waitsForExplicitOrderAndStopsImmediately() {
        assertEquals(WAIT, step(8));
        brain.order(FOLLOW);
        assertEquals(WALK, step(8));
        brain.order(STAY);
        assertEquals(WAIT, step(14));
    }

    @Test void keepsDistanceWithoutOscillating() {
        brain.order(FOLLOW);
        assertEquals(WAIT, step(4));
        assertEquals(RUN, step(12));
        assertEquals(WALK, step(3));
        assertEquals(WAIT, step(2));
        assertEquals(WAIT, step(3));
    }

    @Test void returnsWithinInteractionRangeAfterWork() {
        brain.returnToOwner();
        assertEquals(FOLLOW, brain.order());
        assertEquals(WALK, step(3.8));
        assertEquals(WAIT, step(2));
        assertEquals(WAIT, step(3.8));
    }

    @Test void ownerUnavailableStopsMotionButPreservesOrder() {
        brain.order(FOLLOW);
        assertEquals(RUN, step(12));
        for (int i = 0; i < 30; ++i) assertEquals(WAIT, brain.step(false, 144, 0, 0, 0));
        assertEquals(FOLLOW, brain.order());
        assertEquals(RUN, step(12));
    }

    @Test void stopsBlockedRouteOnceEvenIfOwnerMoves() {
        brain.order(FOLLOW);
        for (int i = 0; i < 12; i++) assertEquals(RUN, step(15 + i));
        assertEquals(BLOCKED, step(30));
        assertEquals(STAY, brain.order());
        assertEquals(WAIT, step(30));
        brain.order(FOLLOW);
        assertEquals(RUN, step(30));
    }

    @Test void detourIsProgressEvenIfTargetIsFartherAway() {
        brain.order(FOLLOW);
        for (int i = 0; i < 40; i++) assertEquals(WALK, brain.step(true, 81, i * 0.2, 64, 0));
    }

    @Test void persistsOrdersAndFallsBackToSafePause() {
        assertEquals(FOLLOW, read(FOLLOW.name()));
        assertEquals(STAY, read(STAY.name()));
        assertEquals(STAY, read("desconhecido"));
        assertEquals(STAY, read(null));
    }

    @Test void savesFoodWhenNotNeeded() {
        assertTrue(CompanionBrain.needsMeal(16, 20));
        assertFalse(CompanionBrain.needsMeal(17, 20));
        assertFalse(CompanionBrain.needsMeal(0, 20));
    }

    @Test void exposesExpectedDecisionConstants() {
        assertArrayEquals(
            new Decision[] {
                Decision.SEGUIR,
                Decision.ESPERAR,
                Decision.DEFESA,
                Decision.KIT_MADEIRA,
                Decision.NADA
            },
            Decision.values()
        );
    }

    @Test void acceptsExactUppercaseTokensAndMatchesSnapshotsByValue() {
        Snapshot requested = new Snapshot(
            UUID.fromString(OWNER_ID),
            UUID.fromString(COMPANION_ID),
            new String(OVERWORLD),
            0L,
            true
        );
        Snapshot current = new Snapshot(
            UUID.fromString(OWNER_ID),
            UUID.fromString(COMPANION_ID),
            new String(OVERWORLD),
            0L,
            true
        );
        assertNotSame(requested, current);
        assertNotSame(requested.owner(), current.owner());
        assertNotSame(requested.companion(), current.companion());
        assertNotSame(requested.dimension(), current.dimension());

        assertEquals(Decision.SEGUIR, CompanionBrain.decide("SEGUIR", requested, current, 0L));
        assertEquals(Decision.ESPERAR, CompanionBrain.decide("ESPERAR", requested, current, 1L));
        assertEquals(Decision.DEFESA, CompanionBrain.decide("DEFESA", requested, current, 15_000L));
        assertEquals(Decision.KIT_MADEIRA, CompanionBrain.decide("KIT_MADEIRA", requested, current, 59_999L));
        assertEquals(Decision.NADA, CompanionBrain.decide("NADA", requested, current, 0L));
    }

    @Test void acceptsBoundaryElapsedTimesAndRevisions() {
        Snapshot reqZero = new Snapshot(UUID.fromString(OWNER_ID), UUID.fromString(COMPANION_ID), OVERWORLD, 0L, true);
        Snapshot curZero = new Snapshot(UUID.fromString(OWNER_ID), UUID.fromString(COMPANION_ID), OVERWORLD, 0L, true);
        Snapshot reqMax = new Snapshot(UUID.fromString(OWNER_ID), UUID.fromString(COMPANION_ID), OVERWORLD, Long.MAX_VALUE, true);
        Snapshot curMax = new Snapshot(UUID.fromString(OWNER_ID), UUID.fromString(COMPANION_ID), OVERWORLD, Long.MAX_VALUE, true);

        assertEquals(Decision.SEGUIR, CompanionBrain.decide("SEGUIR", reqZero, curZero, 0L));
        assertEquals(Decision.SEGUIR, CompanionBrain.decide("SEGUIR", reqZero, curZero, 59_999L));
        assertEquals(Decision.KIT_MADEIRA, CompanionBrain.decide("KIT_MADEIRA", reqMax, curMax, 0L));
        assertEquals(Decision.KIT_MADEIRA, CompanionBrain.decide("KIT_MADEIRA", reqMax, curMax, 59_999L));
    }

    @Test void rejectsMalformedNonExactAndDecoratedReplies() {
        Snapshot requested = validSnapshot();
        Snapshot current = validSnapshot();
        String[] invalidReplies = {
            null,
            "",
            " ",
            "   ",
            "\n",
            "\r\n",
            "\t",
            "seguir",
            "Seguir",
            "esperar",
            "defesa",
            "kit_madeira",
            "Kit_Madeira",
            "nada",
            " SEGUIR",
            "SEGUIR ",
            " SEGUIR ",
            "\tSEGUIR",
            "SEGUIR\t",
            "\nSEGUIR",
            "SEGUIR\n",
            "SEGUIR\r",
            "SEGUIR\r\n",
            "\u00A0SEGUIR",
            "SEGUIR\u00A0",
            "\u2003SEGUIR",
            "SEGUIR\u2003",
            "/SEGUIR",
            "/kit_madeira",
            "SEGUIR agora",
            "SEGUIR 1",
            "SEGUIR:1",
            "DECISION:SEGUIR",
            "SEGUIR ESPERAR",
            "ESPERAR\nDEFESA",
            "SEGUIR.",
            "SEGUIR;",
            "\"SEGUIR\"",
            "'SEGUIR'",
            "```SEGUIR```",
            "KIT MADEIRA",
            "KIT-MADEIRA",
            "KIT_MADEIRA extra",
            "ATACAR",
            "DESCONHECIDO"
        };
        for (String reply : invalidReplies) {
            assertEquals(Decision.NADA, CompanionBrain.decide(reply, requested, current, 100L), "reply=" + reply);
        }
    }

    @Test void rejectsNullSnapshots() {
        Snapshot valid = validSnapshot();
        assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", null, valid, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", valid, null, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", null, null, 0L));
    }

    @Test void rejectsNullReferenceFieldsInEitherOrBothSnapshots() {
        UUID owner = UUID.fromString(OWNER_ID);
        UUID companion = UUID.fromString(COMPANION_ID);
        Snapshot valid = validSnapshot();

        Snapshot nullOwner = new Snapshot(null, companion, OVERWORLD, 7L, true);
        Snapshot nullCompanion = new Snapshot(owner, null, OVERWORLD, 7L, true);
        Snapshot nullDimension = new Snapshot(owner, companion, null, 7L, true);

        assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", nullOwner, valid, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", valid, nullOwner, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", nullOwner, nullOwner, 0L));

        assertEquals(Decision.NADA, CompanionBrain.decide("ESPERAR", nullCompanion, valid, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("ESPERAR", valid, nullCompanion, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("ESPERAR", nullCompanion, nullCompanion, 0L));

        assertEquals(Decision.NADA, CompanionBrain.decide("DEFESA", nullDimension, valid, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("DEFESA", valid, nullDimension, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("DEFESA", nullDimension, nullDimension, 0L));
    }

    @Test void rejectsBlankDimensionEvenWhenEqual() {
        UUID owner = UUID.fromString(OWNER_ID);
        UUID companion = UUID.fromString(COMPANION_ID);
        String[] blankDimensions = { "", " ", "   ", "\t\n\r", "\u2003" };
        for (String blank : blankDimensions) {
            Snapshot requested = new Snapshot(owner, companion, new String(blank), 7L, true);
            Snapshot current = new Snapshot(owner, companion, new String(blank), 7L, true);
            assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", requested, current, 0L));
        }
    }

    @Test void rejectsUnavailableSnapshotsEvenWhenEqual() {
        UUID owner = UUID.fromString(OWNER_ID);
        UUID companion = UUID.fromString(COMPANION_ID);
        Snapshot available = new Snapshot(owner, companion, OVERWORLD, 7L, true);
        Snapshot unavailable = new Snapshot(owner, companion, OVERWORLD, 7L, false);

        assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", unavailable, available, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", available, unavailable, 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", unavailable, unavailable, 0L));
    }

    @Test void rejectsAnySingleFieldMismatchBetweenSnapshots() {
        UUID owner = UUID.fromString(OWNER_ID);
        UUID otherOwner = UUID.fromString(OTHER_OWNER_ID);
        UUID companion = UUID.fromString(COMPANION_ID);
        UUID otherCompanion = UUID.fromString(OTHER_COMPANION_ID);
        Snapshot requested = new Snapshot(owner, companion, OVERWORLD, 7L, true);

        assertEquals(Decision.NADA, CompanionBrain.decide(
            "SEGUIR", requested, new Snapshot(otherOwner, companion, OVERWORLD, 7L, true), 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide(
            "SEGUIR", requested, new Snapshot(owner, otherCompanion, OVERWORLD, 7L, true), 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide(
            "SEGUIR", requested, new Snapshot(owner, companion, "minecraft:the_nether", 7L, true), 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide(
            "SEGUIR", requested, new Snapshot(owner, companion, "minecraft:Overworld", 7L, true), 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide(
            "SEGUIR", requested, new Snapshot(owner, companion, OVERWORLD + " ", 7L, true), 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide(
            "SEGUIR", requested, new Snapshot(owner, companion, OVERWORLD, 8L, true), 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide(
            "SEGUIR", requested, new Snapshot(owner, companion, OVERWORLD, 6L, true), 0L));
        assertEquals(Decision.NADA, CompanionBrain.decide(
            "SEGUIR", requested, new Snapshot(owner, companion, OVERWORLD, 7L, false), 0L));
    }

    @Test void rejectsElapsedMillisOutsideValidRange() {
        Snapshot requested = validSnapshot();
        Snapshot current = validSnapshot();
        long[] invalidElapsed = { Long.MIN_VALUE, -60_000L, -1L, 60_000L, 60_001L, Long.MAX_VALUE };
        for (long elapsed : invalidElapsed) {
            assertEquals(Decision.NADA, CompanionBrain.decide("SEGUIR", requested, current, elapsed),
                "elapsedMillis=" + elapsed);
        }
    }

    private static final String OWNER_ID = "11111111-1111-1111-1111-111111111111";
    private static final String OTHER_OWNER_ID = "33333333-3333-3333-3333-333333333333";
    private static final String COMPANION_ID = "22222222-2222-2222-2222-222222222222";
    private static final String OTHER_COMPANION_ID = "44444444-4444-4444-4444-444444444444";
    private static final String OVERWORLD = "minecraft:overworld";

    private static Snapshot validSnapshot() {
        return new Snapshot(UUID.fromString(OWNER_ID), UUID.fromString(COMPANION_ID), OVERWORLD, 7L, true);
    }

    private CompanionBrain.Action step(double distance) {
        return brain.step(true, distance * distance, 0, 64, 0);
    }
}
