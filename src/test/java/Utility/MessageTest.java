package Utility;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MessageTest {
    private static final Object[] ENOUGH_ARGUMENTS = {"a", "b", "c", "d", "e"};

    @Test
    void hasTextForEveryMessageAndNoUnusedText() {
        ResourceBundle texts = ResourceBundle.getBundle(Message.BUNDLE_NAME, Locale.ROOT);
        Set<String> keys = Set.copyOf(Collections.list(texts.getKeys()));

        assertEquals(Arrays.stream(Message.values()).map(Message::name).collect(Collectors.toSet()), keys);
    }

    @ParameterizedTest
    @EnumSource(Message.class)
    void hasValidPlaceholders(Message message) {
        assertDoesNotThrow(() -> message.format(ENOUGH_ARGUMENTS));
    }

    @Test
    void fillsPlaceholdersInOrderWithoutNumberFormatting() {
        assertEquals("port must be between 1 and 65535, but was 70000",
                Message.PORT_OUT_OF_RANGE.format(65_535, 70_000));
    }

    @Test
    void keepsApostrophesAndIndentation() {
        assertEquals("Only requests from this computer's own page are allowed.", Message.FOREIGN_REQUEST.format());
        assertEquals("  --port N        port to listen on (default 8080)",
                Message.USAGE.format(4, 50, 2, 200, 8080).lines().reduce((first, last) -> last).orElseThrow());
    }
}
