package com.nuvio.app.nawflix

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LetterboxdAndSagaTest {
    @Test
    fun readsTheExportWithCommasAndQuotes() {
        val csv = "\uFEFFDate,Name,Year,Letterboxd URI\r\n" +
            "2024-01-02,\"Monsters, Inc.\",2001,https://boxd.it/a\r\n" +
            "2024-01-03,\"The \"\"Burbs\",1989,https://boxd.it/b\r\n"
        assertEquals(
            listOf(LetterboxdFilm("Monsters, Inc.", "2001"), LetterboxdFilm("The \"Burbs", "1989")),
            LetterboxdExport.films(csv),
        )
    }

    @Test
    fun anotherFileGivesNothing() {
        assertTrue(LetterboxdExport.films("a,b\n1,2\n").isEmpty())
    }

    @Test
    fun starWarsHasTwoOrdersOfTheSameFilms() {
        val saga = Sagas.of("tt0076759")!!
        assertEquals(2, saga.orders.size)
        assertEquals("tt0076759", saga.orders[0].films.first().id)
        assertEquals("tt0120915", saga.orders[1].films.first().id)
        assertEquals(saga.orders[0].films.toSet(), saga.orders[1].films.toSet())
    }

    @Test
    fun theMarvelFilmsComeInTwoOrders() {
        val ironMan2 = Sagas.of("tt1228705")!!
        assertEquals("Marvel (MCU)", ironMan2.name)
        // Endgame, Thunderbolts*
        assertEquals(ironMan2, Sagas.of("tt4154796"))
        assertEquals(ironMan2, Sagas.of("tt20969586"))
        assertEquals("Iron Man", ironMan2.orders[0].films.first().name)
        assertEquals("Captain America : First Avenger", ironMan2.orders[1].films.first().name)
    }

    @Test
    fun everyOrderHoldsTheSameFilms() = Sagas.all.forEach { saga ->
        saga.orders.forEach { order ->
            assertEquals(saga.orders[0].films.size, order.films.size, saga.name)
            assertEquals(saga.orders[0].films.toSet(), order.films.toSet(), saga.name)
        }
    }

    @Test
    fun noFilmIsTwiceInTheSagas() {
        val ids = Sagas.all.flatMap { it.orders.first().films }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertNull(Sagas.of("tt0000000"))
    }
}
