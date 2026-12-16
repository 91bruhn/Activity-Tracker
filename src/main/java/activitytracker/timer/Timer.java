package activitytracker.timer;

import java.util.Objects;

/** Ein benannter Timer wie Fokus, Ablenkung oder lockere Arbeit. {@code color} ist ein Hex-Wert wie "#4CAF50". */
public record Timer(long id, String name, String color, boolean archived) {

    public Timer {
        Objects.requireNonNull(name);
        Objects.requireNonNull(color);
    }
}
