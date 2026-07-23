package com.bikash.digitalhss.desktop.devtools;

/** Non-Application launcher for {@link Snapshot} (avoids the JavaFX module check). */
public final class SnapshotMain {
    public static void main(String[] args) {
        Snapshot.run(args);
    }
}
