package br.com.joaovt.nilo.world;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.SwordItem;
import org.slf4j.Logger;

/** Histórico local ao companheiro. Só exporta dados do jogo, sem texto de chat ou nomes de jogadores. */
public final class MissionTrace {
    private static final Logger LOG = LogUtils.getLogger();
    static final int WINDOW = 1200;
    static final int MAX_EVENTS = 96;
    static final int MAX_MILESTONES = 32;
    static final int MAX_LINE_CHARS = 512;
    static final int MAX_SHORT_SUMMARY_CHARS = 320;
    static final int MAX_DEATH_SNAPSHOTS = 32;
    static final int DETAILED_DURATION_TICKS = 1200;
    private static final int DEDUP_WINDOW_TICKS = 80;
    private static final int MANUAL_DUMP_COOLDOWN = 100;
    private static final Set<String> NON_DEDUP_TYPES = Set.of(
            "quebra", "construcao", "iluminacao", "coleta", "dano", "morte",
            "alvo_rejeitado", "defesa_selecao", "inventario", "marco",
            "inicio", "retomada", "resultado", "interrupcao", "retomada_cadeia",
            "troca", "progresso_recuperado"
    );

    private record Event(long firstTick, long lastTick, int activeTick, int sequence, int attemptId,
                         String type, String dedupKey, String detail, String stateKey,
                         int repeats, boolean truncated) {
        String format() {
            String op = attemptId > 0 ? " op=" + attemptId : "";
            String suffix = repeats > 1 ? " rep=" + repeats + " span=" + firstTick + ".." + lastTick : "";
            String trunc = truncated ? " [trunc]" : "";
            String prefix = "t=" + lastTick + " at=" + activeTick + " seq=" + sequence + " tipo=" + type + op + " ";
            String tail = " " + stateKey + suffix + trunc;
            int maxDetail = Math.max(24, MAX_LINE_CHARS - prefix.length() - tail.length());
            String line = prefix + truncate(detail, maxDetail) + tail;
            return truncate(line, MAX_LINE_CHARS);
        }
    }

    private record Milestone(long tick, int activeTick, int sequence, String category, String detail) {
        String format() {
            String line = "t=" + tick + " at=" + activeTick + " seq=" + sequence
                    + " marco=" + category + " " + detail;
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
                         int evictions, int deduplicated, int truncated, int milestoneEvictions,
                         String inventoryAtDeath, List<String> milestones, List<String> events) {}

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
    private final ArrayDeque<Milestone> milestones = new ArrayDeque<>();
    private final long[] durations = new long[WINDOW];
    private long samples;
    private long lastDump = Long.MIN_VALUE;
    private long detailedUntil = Long.MIN_VALUE;
    private int evictions;
    private int milestoneEvictions;
    private int deduplicated;
    private int truncatedCount;
    private int sequence;
    private int activeTick;
    private int nextAttemptId = 1;
    private String lastMission = "-";

    void start(NiloEntity nilo, String task, int age) {
        beginMission(task, age);
        String kind = age == 0 ? "inicio" : "retomada";
        event(nilo, kind, task + " ativo=" + age, "-");
        recordMilestone(nilo.level().getGameTime(), age, kind, task + " ativo=" + age);
    }

    void beginMission(String task, int age) {
        lastMission = task == null || task.isEmpty() ? "-" : task;
        activeTick = Math.max(0, age);
        if (age == 0 || sequence == 0) {
            sequence++;
            samples = 0;
            evictions = 0;
            milestoneEvictions = 0;
            deduplicated = 0;
            truncatedCount = 0;
            nextAttemptId = 1;
            events.clear();
            milestones.clear();
        }
    }

    void setActiveTick(int age) {
        this.activeTick = Math.max(0, age);
    }

    int activeTick() {
        return activeTick;
    }

    int nextAttemptId() {
        return nextAttemptId++;
    }

    void measure(long nanos) {
        durations[(int) (samples++ % WINDOW)] = nanos;
    }

    void enableDetailed(long nowTick) {
        detailedUntil = nowTick + DETAILED_DURATION_TICKS;
    }

