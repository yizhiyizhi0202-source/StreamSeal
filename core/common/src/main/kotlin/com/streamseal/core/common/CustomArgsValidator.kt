package com.streamseal.core.common

object CustomArgsValidator {
    data class ValidationResult(
        val isValid: Boolean,
        val parsedArgs: List<String> = emptyList(),
        val errorZh: String? = null
    )

    private val BLOCKED_FLAGS = setOf(
        "--exec",
        "--exec-before-download",
        "--rm-cache-dir",
        "--update",
        "-U",
        "--update-to",
        "--cookies-from-browser",
        "--config-location"
    )

    fun validate(rawArgs: String): ValidationResult {
        if (rawArgs.isBlank()) return ValidationResult(isValid = true)
        val tokens = tokenize(rawArgs) ?: return ValidationResult(
            isValid = false,
            errorZh = "参数引号未正确闭合，请检查输入。"
        )
        for (token in tokens) {
            val flag = token.substringBefore('=')
            if (flag in BLOCKED_FLAGS) {
                return ValidationResult(
                    isValid = false,
                    errorZh = "出于安全与稳定性考虑，不支持使用参数 $flag。"
                )
            }
        }
        return ValidationResult(isValid = true, parsedArgs = tokens)
    }

    fun tokenize(input: String): List<String>? {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inSingleQuote = false
        var inDoubleQuote = false
        var escaping = false

        for (ch in input) {
            when {
                escaping -> {
                    current.append(ch)
                    escaping = false
                }
                ch == '\\' && !inSingleQuote -> escaping = true
                ch == '\'' && !inDoubleQuote -> inSingleQuote = !inSingleQuote
                ch == '"' && !inSingleQuote -> inDoubleQuote = !inDoubleQuote
                ch.isWhitespace() && !inSingleQuote && !inDoubleQuote -> {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (inSingleQuote || inDoubleQuote || escaping) return null
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }
}
