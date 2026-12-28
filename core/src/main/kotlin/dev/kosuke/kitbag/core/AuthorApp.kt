package dev.kosuke.kitbag.core

/**
 * The author's other apps. They are installed from the APK on their GitHub releases page, which stands where the iOS app
 * opens an App Store page. Nothing is sent anywhere to find out whether one is installed.
 */
data class AuthorApp(
    val id: String,
    val name: String,
    val packageName: String,
    /** `owner/name` of the public repository whose releases carry the APK, or null while there is none. */
    val repository: String? = null,
) {
    sealed interface Action {
        data class Open(val packageName: String) : Action
        data class Download(val url: String) : Action
        data object Nothing : Action
    }

    val validPackageName: String?
        get() = packageName.takeIf(::isValidPackageName)

    /** The page of the newest release, or null when there is none (or the repository is not `owner/name`). */
    val downloadUrl: String?
        get() = repository
            ?.takeIf(REPOSITORY_REGEX::matches)
            ?.let { "https://github.com/$it/releases/latest" }

    fun action(installed: Boolean): Action {
        if (installed) {
            validPackageName?.let { return Action.Open(it) }
        }
        downloadUrl?.let { return Action.Download(it) }
        return Action.Nothing
    }

    companion object {
        private val PACKAGE_REGEX = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$""")
        private val REPOSITORY_REGEX = Regex("""^[A-Za-z0-9][A-Za-z0-9-]*/[A-Za-z0-9_][A-Za-z0-9._-]*$""")

        val all: List<AuthorApp> = listOf(
            AuthorApp(
                id = "routeline",
                name = "Routeline",
                packageName = "dev.kosuke.routeline",
                repository = "tinylevers/Routeline-Android",
            ),
            AuthorApp(
                id = "mantissa",
                name = "Mantissa",
                packageName = "dev.kosuke.mantissa",
                repository = "tinylevers/Mantissa-Android",
            ),
        )

        val queryPackages: List<String>
            get() = all.mapNotNull { it.validPackageName }

        /** The apps to show: the ones that can be downloaded. */
        fun live(apps: List<AuthorApp> = all): List<AuthorApp> =
            apps.filter { it.downloadUrl != null }

        fun isValidPackageName(value: String): Boolean =
            PACKAGE_REGEX.matches(value)
    }
}
