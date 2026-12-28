package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AuthorAppTests {
    private fun app(
        repository: String? = null,
        packageName: String = "dev.kosuke.example",
    ): AuthorApp = AuthorApp(
        id = "x",
        name = "X",
        packageName = packageName,
        repository = repository,
    )

    @Test
    fun noPageUntilThereIsARepository() {
        assertNull(app().downloadUrl)
        assertTrue(AuthorApp.live(listOf(app())).isEmpty())
    }

    @Test
    fun buildsTheReleasePageFromTheRepository() {
        val live = app(repository = "example/Example-Android")
        assertEquals("https://github.com/example/Example-Android/releases/latest", live.downloadUrl)
        assertEquals(listOf(live), AuthorApp.live(listOf(live)))
    }

    @Test
    fun refusesAnythingThatIsNotAPlainPackageOrRepositoryName() {
        for (bad in listOf("", "single", "1abc.def", "dev.kosuke.has space", "dev/kosuke/app", "dev.kosuke.é", "dev..kosuke")) {
            assertNull(app(packageName = bad).validPackageName, bad)
        }
        for (bad in listOf("", "single", "a/b/c", "a/b?x=1", "a/..", "a /b", "-a/b")) {
            assertNull(app(repository = bad).downloadUrl, bad)
        }
    }

    @Test
    fun aTapOpensTheInstalledAppElseItsReleasePageElseNothing() {
        val live = app(repository = "example/Example-Android")
        assertEquals(AuthorApp.Action.Open("dev.kosuke.example"), live.action(installed = true))
        assertEquals(
            AuthorApp.Action.Download("https://github.com/example/Example-Android/releases/latest"),
            live.action(installed = false),
        )
        assertEquals(AuthorApp.Action.Nothing, app().action(installed = false))
        // Installed, but the package name is unusable and there is no release page: nothing.
        assertEquals(AuthorApp.Action.Nothing, app(packageName = "no way").action(installed = true))
    }

    @Test
    fun theTwoFixedAppsPointToTheirOwnAndroidReleases() {
        assertEquals(listOf("Routeline", "Mantissa"), AuthorApp.all.map { it.name })
        assertEquals(listOf("dev.kosuke.routeline", "dev.kosuke.mantissa"), AuthorApp.queryPackages)
        assertEquals(
            listOf(
                "https://github.com/tinylevers/Routeline-Android/releases/latest",
                "https://github.com/tinylevers/Mantissa-Android/releases/latest",
            ),
            AuthorApp.live().map { it.downloadUrl },
        )
    }
}
