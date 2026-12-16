package activitytracker.capture;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Speichert Intervalle im Speicher, fuer Tests. */
final class FakeStore<T> implements IntervalStore<T> {

    record Row<T>(T value, Instant start, Instant end) {
    }

    final List<Row<T>> rows = new ArrayList<>();
    int updates;

    @Override
    public long open(T value, Instant start) {
        rows.add(new Row<>(value, start, start));
        return rows.size() - 1;
    }

    @Override
    public void updateEnd(long id, Instant end) {
        Row<T> r = rows.get((int) id);
        rows.set((int) id, new Row<>(r.value(), r.start(), end));
        updates++;
    }
}
