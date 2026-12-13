fun upstreamVersionParts(raw: String): Pair<String, Int> {
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)-(\d+)$""").matchEntire(raw.trim())
        ?: error("Invalid upstream.version '$raw': expected A.B.C-D")
    val (a, b, c, d) = match.destructured
    val major = a.toInt()
    val minor = b.toInt()
    val patch = c.toInt()
    val build = d.toInt()
    val code = major * 1_000_000 + minor * 10_000 + patch * 100 + build
    return "$major.$minor.$patch" to code
}

fun upstreamVersionCode(raw: String): Int = upstreamVersionParts(raw).second
fun upstreamVersionName(raw: String): String = upstreamVersionParts(raw).first

extra["upstreamVersionCode"] = ::upstreamVersionCode
extra["upstreamVersionName"] = ::upstreamVersionName
