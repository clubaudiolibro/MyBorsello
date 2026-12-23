package it.clubaudiolibro.myborsello.core

/** Categorie del primo avvio e colori proposti. */
object Defaults {
    val palette = listOf(
        "#FFB38A", "#8FE0D0", "#5FA8D3", "#E9E3B4", "#B59AD6", "#6F8F94",
        "#F2A7C3", "#C9D3D3", "#F4D35E", "#9CC9FF", "#B7D97A", "#D98C7A",
    )

    private val expenses = listOf(
        "Spesa" to "#8FE0D0", "Casa" to "#FFB38A", "Bollette" to "#5FA8D3", "Trasporti" to "#E9E3B4",
        "Salute" to "#F2A7C3", "Famiglia" to "#B59AD6", "Svago" to "#6F8F94", "Altro" to "#C9D3D3",
    )
    private val incomes = listOf("Stipendio" to "#8FE0D0", "Rimborsi" to "#9CC9FF", "Altro" to "#C9D3D3")

    val categories: List<Category> =
        expenses.mapIndexed { i, (name, color) -> Category(i + 1L, MovementType.OUT, name, color, i) } +
            incomes.mapIndexed { i, (name, color) -> Category(expenses.size + i + 1L, MovementType.IN, name, color, i) }
}
