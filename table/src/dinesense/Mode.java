package dinesense;

/** Breakfast or dinner menu. Chosen by the clock, or toggled with the T key. */
public enum Mode {
    BREAKFAST("breakfast", "Breakfast"),
    DINNER("dinner", "Dinner");

    public static final int DINNER_FROM_HOUR = 12;

    public final String csvValue;
    public final String label;

    Mode(String csvValue, String label) {
        this.csvValue = csvValue;
        this.label = label;
    }

    public static Mode forHour(int hour) {
        return hour < DINNER_FROM_HOUR ? BREAKFAST : DINNER;
    }

    public Mode other() {
        return this == BREAKFAST ? DINNER : BREAKFAST;
    }
}
