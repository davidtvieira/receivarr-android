package tv.receivarr.app.ui

import tv.receivarr.app.core.screen.GuideViewModel
import tv.receivarr.app.core.screen.ExploreViewModel
import tv.receivarr.app.core.screen.HomeViewModel
import tv.receivarr.app.core.screen.Hero
import tv.receivarr.app.core.screen.SearchViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.app.core.data.ChannelFilter
import tv.receivarr.app.support.AppTest

/** What Home, Explore, the Guide and Search show for the same guide. */
class BrowseTest : AppTest() {

    /** A screen's state once it matches [ready]; collected as a screen would. */
    private fun <T> shown(flow: StateFlow<T>, ready: (T) -> Boolean): T {
        val job: Job = CoroutineScope(app.scope.coroutineContext).launch { flow.collect {} }
        waitFor("the screen's state") { ready(flow.value) }
        return flow.value.also { job.cancel() }
    }

    @Test fun `Home leads with what is on the favourite category`() {
        server.profile = """{"favs":[],"favCats":["News"]}"""
        signIn()
        waitFor { app.user.profile.favCats == listOf("News") }
        val ui = shown(HomeViewModel(app.tv, app.user).ui) { !it.loading }
        assertEquals("Evening News", (ui.hero as Hero.Show).airing.programme.title)
        assertEquals(listOf("Evening News", "Live Derby"), ui.onNow.map { it.programme.title })
        assertEquals(listOf("Match Analysis"), ui.comingUp.map { it.programme.title })
    }

    @Test fun `with no favourite category, Home puts favourite channels first`() {
        server.profile = """{"favs":["2"],"favCats":[]}"""
        signIn()
        waitFor { app.user.profile.favs == listOf("2") }
        val ui = shown(HomeViewModel(app.tv, app.user).ui) { !it.loading }
        assertEquals("2", ui.onNow.first().channel.id)
    }

    @Test fun `Explore has a row per category, favourites first, then A to Z`() {
        server.profile = """{"favs":[],"favCats":["Talk"]}"""
        signIn()
        waitFor { app.user.profile.favCats == listOf("Talk") }
        val ui = shown(ExploreViewModel(app.tv, app.user).ui) { !it.loading }
        assertEquals(listOf("Talk", "Football", "News"), ui.rows.map { it.name })
        assertTrue(ui.rows.first().favourite)
        assertEquals("ended programmes are left out", listOf("Live Derby"), ui.rows[1].items.map { it.programme.title })
    }

    @Test fun `the Guide filters by group and search, accents aside`() {
        signIn()
        val vm = GuideViewModel(app.tv, app.user, app.browse)
        assertEquals(listOf("1", "2", "3"), shown(vm.ui) { it.channels.isNotEmpty() }.channels.map { it.id })
        vm.select(ChannelFilter.Group("2"))
        assertEquals(listOf("2", "3"), shown(vm.ui) { it.channels.size == 2 }.channels.map { it.id })
        vm.query.value = "musica"
        assertEquals(listOf("3"), shown(vm.ui) { it.channels.size == 1 }.channels.map { it.id })
        vm.select(ChannelFilter.All)
        vm.query.value = "derby"
        val found = shown(vm.ui) { it.matches.size == 2 }
        assertEquals(listOf("1"), found.channels.map { it.id })
    }

    @Test fun `the Guide can show only the favourites`() {
        signIn()
        app.user.toggleFavourite("2")
        app.browse.set(ChannelFilter.Favourites)
        val ui = shown(GuideViewModel(app.tv, app.user, app.browse).ui) { it.channels.size == 1 }
        assertEquals("2", ui.channels.single().id)
    }

    @Test fun `Search finds channels, what is on, what is next and what can be replayed`() {
        signIn()
        val vm = SearchViewModel(app.tv, app.user, app.settings, catchup = true)
        vm.query.value = "derby"
        val ui = shown(vm.ui) { it.onNow.isNotEmpty() }
        assertEquals("Live Derby", ui.onNow.single().programme.title)
        assertEquals("Yesterday's Derby", ui.earlier.single().programme.title)
        vm.query.value = "news"
        assertEquals(listOf("News 24"), shown(vm.ui) { it.query == "news" }.channels.map { it.name })
        vm.query.value = "zzz"
        assertTrue(shown(vm.ui) { it.query == "zzz" }.nothingFound)
    }

    @Test fun `Search can keep to favourites and leaves replays out without catch-up`() {
        signIn()
        val vm = SearchViewModel(app.tv, app.user, app.settings, catchup = false)
        vm.query.value = "derby"
        assertTrue(shown(vm.ui) { it.onNow.isNotEmpty() }.earlier.isEmpty())
        vm.favouritesOnly.value = true
        assertTrue(shown(vm.ui) { it.favouritesOnly }.onNow.isEmpty())
    }

    @Test fun `Home welcomes a guide with nothing on`() {
        signIn()
        val ui = shown(HomeViewModel(app.tv, app.user).ui) { !it.loading }
        assertNull(ui.onNow.firstOrNull { it.channel.id == "3" })
    }
}
