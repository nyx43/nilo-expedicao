package br.com.joaovt.nilo.world;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;

/** Histórico local ao companheiro. Só exporta dados do jogo, sem texto de chat ou nomes de jogadores. */
public final class MissionTrace {
    private static final Logger LOG = LogUtils.getLogger();
    static final int WINDOW = 1200;
    static final int MAX_EVENTS = 96;
    static final int MAX_LINE_CHARS = 420;
    static final int MAX_SHORT_SUMMARY_CHARS = 320;
    static final int MAX_DEATH_SNAPSHOTS = 32;
    private static final int DEDUP_WINDOW_TICKS = 80;
    private static final int MANUAL_DUMP_COOLDOWN = 100;

    private record Event(long tick, int sequence, String type, String dedupKey, String detail, String stateKey, int repeats) {
        String format() {
            String suffix = repeats > 1 ? " rep=" + repeats : "";
            String prefix = "t=" + tick + " seq=" + sequence + " tipo=" + type + " ";
            String tail = " " + stateKey + suffix;
            int maxDetail = Math.max(24, MAX_LINE_CHARS - prefix.length() - tail.length());
            String line = prefix + truncate(detail, maxDetail) + tail;
            return truncate(line, MAX_LINE_CHARS);
        }
    }

    record Snapshot(String pos, float health, int food, int armor, String chest, String mainHand,
                    int diamonds, int torches, int coal, int edibleFood, int emptySlots,
                    String effects, String threat) {
        String stateKey() {
            return "pos=" + pos
                    + " vida=" + formatFloat(health)
                    + " fome=" + food
                    + " armadura=" + armor
                    + " peito=" + chest
                    + " mao=" + mainHand
                    + " diamantes=" + diamonds
                    + " tochas=" + torches
                    + " carvao=" + coal
                    + " comida=" + edibleFood
                    + " livres=" + emptySlots
                    + " efeitos=" + effects
                    + " ameaca=" + threat;
        }
    }

    /** Registro imutável pós-morte (sem referências a entidades, níveis ou controladores). */
    record DeathSnapshot(int entityId, UUID entityUuid, int mission, long tick, String cause, String timing,
                         int evictions, int deduplicated, List<String> events) {}

