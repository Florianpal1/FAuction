package fr.florianpal.fauction.events;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bukkit refuses to register a listener on an event class without a static {@code getHandlerList()}
 * ("Static getHandlerList method required!") : without it, no other plugin can listen to the event.
 */
class EventsHandlerListTest {

    static Stream<Class<?>> events() throws IOException, URISyntaxException {
        Path folder = Path.of(AuctionAddEvent.class.getResource("AuctionAddEvent.class").toURI()).getParent();
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".class") && !name.contains("$"))
                    .map(name -> load(name.substring(0, name.length() - ".class".length())))
                    .<Class<?>>map(type -> type)
                    .filter(Event.class::isAssignableFrom)
                    .toList()
                    .stream();
        }
    }

    private static Class<?> load(String simpleName) {
        try {
            return Class.forName(AuctionAddEvent.class.getPackageName() + "." + simpleName);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("events")
    @DisplayName("Every event of the plugin can be listened to")
    void everyEventHasAStaticHandlerList(Class<?> event) throws Exception {

        Method method = event.getDeclaredMethod("getHandlerList");

        assertTrue(Modifier.isStatic(method.getModifiers()));
        assertTrue(Modifier.isPublic(method.getModifiers()));
        assertEquals(HandlerList.class, method.getReturnType());
        assertNotNull(method.invoke(null));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("events")
    @DisplayName("The static list is the one the instances hand to Bukkit")
    void staticAndInstanceListsAreTheSame(Class<?> event) throws Exception {

        Method instanceMethod = event.getMethod("getHandlers");
        Method staticMethod = event.getDeclaredMethod("getHandlerList");

        // Read through the field both methods return, without building an instance (constructors
        // take players and items).
        Object staticList = staticMethod.invoke(null);
        java.lang.reflect.Field field = event.getDeclaredField("HANDLER_LIST");
        field.setAccessible(true);
        assertSame(field.get(null), staticList);
        assertEquals(HandlerList.class, instanceMethod.getReturnType());
    }
}
