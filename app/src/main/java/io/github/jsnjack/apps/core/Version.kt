package io.github.jsnjack.apps.core

/** A release version, major.minor.patch, as monova stamps it into every app's versionName and asset label. */
data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version): Int =
        compareValuesBy(this, other, Version::major, Version::minor, Version::patch)

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val PATTERN = Regex("""v?(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")

        /** Parses "1.2.3" or "v1.2.3"; null for anything else, such as a missing label. */
        fun parse(text: String?): Version? {
            val match = text?.trim()?.let(PATTERN::matchEntire) ?: return null
            val (major, minor, patch) = match.destructured
            return Version(major.toInt(), minor.toInt(), patch.toInt())
        }
    }
}
