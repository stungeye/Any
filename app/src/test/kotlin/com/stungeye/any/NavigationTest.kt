package com.stungeye.any

import androidx.navigation3.runtime.NavKey
import com.stungeye.any.apps.AppId
import com.stungeye.llm.ProviderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NavigationTest {

    @Test
    fun open_fromTheScreenOnTop_addsTheNewOne() {
        val backStack = mutableListOf<NavKey>(Main, Settings)

        backStack.open(from = Settings, to = EDIT)

        assertEquals(listOf(Main, Settings, EDIT), backStack)
    }

    // Two quick taps, on the same row or on two, before the first screen is shown.
    @Test
    fun open_fromAScreenNoLongerOnTop_doesNothing() {
        val backStack = mutableListOf<NavKey>(Main, Settings, EDIT)

        backStack.open(from = Settings, to = EditProvider.editing(ProviderId("p2")))

        assertEquals(listOf(Main, Settings, EDIT), backStack)
    }

    // A form that is still closing must never be reused.
    @Test
    fun eachOpening_ofTheSameProvider_isItsOwnScreen() {
        assertNotEquals(EditProvider.editing(ID), EditProvider.editing(ID))
    }

    // An app that is still closing must never be reused.
    @Test
    fun eachOpening_ofTheSameApp_isItsOwnScreen() {
        assertNotEquals(OpenApp.of(AppId("a1")), OpenApp.of(AppId("a1")))
    }

    // A New app screen that is still closing must never be reused.
    @Test
    fun eachOpening_ofNewApp_isItsOwnScreen() {
        assertNotEquals(NewApp.create(), NewApp.create())
    }

    // A change screen that is still closing must never be reused.
    @Test
    fun eachOpening_ofChangeApp_isItsOwnScreen() {
        val app = OpenApp.of(AppId("a1"))

        assertNotEquals(ChangeApp.of(app), ChangeApp.of(app))
    }

    // A form that is still closing must never be reused.
    @Test
    fun eachOpening_ofTheSharedRepo_isItsOwnScreen() {
        assertNotEquals(EditSharedRepo.create(), EditSharedRepo.create())
    }

    @Test
    fun replace_putsTheNewScreenInPlaceOfTheOld_soBackSkipsIt() {
        val newApp = NewApp.create()
        val app = OpenApp.of(AppId("a1"))
        val backStack = mutableListOf<NavKey>(Main, newApp)

        backStack.replace(newApp, app)

        assertEquals(listOf(Main, app), backStack)
    }

    // Such as a second Made after the screen already gave way.
    @Test
    fun replace_aScreenNoLongerOnTheStack_doesNothing() {
        val backStack = mutableListOf<NavKey>(Main, Settings)

        backStack.replace(NewApp.create(), OpenApp.of(AppId("a1")))

        assertEquals(listOf(Main, Settings), backStack)
    }

    @Test
    fun eachNewProvider_getsItsOwnId() {
        assertNotEquals(EditProvider.adding().id, EditProvider.adding().id)
    }

    @Test
    fun editing_keepsTheProvidersId() {
        assertEquals(ID, EditProvider.editing(ID).id)
    }

    private companion object {
        val ID = ProviderId("p1")
        val EDIT = EditProvider.editing(ID)
    }
}
