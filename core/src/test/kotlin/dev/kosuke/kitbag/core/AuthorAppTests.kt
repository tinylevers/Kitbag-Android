package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AuthorAppTests {
    private fun app(
        storePackageId: String? = null,
        packageName: String = "dev.kosuke.example",
    ): AuthorApp = AuthorApp(
        id = "x",
        name = "X",
        packageName = packageName,
        storePackageId = storePackageId,
    )

    @Test
    fun noPageUntilTheAppIsLive() {
        assertNull(app().storeUrl)
        assertTrue(AuthorApp.live(listOf(app())).isEmpty())
    }

    @Test
    fun buildsThePlayStoreAddressFromAPackageId() {
        val live = app(storePackageId = "dev.kosuke.example")
        assertEquals("https://play.google.com/store/apps/details?id=dev.kosuke.example", live.storeUrl)
        assertEquals(listOf(live), AuthorApp.live(listOf(live)))
    }

    @Test
    fun refusesAnythingThatIsNotAPlainPackageId() {
        for (bad in listOf("", "single", "1abc.def", "dev.kosuke.has space", "dev/kosuke/app", "dev.kosuke.é", "dev.kosuke.app?x=1", "dev..kosuke")) {
            assertNull(app(storePackageId = bad).storeUrl, bad)
            assertNull(app(packageName = bad).validPackageName, bad)
        }
    }

    @Test
    fun opensTheAppByItsReverseDomainPackageName() {
        assertEquals("dev.kosuke.example", app().validPackageName)
    }

    @Test
    fun aTapOpensTheInstalledAppElseItsStorePageElseNothing() {
        val live = app(storePackageId = "dev.kosuke.example")
        assertEquals(AuthorApp.Action.Open("dev.kosuke.example"), live.action(installed = true))
        assertEquals(
            AuthorApp.Action.Store("https://play.google.com/store/apps/details?id=dev.kosuke.example"),
            live.action(installed = false),
        )
        assertEquals(AuthorApp.Action.Nothing, app().action(installed = false))
        // Installed, but the package name is unusable and there is no store page: nothing.
        assertEquals(AuthorApp.Action.Nothing, app(packageName = "no way").action(installed = true))
    }

    @Test
    fun theTwoFixedAppsAreTheOnlyOnesAndTheirPackagesAreReverseDomain() {
        assertEquals(listOf("Routeline", "Mantissa"), AuthorApp.all.map { it.name })
        assertEquals(listOf("dev.kosuke.routeline", "dev.kosuke.mantissa"), AuthorApp.queryPackages)
        for (app in AuthorApp.all) {
            assertTrue(app.packageName.startsWith("dev.kosuke."), app.packageName)
        }
    }

    @Test
    fun nothingIsShownBeforeTheFirstSubmissions() {
        // When an app goes live on Google Play, set its storePackageId in AuthorApp.all and update this test.
        assertTrue(AuthorApp.live(AuthorApp.all).isEmpty())
    }
}
