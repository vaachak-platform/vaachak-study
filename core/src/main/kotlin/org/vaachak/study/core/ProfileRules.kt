package org.vaachak.study.core

import java.util.UUID

object ProfileRules {
    const val MAX_NAME = 60
    const val MAX_GOAL = 500

    fun name(value: String): String = validate(value, MAX_NAME, false)
    fun goal(value: String): String = validate(value, MAX_GOAL, true)

    fun id(value: String): String {
        require(UUID.fromString(value).toString() == value) { "Invalid profile ID" }
        return value
    }

    private fun validate(value: String, limit: Int, allowEmpty: Boolean): String {
        val result = value.trim()
        require((allowEmpty || result.isNotEmpty()) && result.length <= limit) { "Invalid text length" }
        require(result.none { it.isISOControl() }) { "Control characters are not allowed" }
        return result
    }
}
