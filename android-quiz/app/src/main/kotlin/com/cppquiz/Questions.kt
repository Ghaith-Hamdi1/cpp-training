package com.cppquiz

enum class QType(val label: String) {
    OUTPUT("Guess the output"),
    CONCEPT("Concept"),
    BUG("Spot the bug"),
    TRUE_FALSE("True / False"),
    COMPILE("Will it compile?"),
}

/** [options] are in authoring order; the UI shuffles them. [answer] indexes into [options]. */
data class Question(
    val type: QType,
    val topic: String,
    val prompt: String,
    val code: String?,
    val options: List<String>,
    val answer: Int,
    val explanation: String,
    val sec: String? = null,
)

private fun output(topic: String, code: String, answer: String, wrong: List<String>, why: String) =
    Question(
        QType.OUTPUT, topic, "What is the output?", code.trimIndent(),
        listOf(answer) + wrong, 0, why,
    )

private fun concept(topic: String, prompt: String, answer: String, wrong: List<String>, why: String, code: String? = null) =
    Question(QType.CONCEPT, topic, prompt, code?.trimIndent(), listOf(answer) + wrong, 0, why)

private fun bug(topic: String, code: String, answer: String, wrong: List<String>, why: String) =
    Question(
        QType.BUG, topic, "What is wrong with this code?", code.trimIndent(),
        listOf(answer) + wrong, 0, why,
    )

private fun tf(topic: String, statement: String, isTrue: Boolean, why: String) =
    Question(
        QType.TRUE_FALSE, topic, statement, null,
        listOf("True", "False"), if (isTrue) 0 else 1, why,
    )
