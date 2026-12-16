package com.cppquiz.data

import kotlinx.serialization.Serializable

/*
 * The asset files as tools/export-android-content.mjs writes them. These classes mirror the JSON one to one;
 * the app works with the Catalog built from them.
 */

@Serializable
data class ContentFile(
    val courses: List<CourseDto>,
    val chapters: List<ChapterDto>,
    val questions: List<QuestionDto>,
    val builds: List<BuildDto> = emptyList(),
    val fixes: List<FixDto> = emptyList(),
    val readMore: ReadMoreDto = ReadMoreDto(),
)

@Serializable
data class CourseDto(val id: String, val title: String, val blurb: String, val chapters: List<String>)

@Serializable
data class ChapterDto(
    val id: String,
    val title: String,
    val nodes: List<NodeDto>,
    val course: String = "",
    val desc: String = "",
    val ready: Boolean = true,
)

@Serializable
data class NodeDto(
    val id: String,
    val title: String,
    val intro: List<String> = emptyList(),
    val items: List<String> = emptyList(),
    val steps: List<StepDto> = emptyList(),
    val boss: Boolean = false,
)

@Serializable
data class StepDto(val info: String? = null, val code: String? = null, val item: String? = null, val trace: TraceDto? = null)

@Serializable
data class TraceDto(val title: String, val code: String, val frames: List<FrameDto>)

@Serializable
data class FrameDto(val line: Int, val say: String, val boxes: List<BoxDto> = emptyList(), val out: String = "")

@Serializable
data class BoxDto(val g: String, val l: String, val v: String = "", val to: String? = null)

@Serializable
data class QuestionDto(
    val id: String,
    val type: String,
    val topic: String,
    val prompt: String,
    val code: String? = null,
    val options: List<String>,
    val answer: Int,
    val explanation: String,
    val sec: String? = null,
)

@Serializable
data class BuildDto(
    val id: String,
    val topic: String,
    val prompt: String,
    val answer: List<String>,
    val extra: List<String> = emptyList(),
    val explanation: String,
)

@Serializable
data class FixDto(
    val id: String,
    val topic: String,
    val prompt: String,
    val code: String,
    val line: Int,
    val accept: List<String>,
    val explanation: String,
    val hint: String? = null,
)

/** Book sections behind each lesson section: `sections["lesson:sec"] = {t: title, r: [[book, label, pages]]}`. */
@Serializable
data class ReadMoreDto(val books: Map<String, String> = emptyMap(), val sections: Map<String, ReadMoreSectionDto> = emptyMap())

@Serializable
data class ReadMoreSectionDto(val t: String, val r: List<List<String>>)

@Serializable
data class PuzzleFile(val license: PuzzleLicenseDto, val puzzles: List<PuzzleDto>)

@Serializable
data class PuzzleLicenseDto(val name: String, val url: String, val credit: String, val source: String, val changes: String)

@Serializable
data class PuzzleDto(
    val id: Int,
    val difficulty: Int,
    val result: String,
    val answer: String,
    val code: String,
    val hint: String,
    val explanation: String,
)

@Serializable
data class FamilyFile(val families: List<FamilyDto>)

@Serializable
data class FamilyDto(
    val id: String,
    val course: String,
    val section: String = "",
    val topic: String,
    val difficulty: Int = 1,
    val question: String,
    val body: List<String>,
    val main: List<String>,
    val switches: List<SwitchDto>,
    val names: Map<String, List<String>> = emptyMap(),
    val explain: String,
    val results: Map<String, String>,
    val params: List<ParamDto> = emptyList(),
    val paramSets: List<List<Int>> = emptyList(),
)

@Serializable
data class SwitchDto(val name: String, val label: String, val values: List<SwitchValueDto>)

@Serializable
data class SwitchValueDto(val v: String, val say: String)

@Serializable
data class ParamDto(val name: String, val values: List<String>)