    void disableDetailed() {
        detailedUntil = Long.MIN_VALUE;
    }

    boolean isDetailed(long nowTick) {
        return detailedUntil != Long.MIN_VALUE && nowTick < detailedUntil;
    }

    long detailedRemaining(long nowTick) {
        return isDetailed(nowTick) ? detailedUntil - nowTick : 0L;
    }

    int sequence() {
        return sequence;
    }

    int evictions() {
        return evictions;
    }

    int milestoneEvictions() {
        return milestoneEvictions;
    }

    int deduplicated() {
        return deduplicated;
    }

    int truncatedCount() {
        return truncatedCount;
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
        damage(nilo, source, before, 0.0F, false);
    }

    void damage(NiloEntity nilo, DamageSource source, float before, float amount, boolean lethal) {
        var attacker = source.getEntity();
        String origin = attacker == null ? "-" : BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()).toString();
        event(nilo, "dano", "dano=" + source.getMsgId() + " origem=" + origin
                + " qtd=" + formatFloat(amount)
                + " vidaAntes=" + formatFloat(before)
                + " letal=" + (lethal ? "sim" : "nao"), origin);
    }

    void event(NiloEntity nilo, String detail) {
        event(nilo, classify(detail), detail, "-");
    }

    void event(NiloEntity nilo, String type, String detail, String threat) {
        event(nilo, type, 0, detail, threat);
    }

    void event(NiloEntity nilo, String type, int attemptId, String detail, String threat) {
        recordEvent(nilo.level().getGameTime(), activeTick, attemptId, type, detail, capture(nilo, threat));
    }

    void recordEvent(long tick, String type, String detail, Snapshot state) {
        recordEvent(tick, activeTick, 0, type, detail, state);
    }

    void recordEvent(long tick, int active, int attemptId, String type, String detail, Snapshot state) {
        expire(tick);
        String safeType = (type == null || type.isEmpty()) ? "evento" : type;
        String stateKey = state.stateKey();
        String rawDetail = detail == null ? "-" : detail;
        int opLen = attemptId > 0 ? 5 + String.valueOf(attemptId).length() : 0;
        int overhead = 28 + String.valueOf(tick).length() + String.valueOf(active).length()
                + String.valueOf(sequence).length() + safeType.length() + opLen + stateKey.length();
        int maxDetail = Math.max(24, MAX_LINE_CHARS - overhead);
        boolean wasTruncated = rawDetail.length() > maxDetail;
        String safeDetail = wasTruncated ? truncate(rawDetail, maxDetail) : rawDetail;
        if (wasTruncated) truncatedCount++;

        String dedupDetail = wasTruncated ? rawDetail.length() + "#" + rawDetail.hashCode() + ":" + safeDetail : safeDetail;
        String dedupKey = safeType + "|" + attemptId + "|" + dedupDetail + "|" + stateKey;
        boolean allowDedup = !NON_DEDUP_TYPES.contains(safeType);
        if (allowDedup && !events.isEmpty()) {
            Event last = events.getLast();
            if (last.dedupKey().equals(dedupKey) && tick - last.lastTick() <= DEDUP_WINDOW_TICKS) {
                events.removeLast();
                deduplicated++;
                events.addLast(new Event(last.firstTick(), tick, active, sequence, attemptId,
                        safeType, dedupKey, safeDetail, stateKey,
                        last.repeats() + 1, last.truncated() || wasTruncated));
                return;
            }
        }
        if (events.size() == MAX_EVENTS) {
            events.removeFirst();
            evictions++;
        }
        events.addLast(new Event(tick, tick, active, sequence, attemptId,
                safeType, dedupKey, safeDetail, stateKey, 1, wasTruncated));
    }

    void recordMilestone(long tick, int active, String category, String detail) {
        String safeCat = (category == null || category.isEmpty()) ? "marco" : category;
        String raw = detail == null ? "-" : detail;
        if (raw.length() > MAX_LINE_CHARS - 48) {
            raw = truncate(raw, MAX_LINE_CHARS - 48);
            truncatedCount++;
        }
        if (milestones.size() == MAX_MILESTONES) {
            milestones.removeFirst();
            milestoneEvictions++;
        }
        milestones.addLast(new Milestone(tick, Math.max(0, active), sequence, safeCat, raw));
    }

