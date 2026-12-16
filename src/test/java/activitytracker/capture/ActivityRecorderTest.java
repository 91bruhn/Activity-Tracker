package activitytracker.capture;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActivityRecorderTest {

    private static final Instant T0 = Instant.parse("2026-12-16T11:00:00Z");
    private static final ForegroundWindow WORD = new ForegroundWindow("WINWORD", "C:\\Office\\WINWORD.EXE", "Bericht.docx");
    private static final ForegroundWindow CHROME = new ForegroundWindow("chrome", "C:\\Chrome\\chrome.exe", "reddit");

    private final FakeStore<ForegroundWindow> store = new FakeStore<>();
    private final ActivityRecorder recorder = new ActivityRecorder(store, Duration.ofSeconds(15), Duration.ofSeconds(10));

    private void sample(int second, ForegroundWindow w) {
        recorder.onSample(T0.plusSeconds(second), Optional.ofNullable(w));
    }

    @Test
    void sameWindowIsMergedIntoOneInterval() {
        for (int s = 0; s <= 30; s++) {
            sample(s, WORD);
        }
        recorder.closeAt(T0.plusSeconds(30));

        assertEquals(1, store.rows.size());
        assertEquals(T0, store.rows.get(0).start());
        assertEquals(T0.plusSeconds(30), store.rows.get(0).end());
    }

    @Test
    void openIntervalIsCheckpointedNotWrittenEverySecond() {
        for (int s = 0; s <= 30; s++) {
            sample(s, WORD);
        }
        // Checkpoints bei 10, 20, 30 Sekunden statt 30 einzelner Updates.
        assertEquals(3, store.updates);
        assertEquals(T0.plusSeconds(30), store.rows.get(0).end());
    }

    @Test
    void windowSwitchClosesOldIntervalWithoutGap() {
        sample(0, WORD);
        sample(1, WORD);
        sample(2, CHROME);
        recorder.closeAt(T0.plusSeconds(5));

        assertEquals(2, store.rows.size());
        assertEquals(T0.plusSeconds(2), store.rows.get(0).end());
        assertEquals(T0.plusSeconds(2), store.rows.get(1).start());
        assertEquals(T0.plusSeconds(5), store.rows.get(1).end());
    }

    @Test
    void sameTitleInOtherAppIsANewInterval() {
        sample(0, WORD);
        sample(1, new ForegroundWindow("notepad", "C:\\notepad.exe", WORD.title()));
        assertEquals(2, store.rows.size());
    }

    @Test
    void longGapEndsIntervalAtLastSample() {
        sample(0, WORD);
        sample(1, WORD);
        sample(600, WORD); // Rechner war 10 Minuten im Standby

        assertEquals(2, store.rows.size());
        assertEquals(T0.plusSeconds(1), store.rows.get(0).end());
        assertEquals(T0.plusSeconds(600), store.rows.get(1).start());
    }

    @Test
    void noWindowClosesInterval() {
        sample(0, WORD);
        sample(3, null);
        assertEquals(T0.plusSeconds(3), store.rows.get(0).end());
        assertTrue(recorder.currentWindow().isEmpty());
    }

    @Test
    void closeBeforeStartIsClampedToStart() {
        sample(10, WORD);
        recorder.closeAt(T0);
        assertEquals(T0.plusSeconds(10), store.rows.get(0).end());
    }

    @Test
    void domainChangeInSameBrowserWindowStartsNewInterval() {
        sample(0, CHROME.withTab("reddit.com", ""));
        sample(1, CHROME.withTab("reddit.com", ""));
        sample(2, CHROME.withTab("scholar.google.de", ""));
        assertEquals(2, store.rows.size());
        assertEquals("scholar.google.de", store.rows.get(1).value().domain());
    }

    @Test
    void appNameIsDerivedFromExe() {
        assertEquals("chrome", ForegroundWindow.appNameFromExe("C:\\Program Files\\Google\\chrome.exe"));
        assertEquals("Obsidian", ForegroundWindow.appNameFromExe("C:\\Users\\x\\Obsidian.EXE"));
        assertEquals("", ForegroundWindow.appNameFromExe(""));
    }

    @Test
    void focusKeepsCountingAcrossTabsOfSameDomainAndResetsOnOtherProgram() {
        ForegroundWindow reddit1 = CHROME.withTab("reddit.com", "");
        ForegroundWindow reddit2 = new ForegroundWindow("chrome", "", "anderer Post").withTab("reddit.com", "");
        sample(0, reddit1);
        sample(5, reddit2); // Tab-Wechsel innerhalb von reddit.com
        assertEquals(T0, recorder.currentFocus().orElseThrow().since());
        assertEquals("reddit.com", recorder.currentFocus().orElseThrow().key());

        sample(6, WORD); // anderes Programm vorne
        assertEquals("WINWORD", recorder.currentFocus().orElseThrow().key());
        assertEquals(T0.plusSeconds(6), recorder.currentFocus().orElseThrow().since());
        sample(7, new ForegroundWindow("WINWORD", "", "Anderes.docx"));
        assertEquals(T0.plusSeconds(6), recorder.currentFocus().orElseThrow().since());

        sample(8, CHROME.withTab("github.com", ""));
        assertEquals(T0.plusSeconds(8), recorder.currentFocus().orElseThrow().since());

        recorder.closeAt(T0.plusSeconds(9)); // Leerlauf
        assertTrue(recorder.currentFocus().isEmpty());
    }
}
