package it.clubaudiolibro.myborsello.core

import kotlin.test.Test
import kotlin.test.assertEquals

class CategoriesTest {
    private val data = Dataset(
        categories = listOf("Spesa", "élite", "Fitness", "auto", "Zaino", "Bollette").mapIndexed { i, name ->
            Category(i + 1L, MovementType.OUT, name, "#FFB38A", i)
        } + Category(20, MovementType.IN, "Affitto", "#FFB38A", 0),
    )

    @Test
    fun ordineAlfabeticoSenzaBadareAMaiuscoleEAccenti() {
        assertEquals(
            listOf("auto", "Bollette", "élite", "Fitness", "Spesa", "Zaino"),
            data.categoriesOf(MovementType.OUT).map { it.name },
        )
        assertEquals(listOf("Affitto"), data.categoriesOf(MovementType.IN).map { it.name })
    }

    @Test
    fun laCategoriaGiaSceltaRestaLaPrimaCreata() {
        assertEquals("Spesa", data.defaultCategory(MovementType.OUT)?.name)
    }
}
