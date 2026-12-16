package activitytracker.dashboard;

import java.util.List;

/** Feste Farben für Apps und Domains, damit z.B. chrome jeden Tag dieselbe Farbe hat. */
public final class Palette {

    private static final List<String> COLORS = List.of(
            "#5C6BC0", "#26A69A", "#AB47BC", "#8D6E63", "#EC407A",
            "#29B6F6", "#9CCC65", "#FFA726", "#78909C", "#7E57C2",
            "#26C6DA", "#D4E157");

    public static final String IDLE = "#D6D6D6";

    private Palette() {
    }

    /** Farbe Nummer {@code i}; die ersten zwölf sind alle verschieden. */
    public static String nth(int i) {
        return COLORS.get(Math.floorMod(i, COLORS.size()));
    }

    public static String forKey(String key) {
        if (key == null || key.isEmpty()) {
            return "#BDBDBD";
        }
        return COLORS.get(Math.floorMod(key.toLowerCase().hashCode(), COLORS.size()));
    }
}
