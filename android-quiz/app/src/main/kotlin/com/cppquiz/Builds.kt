package com.cppquiz

/** Tap-to-build exercise: assemble [answer] from tiles ([answer] plus [extra] decoys). */
data class BuildExercise(
    val topic: String,
    val prompt: String,
    val answer: List<String>,
    val extra: List<String>,
    val explanation: String,
)
