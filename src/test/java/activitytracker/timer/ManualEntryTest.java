package activitytracker.timer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ManualEntryTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 16);

    @Test
    void startAndDuration() {
        ManualEntry.Range r = ManualEntry.resolve(DAY, "12:00", "", "1 h 20 min", BERLIN);
        assertEquals(LocalTime.of(12, 0), r.start().toLocalTime());
        assertEquals(LocalTime.of(13, 20), r.end().toLocalTime());
    }

    @Test
    void startAndEnd() {
        ManualEntry.Range r = ManualEntry.resolve(DAY, "12:00", "12:30", null, BERLIN);
        assertEquals(Duration.ofMinutes(30), r.duration());
    }

    @Test
    void endAndDurationComputesStart() {
        ManualEntry.Range r = ManualEntry.resolve(DAY, "", "13:00", "45", BERLIN);
        assertEquals(LocalTime.of(12, 15), r.start().toLocalTime());
    }

    @Test
    void endBeforeStartMeansNextDay() {
        ManualEntry.Range r = ManualEntry.resolve(DAY, "23:30", "00:15", "", BERLIN);
        assertEquals(DAY.plusDays(1), r.end().toLocalDate());
        assertEquals(Duration.ofMinutes(45), r.duration());
    }

    @Test
    void allThreeMustAgree() {
        assertEquals(Duration.ofMinutes(30), ManualEntry.resolve(DAY, "12:00", "12:30", "30", BERLIN).duration());
        assertThrows(IllegalArgumentException.class, () -> ManualEntry.resolve(DAY, "12:00", "12:30", "40", BERLIN));
    }

    @Test
    void needsTwoOfThree() {
        assertThrows(IllegalArgumentException.class, () -> ManualEntry.resolve(DAY, "12:00", "", "", BERLIN));
    }

    @ParameterizedTest
    @CsvSource({
            "1 h 20 min, 80",
            "1h20m, 80",
            "80, 80",
            "80 min, 80",
            "1:20, 80",
            "2 h, 120",
            "2 Std, 120",
            "45m, 45",
            "90 Minuten, 90"
    })
    void parsesDurations(String text, long minutes) {
        assertEquals(Duration.ofMinutes(minutes), ManualEntry.parseDuration(text));
    }

    @ParameterizedTest
    @CsvSource({"1120, 11:20", "0930, 09:30", "930, 09:30", "9, 09:00", "23, 23:00", "11:20, 11:20", "11.20, 11:20"})
    void parsesCompactTimes(String text, String expected) {
        assertEquals(LocalTime.parse(expected), ManualEntry.parseTime(text));
    }

    @Test
    void compactTimesWorkInBooking() {
        ManualEntry.Range r = ManualEntry.resolve(DAY, "1120", "1235", "", BERLIN);
        assertEquals(Duration.ofMinutes(75), r.duration());
    }

    @Test
    void rejectsNonsense() {
        assertThrows(IllegalArgumentException.class, () -> ManualEntry.parseTime("1170"));
        assertThrows(IllegalArgumentException.class, () -> ManualEntry.parseTime("2400"));
        assertThrows(IllegalArgumentException.class, () -> ManualEntry.parseTime("12345"));
        assertThrows(IllegalArgumentException.class, () -> ManualEntry.parseDuration("bald"));
        assertThrows(IllegalArgumentException.class, () -> ManualEntry.parseTime("25:00"));
        assertEquals(LocalTime.of(9, 5), ManualEntry.parseTime("9.05"));
    }
}
