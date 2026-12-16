package activitytracker.capture.browser;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die Erweiterung liegt zweimal vor (Chrome, Firefox); das Skript muss in beiden gleich sein. */
class ExtensionFilesTest {

    private static final Path ROOT = Path.of("browser-extension");

    @Test
    void backgroundScriptIsIdenticalForChromeAndFirefox() throws IOException {
        assertEquals(Files.readString(ROOT.resolve("chrome/background.js")), Files.readString(ROOT.resolve("firefox/background.js")),
                "browser-extension/chrome/background.js und firefox/background.js unterscheiden sich");
    }

    @Test
    void manifestsUseTheSamePortAsTheApp() throws IOException {
        for (String browser : new String[]{"chrome", "firefox"}) {
            assertTrue(Files.readString(ROOT.resolve(browser + "/manifest.json")).contains("http://127.0.0.1:5612/*"));
        }
        assertTrue(Files.readString(ROOT.resolve("chrome/background.js")).contains("http://127.0.0.1:5612/api/v1/tab"));
    }
}
