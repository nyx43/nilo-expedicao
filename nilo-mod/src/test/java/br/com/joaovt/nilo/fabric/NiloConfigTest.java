package br.com.joaovt.nilo.fabric;

import br.com.joaovt.nilo.core.WorkSettings;
import br.com.joaovt.nilo.world.NiloSkin;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NiloConfigTest {
    @Test void writesDefaultAndHonorsPackChoice(@TempDir Path dir) throws IOException {
        var file = dir.resolve("config/nilo.properties");
        assertEquals(NiloSkin.ORIGINAL, NiloConfig.read(file).initialSkin());
        assertTrue(Files.readString(file).contains("defaultSkin=nilo"));
        for (var skin : NiloSkin.values()) {
            Files.writeString(file, "defaultSkin=" + skin.key());
            assertEquals(skin, NiloConfig.read(file).initialSkin());
        }
    }

    @Test void preservesUnknownSetting(@TempDir Path dir) throws IOException {
        var file = dir.resolve("nilo.properties");
        Files.writeString(file, "defaultSkin=desconhecida");
        assertEquals(NiloSkin.ORIGINAL, NiloConfig.read(file).initialSkin());
        assertEquals("defaultSkin=desconhecida", Files.readString(file));
    }

    @Test void writesAutoJoinDefaultTrue(@TempDir Path dir) throws IOException {
        var file = dir.resolve("config/nilo.properties");
        assertEquals(new NiloConfig(NiloSkin.ORIGINAL, true), NiloConfig.read(file));
        var content = Files.readString(file);
        assertTrue(content.contains("defaultSkin=nilo"));
        assertEquals(java.util.List.of("autoJoin=true"),
                content.lines().filter(line -> line.startsWith("autoJoin=")).toList());
        assertTrue(content.contains("woodRadius=1000"));
        assertTrue(content.contains("loadWorkChunks=true"));
        assertTrue(content.contains("autoDeposit=true"));
        assertTrue(NiloConfig.read(file).autoJoin());
        assertEquals(content, Files.readString(file));
    }

    @Test void preservesExplicitAutoJoinFalseWithSkinAndModpackComments(@TempDir Path dir) throws IOException {
        var file = dir.resolve("nilo.properties");
        var content = "# Modpack config\n# Escolha do pacote\ndefaultSkin=ruby\nautoJoin=false\n";
        Files.writeString(file, content);
        assertEquals(new NiloConfig(NiloSkin.RUBY, false), NiloConfig.read(file));
        assertEquals(content, Files.readString(file));
    }

    @Test void acceptsAutoJoinTrueWithSpacesAndCase(@TempDir Path dir) throws IOException {
        var file = dir.resolve("nilo.properties");
        var content = "defaultSkin=desconhecida\nautoJoin=  TrUe  \n";
        Files.writeString(file, content);
        assertEquals(new NiloConfig(NiloSkin.ORIGINAL, true), NiloConfig.read(file));
        assertEquals(content, Files.readString(file));
    }

    @Test void resetsAutoJoinToFalseWhenAbsentOrInvalid(@TempDir Path dir) throws IOException {
        var file = dir.resolve("nilo.properties");
        Files.writeString(file, "autoJoin=true\n");
        assertTrue(NiloConfig.read(file).autoJoin());

        Files.writeString(file, "defaultSkin=nilo\n");
        assertEquals(new NiloConfig(NiloSkin.ORIGINAL, false), NiloConfig.read(file));

        Files.writeString(file, "autoJoin=true\n");
        assertTrue(NiloConfig.read(file).autoJoin());

        Files.writeString(file, "autoJoin=maybe\n");
        assertEquals(new NiloConfig(NiloSkin.ORIGINAL, false), NiloConfig.read(file));
        assertEquals("autoJoin=maybe\n", Files.readString(file));
    }

    @Test void malformedEscapeDoesNotApplyPartialSettings(@TempDir Path dir) throws IOException {
        var file = dir.resolve("nilo.properties");
        String content = "defaultSkin=ruby\nautoJoin=true\nwoodRadius=64\nloadWorkChunks=true\nautoDeposit=false\nunknown=\\u123";
        Files.writeString(file, content);
        assertEquals(new NiloConfig(NiloSkin.ORIGINAL, false, new WorkSettings(1000, false, true)), NiloConfig.read(file));
        assertEquals(content, Files.readString(file));
    }

    @Test void resetsToOriginalAndDisablesAutoJoinOnReadError(@TempDir Path dir) throws IOException {
        var file = dir.resolve("nilo.properties");
        Files.writeString(file, "defaultSkin=ruby\nautoJoin=true\n");
        assertEquals(new NiloConfig(NiloSkin.RUBY, true), NiloConfig.read(file));

        assertEquals(new NiloConfig(NiloSkin.ORIGINAL, false, new WorkSettings(1000, false, true)), NiloConfig.read(dir));
    }

    @Test void parsesWorkSettingsWithSpacesAndCase(@TempDir Path dir) throws IOException {
        var file = dir.resolve("nilo.properties");
        Files.writeString(file, "woodRadius= 256 \nloadWorkChunks= FaLsE \nautoDeposit= TrUe \n");
        assertEquals(new WorkSettings(256, false, true), NiloConfig.read(file).work());
    }

    @Test void handlesInvalidWorkSettingsIndividually(@TempDir Path dir) throws IOException {
        var file = dir.resolve("nilo.properties");
        Files.writeString(file, "woodRadius=15\nloadWorkChunks=talvez\nautoDeposit=sim\n");
        assertEquals(new WorkSettings(1000, false, true), NiloConfig.read(file).work());

        Files.writeString(file, "woodRadius=1001\nloadWorkChunks=true\nautoDeposit=false\n");
        assertEquals(new WorkSettings(1000, true, false), NiloConfig.read(file).work());
    }
}
