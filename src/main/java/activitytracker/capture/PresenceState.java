package activitytracker.capture;

public enum PresenceState {
    ACTIVE,
    IDLE;

    public String dbValue() {
        return name().toLowerCase();
    }
}
