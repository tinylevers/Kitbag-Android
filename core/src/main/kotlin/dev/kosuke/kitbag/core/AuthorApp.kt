package dev.kosuke.kitbag.core

/**
 * AuthorApp standalone companion app descriptors (Routeline, Mantissa) with Android package validation
 * and Google Play Store fallback actions.
 */
data class AuthorApp(
    val id: String,
    val name: String,
    val packageName: String,
    val storePackageId: String? = null,
) {
    sealed interface Action {
        data class Open(val packageName: String) : Action
        data class Store(val url: String) : Action
        data object Nothing : Action
    }

    val validPackageName: String?
        get() = packageName.takeIf(::isValidPackageName)

    val storeUrl: String?
        get() = storePackageId
            ?.takeIf(::isValidPackageName)
            ?.let { "https://play.google.com/store/apps/details?id=$it" }

    fun action(installed: Boolean): Action {
        if (installed) {
            validPackageName?.let { return Action.Open(it) }
        }
        storeUrl?.let { return Action.Store(it) }
        return Action.Nothing
    }

    companion object {
        private val PACKAGE_REGEX = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$""")

        val all: List<AuthorApp> = listOf(
            AuthorApp(
                id = "routeline",
                name = "Routeline",
                packageName = "dev.kosuke.routeline",
                storePackageId = null,
            ),
            AuthorApp(
                id = "mantissa",
                name = "Mantissa",
                packageName = "dev.kosuke.mantissa",
                storePackageId = null,
            ),
        )

        val queryPackages: List<String>
            get() = all.mapNotNull { it.validPackageName }

        fun live(apps: List<AuthorApp> = all): List<AuthorApp> =
            apps.filter { it.storeUrl != null }

        fun isValidPackageName(value: String): Boolean =
            PACKAGE_REGEX.matches(value)
    }
}
