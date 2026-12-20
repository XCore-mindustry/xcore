package admintools.auth;

import mindustry.ui.builder.MenuResult;
import org.junit.jupiter.api.Test;
import org.xcore.ui.LocalizerResolver;
import org.xcore.ui.UiPackets;
import org.xcore.ui.VField;
import org.xcore.ui.VNodeCompiler;
import org.xcore.ui.VNodes;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.RenderContext;

import static org.junit.jupiter.api.Assertions.*;

class AuthViewTest {
    @Test
    void everyModeFitsAndOnlyTheNativePasswordContainerCanAcceptSecrets() {
        var resolver = LocalizerResolver.IDENTITY;
        var compiler = new VNodeCompiler(resolver);
        for (var mode : AuthSnapshot.Mode.values()) {
            var state = new AuthSnapshot(mode, "user", true, true, true, true, "EXAMPLE", 42, null);
            var view = AuthView.render(state, Screen.SMALL, RenderContext.of(resolver));
            assertTrue(UiPackets.fits(compiler.compile(view)));
            int inputs = 0;
            for (var node : VNodes.walk(view)) {
                assertFalse(node instanceof VField);
                if ("auth.input".equals(node.id())) inputs++;
            }
            assertEquals(mode == AuthSnapshot.Mode.LOGIN ? 1 : 0, inputs);
        }
    }

    @Test
    void parsingAnyClickNeverReadsOrCopiesAPassword() {
        var controller = new AuthController(null, () -> fail("read during parsing"), s -> {}, () -> Screen.SMALL);
        var result = new MenuResult("auth.login");
        result.values.put("auth.input", "synthetic");
        result.values.put("auth.remember", true);
        assertEquals(new AuthController.Login(true, false), controller.parseEvent(result));
        result.result = "auth.close";
        assertEquals(AuthController.Action.CLOSE, controller.parseEvent(result));
    }
}
