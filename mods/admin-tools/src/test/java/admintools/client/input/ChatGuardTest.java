package admintools.client.input;

import org.junit.jupiter.api.Test;

import java.util.List;

import static admintools.client.input.ChatGuard.Match.*;
import static org.junit.jupiter.api.Assertions.*;

class ChatGuardTest {
    @Test
    void coversTeamAdminGeneralAndAccidentalLogin() {
        for (String prefix : List.of("", "/t ", "/a ", " /T   ")) {
            for (String name : List.of("login", "XL")) {
                assertEquals(COMMAND, ChatGuard.match(prefix + "/" + name));
                assertEquals(COMMAND, ChatGuard.match(prefix + "/" + name + " example"));
                assertEquals(ACCIDENT, ChatGuard.match(prefix + name + " example"));
                assertEquals(ACCIDENT, ChatGuard.match(prefix + name + " "));
            }
        }
        for (String text : List.of("", "/help", "my login", "/a hello", "example", "xlarge", "login")) {
            assertEquals(NONE, ChatGuard.match(text));
        }
    }
}
