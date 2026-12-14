package com.kmab.upstream.engine

data class UpstreamVersion(val name: String, val code: Int) {
    companion object {
        private val PATTERN = Regex("""^(\d+)\.(\d+)\.(\d+)-(\d+)$""")

        fun parse(raw: String): UpstreamVersion {
            val match = PATTERN.matchEntire(raw.trim())
                ?: throw IllegalArgumentException("Invalid upstream.version '$raw': expected A.B.C-D")
            val (a, b, c, d) = match.destructured
            val major = a.toInt()
            val minor = b.toInt()
            val patch = c.toInt()
            val build = d.toInt()
            val code = major * 1_000_000 + minor * 10_000 + patch * 100 + build
            return UpstreamVersion(name = "$major.$minor.$patch", code = code)
        }
    }
}
