package br.com.joaovt.nilo.fabric;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

import br.com.joaovt.nilo.core.WorkSettings;
import br.com.joaovt.nilo.core.AiSettings;
import br.com.joaovt.nilo.world.NiloSkin;
import com.mojang.logging.LogUtils;
import net.fabricmc.loader.api.FabricLoader;

public record NiloConfig(NiloSkin initialSkin, boolean autoJoin, WorkSettings work, AiSettings ai) {
    public NiloConfig(NiloSkin skin, boolean autoJoin, WorkSettings work) {
        this(skin, autoJoin, work, AiSettings.OFF);
    }

    static final NiloConfig DEFAULT = new NiloConfig(NiloSkin.ORIGINAL, false,
            new WorkSettings(WorkSettings.DEFAULT.radius(), false, WorkSettings.DEFAULT.autoDeposit()));

    public NiloConfig(NiloSkin initialSkin, boolean autoJoin) {
        this(initialSkin, autoJoin, WorkSettings.DEFAULT);
    }

    static NiloConfig load() {
        return read(FabricLoader.getInstance().getConfigDir().resolve("nilo.properties"));
    }

    static NiloConfig read(Path file) {
        try {
            if (Files.notExists(file)) {
                Files.createDirectories(file.toAbsolutePath().getParent());
                Files.writeString(file, """
                        # Skin de novos companheiros. As escolhas existentes continuam salvas.
                        # nilo, explorer, explorer_slim, yuta, doubt, spider, ruby, in_the_end, femme_soule
                        defaultSkin=nilo
                        # Entrar automaticamente com o companheiro (use autoJoin=false para desligar).
                        autoJoin=true
                        # Raio máximo em blocos para trabalho de madeira (16 a 1000).
                        woodRadius=1000
                        # Carregar chunks remotos durante o trabalho (use false para desligar).
                        loadWorkChunks=true
                        # Depositar automaticamente apenas em baús autorizados (use false para desligar).
                        autoDeposit=true
                        # IA opcional. No servidor dedicado, indique também o UUID do jogador autorizado.
                        aiEnabled=false
                        aiModel=gemini-helium-low
                        aiPlayer=
                        """, StandardOpenOption.CREATE_NEW);
            }
            var props = new Properties();
            try (var reader = Files.newBufferedReader(file)) {
                props.load(reader);
            }
            boolean autoJoin = props.getProperty("autoJoin", "false").strip().equalsIgnoreCase("true");
            String key = props.getProperty("defaultSkin", "nilo").strip();
            var skin = NiloSkin.read(key);
            if (!skin.key().equals(key)) LogUtils.getLogger().warn("Skin desconhecida em {}. Usando nilo.", file);
            var work = new WorkSettings(
                    readRadius(props.getProperty("woodRadius"), WorkSettings.DEFAULT.radius()),
                    readBool(props.getProperty("loadWorkChunks"), WorkSettings.DEFAULT.loadChunks(), false),
                    readBool(props.getProperty("autoDeposit"), WorkSettings.DEFAULT.autoDeposit(), WorkSettings.DEFAULT.autoDeposit()));
            return new NiloConfig(skin, autoJoin, work, AiSettings.read(props));
        } catch (IOException | IllegalArgumentException ex) {
            LogUtils.getLogger().warn("Falha ao ler {}. Usando a skin original e desativando carga remota.", file, ex);
            return DEFAULT;
        }
    }

    private static int readRadius(String raw, int fallback) {
        if (raw == null) return fallback;
        try {
            int value = Integer.parseInt(raw.strip());
            return value >= 16 && value <= 1000 ? value : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static boolean readBool(String raw, boolean absent, boolean invalid) {
        if (raw == null) return absent;
        String value = raw.strip();
        if (value.equalsIgnoreCase("true")) return true;
        if (value.equalsIgnoreCase("false")) return false;
        return invalid;
    }
}