    List<String> milestones() {
        return milestones.stream().map(Milestone::format).toList();
    }

    static String toolsSummary(NiloEntity nilo) {
        var engineInv = nilo.getLivingInventory();
        StringBuilder tools = new StringBuilder();
        for (ItemStack stack : engineInv.main) {
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof PickaxeItem || stack.getItem() instanceof AxeItem
                    || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES)) {
                if (tools.length() > 0) tools.append(',');
                tools.append(shortItemId(stack));
                if (stack.isDamageableItem()) tools.append(':').append(stack.getDamageValue());
            }
        }
        return "ferramentas=[" + tools + "]";
    }

    static String inventorySummary(NiloEntity nilo, boolean fromEngineBag) {
        var engineInv = nilo.getLivingInventory();
        var bag = nilo.backpack();
        int size = fromEngineBag ? engineInv.main.size() : bag.getContainerSize();
        int coal = 0, charcoal = 0, sticks = 0, torches = 0;
        int rawIron = 0, iron = 0, diamonds = 0, lapis = 0, food = 0, empty = 0;
        boolean hasShield = engineInv.offHand.stream().anyMatch(s -> s.is(Items.SHIELD));
        StringBuilder tools = new StringBuilder();
        String weapon = "-";
        for (int i = 0; i < size; i++) {
            ItemStack stack = fromEngineBag ? engineInv.main.get(i) : bag.getItem(i);
            if (stack.isEmpty()) {
                empty++;
                continue;
            }
            if (stack.is(Items.COAL)) coal += stack.getCount();
            else if (stack.is(Items.CHARCOAL)) charcoal += stack.getCount();
            else if (stack.is(Items.STICK)) sticks += stack.getCount();
            else if (stack.is(Items.TORCH)) torches += stack.getCount();
            else if (stack.is(Items.RAW_IRON)) rawIron += stack.getCount();
            else if (stack.is(Items.IRON_INGOT)) iron += stack.getCount();
            else if (stack.is(Items.DIAMOND)) diamonds += stack.getCount();
            else if (stack.is(Items.LAPIS_LAZULI)) lapis += stack.getCount();
            else if (stack.is(Items.SHIELD)) hasShield = true;

            if (isEdibleFood(stack)) food += stack.getCount();
            if (stack.getItem() instanceof PickaxeItem || stack.getItem() instanceof AxeItem
                    || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES)) {
                if (tools.length() > 0) tools.append(',');
                tools.append(shortItemId(stack));
                if (stack.isDamageableItem()) tools.append(':').append(stack.getDamageValue());
            }
            if (stack.getItem() instanceof SwordItem && "-".equals(weapon)) {
                weapon = shortItemId(stack) + (stack.isDamageableItem() ? ":" + stack.getDamageValue() : "");
            }
        }
        String mao = shortItemId(nilo.getMainHandItem());
        if (nilo.getMainHandItem().isDamageableItem()) mao += ":" + nilo.getMainHandItem().getDamageValue();
        String armor = shortItemId(nilo.getItemBySlot(EquipmentSlot.HEAD))
                + "/" + shortItemId(nilo.getItemBySlot(EquipmentSlot.CHEST))
                + "/" + shortItemId(nilo.getItemBySlot(EquipmentSlot.LEGS))
                + "/" + shortItemId(nilo.getItemBySlot(EquipmentSlot.FEET));
        return "fonte=" + (fromEngineBag ? "motor" : "mochila")
                + " mao=" + mao
                + " ferramentas=[" + tools + "]"
                + " arma=" + weapon
                + " escudo=" + (hasShield ? "sim" : "nao")
                + " armadura=" + armor
                + " comida=" + food
                + " carvao=" + coal
                + " carvao_veg=" + charcoal
                + " gravetos=" + sticks
                + " tochas=" + torches
                + " ferro_bruto=" + rawIron
                + " ferro=" + iron
                + " diam=" + diamonds
                + " lapis=" + lapis
                + " xp_nv=" + nilo.experienceLevel()
                + " livres=" + empty;
    }

    private static String shortItemId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "-";
        String key = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key;
    }

    private static boolean isEdibleFood(ItemStack stack) {
        return stack.has(DataComponents.FOOD) && !stack.is(Items.ROTTEN_FLESH)
                && !stack.is(Items.SPIDER_EYE) && !stack.is(Items.PUFFERFISH)
                && !stack.is(Items.POISONOUS_POTATO);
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
            if (isEdibleFood(stack)) edibleFood += stack.getCount();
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
        if (detail.startsWith("início") || detail.startsWith("inicio")) return "inicio";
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
        while (!events.isEmpty() && tick - events.getFirst().lastTick() >= WINDOW) events.removeFirst();
    }

    String lastObservation(long tick) {
        var e = events.peekLast();
        if (e == null || e.sequence() != sequence || tick - e.lastTick() >= WINDOW) return null;
        return "Último evento t=" + e.lastTick() + " • " + e.type() + " • " + truncate(e.detail(), 140);
    }

    List<String> recent(long tick) {
        expire(tick);
        return events.stream().map(Event::format).toList();
    }

    String shortSummary(long tick) {
        expire(tick);
        String last = events.isEmpty() ? "sem_eventos" : events.getLast().format();
        String summary = "missao=" + lastMission + " seq=" + sequence + " ev=" + events.size()
                + " desc=" + evictions + " dedup=" + deduplicated
                + " trunc=" + truncatedCount + " marcos=" + milestones.size()
                + " " + timing() + " ultimo=" + last;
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
        var milestoneLines = milestones();
        String inv = inventorySummary(nilo, nilo.engineStatus() != null);
        LOG.info("Nilo diagnóstico entidade={} missão={}({}) t={} motivo={} descartados={} dedup={} truncados={} marcos={}(desc={}) detalhado={} {}\ninv: {}\nmarcos:\n{}\neventos:\n{}",
                nilo.getId(), sequence, lastMission, tick, cause, evictions, deduplicated, truncatedCount,
                milestoneLines.size(), milestoneEvictions, isDetailed(tick) ? "sim" : "nao", timing(),
                inv, String.join("\n", milestoneLines), String.join("\n", lines));
        return true;
    }

    void recordDeath(UUID owner, int entityId, UUID entityUuid, long tick, String cause, String inventoryAtDeath) {
        if (owner == null) return;
        DeathSnapshot snapshot = new DeathSnapshot(
                entityId, entityUuid, sequence, tick, cause == null ? "morte" : cause,
                timing(), evictions, deduplicated, truncatedCount, milestoneEvictions,
                inventoryAtDeath == null ? "-" : inventoryAtDeath,
                List.copyOf(milestones()), List.copyOf(recent(tick)));
        synchronized (DEATH_SNAPSHOTS) {
            DEATH_SNAPSHOTS.put(owner, snapshot);
            DEATH_DUMP_COOLDOWN.remove(owner);
        }
    }

    void recordDeath(UUID owner, int entityId, UUID entityUuid, long tick, String cause) {
        recordDeath(owner, entityId, entityUuid, tick, cause, "-");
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
        LOG.info("Nilo diagnóstico pós-morte entidade={} missão={} morteTick={} consultaTick={} causa={} descartados={} dedup={} truncados={} marcos={}(desc={}) {}\ninventarioFinal: {}\nmarcos:\n{}\neventos:\n{}",
                snapshot.entityId(), snapshot.mission(), snapshot.tick(), tick, snapshot.cause(),
                snapshot.evictions(), snapshot.deduplicated(), snapshot.truncated(),
                snapshot.milestones().size(), snapshot.milestoneEvictions(), snapshot.timing(),
                snapshot.inventoryAtDeath(), String.join("\n", snapshot.milestones()),
                String.join("\n", snapshot.events()));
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
        if (maxChars <= 3) return text.length() <= maxChars ? text : text.substring(0, Math.max(0, maxChars));
        return text.length() <= maxChars ? text : text.substring(0, maxChars - 3) + "...";
    }
}
