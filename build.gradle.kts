buildscript {
    configurations.classpath {
        // Guava already contains these classes; omit its empty conflict-marker artifact.
        exclude(group = "com.google.guava", module = "listenablefuture")
    }
}
plugins {
    id("com.android.application") version "9.2.1" apply false
}
