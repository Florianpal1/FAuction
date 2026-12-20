package fr.florianpal.fauction.configurations;

import dev.dejvokep.boostedyaml.YamlDocument;
import fr.florianpal.fauction.managers.ConfigurationManager;
import dev.dejvokep.boostedyaml.settings.dumper.DumperSettings;
import dev.dejvokep.boostedyaml.settings.general.GeneralSettings;
import dev.dejvokep.boostedyaml.settings.loader.LoaderSettings;
import fr.florianpal.fauction.enums.CommandKey;
import fr.florianpal.fauction.enums.CurrencyType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The config.yml of a server that is already running, updated against the one the plugin ships.
 * A new section has to arrive by itself, without touching a single value the administrator wrote.
 */
class ConfigUpdateTest {

    /**
     * A config.yml of version 11 : the last one before the commands became configurable, with
     * values the administrator changed.
     */
    private static final String VERSION_11 = """
            version: 11
            lang: "fr"
            defaultGui: EXPIRE
            decimalFormat: "0.###"
            limitations:
              default: 12
            """;

    @Test
    @DisplayName("An older config.yml gains the commands section and keeps its own values")
    void theCommandsSectionArrivesOnUpdate() throws IOException {

        YamlDocument updated = update(VERSION_11);

        assertEquals(List.of("ah", "hdv"), updated.getStringList("commands.root"));
        assertEquals(List.of("sell"), updated.getStringList("commands.sell"));
        assertEquals("14", String.valueOf(updated.get("version")));

        // Nothing the administrator wrote moved.
        assertEquals("fr", updated.getString("lang"));
        assertEquals("EXPIRE", updated.getString("defaultGui"));
        assertEquals("0.###", updated.getString("decimalFormat"));
        assertEquals(12, updated.getInt("limitations.default"));
    }

    @Test
    @DisplayName("Names already customised survive the update")
    void customisedNamesAreKept() throws IOException {

        YamlDocument updated = update("""
                version: 12
                lang: "en"
                commands:
                  root: ["market"]
                  sell: ["vendre", "sell"]
                """);

        assertEquals(List.of("market"), updated.getStringList("commands.root"));
        assertEquals(List.of("vendre", "sell"), updated.getStringList("commands.sell"));

        CommandsConfig commandsConfig = new CommandsConfig();
        commandsConfig.load(updated, Logger.getLogger("ConfigUpdateTest"));

        assertEquals("market", commandsConfig.syntax(CommandKey.ROOT));
        assertEquals("vendre|sell", commandsConfig.syntax(CommandKey.SELL));
        assertEquals("list", commandsConfig.syntax(CommandKey.LIST));
    }

    @Test
    @DisplayName("A config.yml of version 12 gains the import section and keeps its own values")
    void theImportSectionArrivesOnUpdate() throws IOException {

        YamlDocument updated = update("""
                version: 12
                lang: "fr"
                currencyUse: EXPERIENCE
                commands:
                  root: ["market"]
                """);

        assertEquals("14", String.valueOf(updated.get("version")));
        assertEquals(500, updated.getInt("import.batch-size"));
        assertEquals("VAULT", updated.getString("import.currency-map.Vault"));
        assertEquals("fr", updated.getString("lang"));
        assertEquals("EXPERIENCE", updated.getString("currencyUse"));
        assertEquals(List.of("market"), updated.getStringList("commands.root"));

        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.load(updated);
        assertEquals(500, globalConfig.getImportBatchSize());
        assertEquals(10, globalConfig.getImportProgressIntervalSeconds());
        assertEquals(CurrencyType.VAULT, globalConfig.getImportCurrencyMap().get("vault"));
        assertEquals(CurrencyType.LEVEL, globalConfig.getImportCurrencyMap().get("level"));
    }

    @Test
    @DisplayName("A currency map entry pointing to no FAuction currency is left out, never guessed")
    void anInvalidCurrencyTargetIsLeftOut() throws IOException {

        YamlDocument updated = update("""
                version: 13
                import:
                  batch-size: 0
                  currency-map:
                    CoinsEngine-coins: VAULT
                    PlayerPoints: POINTS
                """);

        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.load(updated);
        assertEquals(1, globalConfig.getImportBatchSize(), "a batch has at least one row");
        assertEquals(CurrencyType.VAULT, globalConfig.getImportCurrencyMap().get("coinsengine-coins"));
        assertEquals(null, globalConfig.getImportCurrencyMap().get("playerpoints"));
    }

    @Test
    @DisplayName("A config.yml of version 13 gains the bid section and its command name, and keeps every key of its own maps")
    void theBidSectionArrivesOnUpdate() throws IOException {

        YamlDocument updated = update("""
                version: 13
                lang: "fr"
                commands:
                  root: ["market"]
                limitations:
                  default: 12
                  vip: 30
                min-price:
                  DIAMOND: 100
                max-price:
                  DIAMOND: 1000
                import:
                  currency-map:
                    CoinsEngine-coins: VAULT
                """);

        assertEquals("14", String.valueOf(updated.get("version")));
        assertEquals(List.of("bid"), updated.getStringList("commands.bid"));
        assertEquals(List.of("market"), updated.getStringList("commands.root"));
        assertEquals(5, updated.getInt("bid.limitations.default"));

        // The administrator's own keys, which the shipped file does not list, survive the update.
        assertEquals(30, updated.getInt("limitations.vip"));
        assertEquals(100, updated.getInt("min-price.DIAMOND"));
        assertEquals(1000, updated.getInt("max-price.DIAMOND"));
        assertEquals("VAULT", updated.getString("import.currency-map.CoinsEngine-coins"));

        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.load(updated);
        assertEquals(3600, globalConfig.getBidTime());
        assertEquals(1.0, globalConfig.getBidMinIncrement());
    }

    /**
     * The very settings {@code ConfigurationManager} uses for config.yml, against the resource the
     * jar ships.
     */
    private static YamlDocument update(String existingFile) throws IOException {
        try (InputStream shipped = Objects.requireNonNull(ConfigUpdateTest.class.getResourceAsStream("/config.yml"))) {
            return YamlDocument.create(
                    new ByteArrayInputStream(existingFile.getBytes(StandardCharsets.UTF_8)),
                    shipped,
                    GeneralSettings.builder().setUseDefaults(false).build(),
                    LoaderSettings.builder().setAutoUpdate(true).build(),
                    DumperSettings.DEFAULT,
                    ConfigurationManager.globalConfigUpdaterSettings()
            );
        }
    }
}
