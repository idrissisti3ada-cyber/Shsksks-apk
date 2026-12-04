package com.example.ocr

object CodeExtractor {
    private val CONTIGUOUS_CODE_REGEX = Regex("(?<![A-Z0-9a-z])[A-Z0-9]{12}(?![A-Z0-9a-z])")
    private val UPPER_ALNUM_TOKEN = Regex("^[A-Z0-9]+$")

    /**
     * Extracts unique 12-character uppercase alphanumeric codes ([A-Z0-9]{12})
     * in reading order, including space-separated groups like "AJ19 DND0 184J".
     */
    fun extractTwelveCharCodes(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()
        val results = LinkedHashSet<String>()

        for (line in rawText.lines()) {
            // 1. Direct contiguous 12-character codes
            for (match in CONTIGUOUS_CODE_REGEX.findAll(line)) {
                results.add(match.value)
            }

            // 2. Space-separated uppercase alphanumeric chunks on the same line (e.g. "AJ19 DND0 184J")
            val tokens = line.trim()
                .split(Regex("\\s+"))
                .map { it.trim('.', ',', ':', ';', '!', '?', '(', ')', '[', ']', '"', '\'') }
                .filter { it.isNotEmpty() }

            var index = 0
            while (index < tokens.size) {
                if (!UPPER_ALNUM_TOKEN.matches(tokens[index])) {
                    index++
                    continue
                }
                var end = index
                while (end < tokens.size && UPPER_ALNUM_TOKEN.matches(tokens[end])) {
                    end++
                }
                val run = tokens.subList(index, end)
                if (run.size >= 2) {
                    extractSpacedFromRun(run, results)
                }
                index = end
            }
        }

        return results.toList()
    }

    private fun extractSpacedFromRun(run: List<String>, out: MutableSet<String>) {
        for (start in run.indices) {
            val sb = StringBuilder()
            for (end in start until run.size) {
                sb.append(run[end])
                val len = sb.length
                if (len == 12 && end > start) {
                    val candidate = sb.toString()
                    val leftHasDigit = start > 0 && run[start - 1].any { it.isDigit() }
                    val rightHasDigit = end + 1 < run.size && run[end + 1].any { it.isDigit() }
                    if (!leftHasDigit && !rightHasDigit && candidate.any { it.isDigit() }) {
                        out.add(candidate)
                    }
                    break
                } else if (len > 12) {
                    break
                }
            }
        }
    }
}
