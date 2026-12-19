package com.kalemleciz.ai

data class TeachingMark(val shape: String, val x1: Int, val y1: Int, val x2: Int, val y2: Int) {
    companion object {
        fun parse(command: String, words: Map<String, TeachingMark>): TeachingMark? {
            val parts = command.split(' ')
            if (parts.size == 2 && parts[0] == "@word") return words[parts[1]]
            if (parts.size != 5 || parts[0] !in setOf("@line", "@oval", "@highlight")) return null
            val (x, y, endX, endY) = parts.drop(1).map {
                it.toIntOrNull()?.takeIf { n -> n in 0..1000 } ?: return null
            }
            if (parts[0] != "@line" && (x >= endX || y >= endY)) return null
            if (x == endX && y == endY) return null
            return TeachingMark(parts[0], x, y, endX, endY)
        }
    }
}
