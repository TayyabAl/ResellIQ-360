package com.reselliq360.core.common

/** RFC 4180 CSV builder. */
class CsvWriter {
    private val sb = StringBuilder()

    fun row(vararg cells: Any?): CsvWriter = row(cells.toList())

    fun row(cells: List<Any?>): CsvWriter {
        sb.append(cells.joinToString(",") { escape(it?.toString() ?: "") })
        sb.append("\r\n")
        return this
    }

    override fun toString(): String = sb.toString()

    companion object {
        fun escape(value: String): String {
            // Neutralise spreadsheet formula injection for cells starting with = + - @
            var v = value
            if (v.isNotEmpty() && v[0] in charArrayOf('=', '+', '@') ) v = "'$v"
            val needsQuote = v.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || v.startsWith(" ") || v.endsWith(" ")
            return if (needsQuote) "\"" + v.replace("\"", "\"\"") + "\"" else v
        }
    }
}