    private static final Map<UUID, DeathSnapshot> DEATH_SNAPSHOTS = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, DeathSnapshot> eldest) {
            return size() > MAX_DEATH_SNAPSHOTS;
        }
    };
    private static final Map<UUID, Long> DEATH_DUMP_COOLDOWN = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Long> eldest) {
            return size() > MAX_DEATH_SNAPSHOTS;
        }
    };

    private final ArrayDeque<Event> events = new ArrayDeque<>();
    private final long[] durations = new long[WINDOW];
    private long samples;
    private long lastDump = Long.MIN_VALUE;
    private int evictions;
    private int deduplicated;
    private int sequence;
    private String lastMission = "-";

    void start(NiloEntity nilo, String task, int age) {
        beginMission(task, age);
        event(nilo, age == 0 ? "inicio" : "retomada", task + " ativo=" + age, "-");
    }

    void beginMission(String task, int age) {
        lastMission = task == null || task.isEmpty() ? "-" : task;
        if (age == 0 || sequence == 0) {
            sequence++;
            samples = 0;
            evictions = 0;
            deduplicated = 0;
            events.clear();
        }
    }

    void measure(long nanos) {
        durations[(int) (samples++ % WINDOW)] = nanos;
    }

    int sequence() {
        return sequence;
    }

    int evictions() {
        return evictions;
    }

    int deduplicated() {
        return deduplicated;
    }

    long sampleCount() {
        return Math.min(samples, WINDOW);
    }

    String timing() {
        int count = (int) Math.min(samples, WINDOW);
        if (count == 0) return "sem amostras";
        long[] times = Arrays.copyOf(durations, count);
        Arrays.sort(times);
        double p50 = times[(count - 1) / 2] / 1e6;
        double p95 = times[(count * 95 - 1) / 100] / 1e6;
        double max = times[count - 1] / 1e6;
        if (count >= 100) {
            double p99 = times[(count * 99 - 1) / 100] / 1e6;
            return String.format(Locale.ROOT, "motor n=%d p50=%.3fms p95=%.3fms p99=%.3fms máx=%.3fms",
                    count, p50, p95, p99, max);
        }
        return String.format(Locale.ROOT, "motor n=%d p50=%.3fms p95=%.3fms máx=%.3fms",
                count, p50, p95, max);
    }

    void damage(NiloEntity nilo, DamageSource source, float before) {
        var attacker = source.getEntity();
        String origin = attacker == null ? "-" : BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()).toString();
        event(nilo, "dano", "dano=" + source.getMsgId() + " origem=" + origin
                + " vidaAntes=" + formatFloat(before), origin);
    }

    void event(NiloEntity nilo, String detail) {
        event(nilo, classify(detail), detail, "-");
    }

    void event(NiloEntity nilo, String type, String detail, String threat) {
        recordEvent(nilo.level().getGameTime(), type, detail, capture(nilo, threat));
    }

    void recordEvent(long tick, String type, String detail, Snapshot state) {
        expire(tick);
        String safeType = (type == null || type.isEmpty()) ? "evento" : type;
        String stateKey = state.stateKey();
        String safeDetail = truncate(detail == null ? "-" : detail,
                Math.max(24, MAX_LINE_CHARS - 32 - stateKey.length()));
        String dedupKey = safeType + "|" + safeDetail + "|" + stateKey;
        if (!events.isEmpty()) {
            Event last = events.getLast();
            if (last.dedupKey().equals(dedupKey) && tick - last.tick() <= DEDUP_WINDOW_TICKS) {
                events.removeLast();
                deduplicated++;
                events.addLast(new Event(tick, sequence, safeType, dedupKey, safeDetail, stateKey, last.repeats() + 1));
                return;
            }
        }
        if (events.size() == MAX_EVENTS) {
            events.removeFirst();
            evictions++;
        }
        events.addLast(new Event(tick, sequence, safeType, dedupKey, safeDetail, stateKey, 1));
    }

    private static Snapshot capture(NiloEntity nilo, String threat) {
        var inventory = nilo.getLivingInventory();
        int diamonds = 0;
        int torches = 0;
        int coal = 0;
        int edibleFood = 0;
        int emptySlots = 0;
        for (var stack : inventory.main) {
            if (stack.isEmpty()) {
                emptySlots++;
                continue;
            }
            if (stack.is(Items.DIAMOND)) diamonds += stack.getCount();
            else if (stack.is(Items.TORCH)) torches += stack.getCount();
            else if (stack.is(Items.COAL)) coal += stack.getCount();
            if (stack.has(DataComponents.FOOD) && !stack.is(Items.ROTTEN_FLESH)
                    && !stack.is(Items.SPIDER_EYE) && !stack.is(Items.PUFFERFISH)
                    && !stack.is(Items.POISONOUS_POTATO)) {
                edibleFood += stack.getCount();
            }
        }
        String effects = formatEffects(nilo);
        String chest = BuiltInRegistries.ITEM.getKey(nilo.getItemBySlot(EquipmentSlot.CHEST).getItem()).toString();
        String mainHand = BuiltInRegistries.ITEM.getKey(nilo.getMainHandItem().getItem()).toString();
        String safeThreat = (threat == null || threat.isEmpty()) ? "-" : threat;
        return new Snapshot(
                nilo.blockPosition().toShortString(),
                nilo.getHealth(),
                nilo.getHungerManager().getFoodLevel(),
                nilo.getArmorValue(),
                chest,
                mainHand,
                diamonds,
                torches,
                coal,
                edibleFood,
                emptySlots,
                effects,
                safeThreat);
    }

    private static String formatEffects(NiloEntity nilo) {
        var active = nilo.getActiveEffects();
        if (active.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        int count = 0;
        for (var effect : active) {
            if (count > 0) sb.append(',');
            sb.append(effect.getDescriptionId()).append('/')
                    .append(effect.getAmplifier() + 1).append('/')
                    .append(effect.getDuration());
            if (++count >= 6) break;
        }
        return sb.append(']').toString();
    }

    private static String formatFloat(float value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String classify(String detail) {
        if (detail == null) return "evento";
        if (detail.startsWith("início")) return "inicio";
        if (detail.startsWith("retomada")) return "retomada";
        if (detail.startsWith("pausa")) return "pausa";
        if (detail.startsWith("morte=")) return "morte";
        if (detail.startsWith("resultado=")) return "resultado";
        if (detail.startsWith("consulta")) return "consulta";
        if (detail.startsWith("kit ")) return "progresso";
        if (detail.startsWith("dano=")) return "dano";
        return "estado";
    }

    private void expire(long tick) {
        while (!events.isEmpty() && tick - events.getFirst().tick() >= WINDOW) events.removeFirst();
    }

    List<String> recent(long tick) {
        expire(tick);
        return events.stream().map(Event::format).toList();
    }

    String shortSummary(long tick) {
        expire(tick);
        String last = events.isEmpty() ? "sem_eventos" : events.getLast().format();
        String summary = "missao=" + lastMission + " seq=" + sequence + " ev=" + events.size()
                + " desc=" + evictions + " dedup=" + deduplicated + " " + timing() + " ultimo=" + last;
        return truncate(summary, MAX_SHORT_SUMMARY_CHARS);
    }

    boolean canManualDump(long tick) {
        return lastDump == Long.MIN_VALUE || tick - lastDump >= MANUAL_DUMP_COOLDOWN;
    }

    boolean dump(NiloEntity nilo, String cause) {
        long tick = nilo.level().getGameTime();
        boolean throttled = "pedido".equals(cause) || "falha-teste".equals(cause);
        if (throttled && !canManualDump(tick)) return false;
        lastDump = tick;
        var lines = recent(tick);
        LOG.info("Nilo diagnóstico entidade={} missão={}({}) t={} motivo={} descartados={} dedup={} {}\n{}",
                nilo.getId(), sequence, lastMission, tick, cause, evictions, deduplicated, timing(),
                String.join("\n", lines));
        return true;
    }

    void recordDeath(UUID owner, int entityId, UUID entityUuid, long tick, String cause) {
        if (owner == null) return;
        DeathSnapshot snapshot = new DeathSnapshot(
                entityId, entityUuid, sequence, tick, cause == null ? "morte" : cause,
                timing(), evictions, deduplicated, List.copyOf(recent(tick)));
        synchronized (DEATH_SNAPSHOTS) {
            DEATH_SNAPSHOTS.put(owner, snapshot);
            DEATH_DUMP_COOLDOWN.remove(owner);
        }
    }

    static DeathSnapshot lastDeath(UUID owner) {
        if (owner == null) return null;
        synchronized (DEATH_SNAPSHOTS) {
            return DEATH_SNAPSHOTS.get(owner);
        }
    }

    static boolean dumpDeath(UUID owner, long tick, DeathSnapshot snapshot) {
        if (owner == null || snapshot == null) return false;
        synchronized (DEATH_SNAPSHOTS) {
            Long prev = DEATH_DUMP_COOLDOWN.get(owner);
            if (prev != null && tick - prev < MANUAL_DUMP_COOLDOWN) return false;
            DEATH_DUMP_COOLDOWN.put(owner, tick);
        }
        LOG.info("Nilo diagnóstico pós-morte entidade={} missão={} morteTick={} consultaTick={} causa={} descartados={} dedup={} {}\n{}",
                snapshot.entityId(), snapshot.mission(), snapshot.tick(), tick, snapshot.cause(),
                snapshot.evictions(), snapshot.deduplicated(), snapshot.timing(), String.join("\n", snapshot.events()));
        return true;
    }

    static int deathSnapshotCount() {
        synchronized (DEATH_SNAPSHOTS) {
            return DEATH_SNAPSHOTS.size();
        }
    }

    static void clearDeathSnapshot(UUID owner) {
        if (owner == null) return;
        synchronized (DEATH_SNAPSHOTS) {
            DEATH_SNAPSHOTS.remove(owner);
            DEATH_DUMP_COOLDOWN.remove(owner);
        }
    }

    public static void clearDeathSnapshots() {
        synchronized (DEATH_SNAPSHOTS) {
            DEATH_SNAPSHOTS.clear();
            DEATH_DUMP_COOLDOWN.clear();
        }
    }

    static String truncate(String text, int maxChars) {
        if (text == null) return "";
        return text.length() <= maxChars ? text : text.substring(0, maxChars - 3) + "...";
    }
}
