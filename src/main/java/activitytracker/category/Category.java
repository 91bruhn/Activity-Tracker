package activitytracker.category;

import java.util.Objects;

/** Eine Kategorie wie Recherche oder Ablenkung. {@code color} ist ein Hex-Wert. */
public record Category(long id, String name, String color) {

    public Category {
        Objects.requireNonNull(name);
        Objects.requireNonNull(color);
    }
}
