package app.kairo.navigation

sealed interface KairoRoute {
    data object Today : KairoRoute
    data object Habits : KairoRoute
    data object Insights : KairoRoute
    data object History : KairoRoute
    data class HabitDetails(val habitId: String) : KairoRoute
    data class HabitEditor(val habitId: String? = null, val presetKey: String? = null) : KairoRoute
    data class WidgetStudio(val habitId: String? = null) : KairoRoute
    data object Settings : KairoRoute
}

enum class TopLevelTab(val label: String) {
    TODAY("Today"),
    HABITS("Habits"),
    INSIGHTS("Insights"),
    HISTORY("History")
}
