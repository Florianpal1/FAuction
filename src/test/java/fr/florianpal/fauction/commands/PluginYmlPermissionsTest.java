package fr.florianpal.fauction.commands;

import org.yaml.snakeyaml.Yaml;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.incendo.cloud.annotations.Permission;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A permission checked by the code but absent from plugin.yml has no default and no parent : it is
 * denied to everybody but the operators, and no wildcard of the server owner grants it.
 */
class PluginYmlPermissionsTest {

    private static final Pattern HAS_PERMISSION = Pattern.compile("hasPermission\\(\"(fauction\\.[^\"]+)\"\\)");

    private static Set<String> declared() throws IOException {
        try (Reader reader = new InputStreamReader(Objects.requireNonNull(PluginYmlPermissionsTest.class.getResourceAsStream("/plugin.yml")), StandardCharsets.UTF_8)) {
            // Read with SnakeYAML itself : Bukkit's YamlConfiguration splits the nodes on their dots,
            // which would make fauction.mod.bid look declared as soon as fauction.mod.bid.cancel is.
            Map<String, Object> yaml = new Yaml().load(reader);
            @SuppressWarnings("unchecked")
            Map<String, Object> permissions = (Map<String, Object>) yaml.get("permissions");
            return new HashSet<>(permissions.keySet());
        }
    }

    @Test
    @DisplayName("Every permission of a command is declared in plugin.yml")
    void commandPermissionsAreDeclared() throws IOException {

        Set<String> declared = declared();
        Set<String> missing = new TreeSet<>();
        for (Method method : AuctionCommand.class.getDeclaredMethods()) {
            Permission permission = method.getAnnotation(Permission.class);
            if (permission != null) {
                for (String value : permission.value()) {
                    if (!declared.contains(value)) {
                        missing.add(value);
                    }
                }
            }
        }

        assertTrue(missing.isEmpty(), "missing from plugin.yml : " + missing);
    }

    @Test
    @DisplayName("Every permission checked in the code is declared in plugin.yml")
    void checkedPermissionsAreDeclared() throws IOException {

        Set<String> declared = declared();
        Set<String> missing = new TreeSet<>();
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
                Matcher matcher = HAS_PERMISSION.matcher(Files.readString(source));
                while (matcher.find()) {
                    if (!declared.contains(matcher.group(1))) {
                        missing.add(matcher.group(1) + " (" + source.getFileName() + ")");
                    }
                }
            }
        }

        assertTrue(missing.isEmpty(), "missing from plugin.yml : " + missing);
    }

    @Test
    @DisplayName("The permission of the bid guis is the one of /ah bid")
    void bidGuiPermissionIsDeclared() throws IOException {
        assertTrue(declared().contains(fr.florianpal.fauction.gui.subGui.BidsGui.BID_PERMISSION));
    }
}
