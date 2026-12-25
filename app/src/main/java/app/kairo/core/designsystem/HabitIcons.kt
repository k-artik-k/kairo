package app.kairo.core.designsystem

import androidx.annotation.DrawableRes
import app.kairo.R

data class HabitIconSpec(
    val id: String,
    val label: String,
    @param:DrawableRes val drawableRes: Int
)

object HabitIcons {
    val all: List<HabitIconSpec> = listOf(
        HabitIconSpec("dumbbell", "Strength", R.drawable.ic_habit_dumbbell),
        HabitIconSpec("runner", "Run", R.drawable.ic_habit_runner),
        HabitIconSpec("book", "Read", R.drawable.ic_habit_book),
        HabitIconSpec("lotus", "Meditate", R.drawable.ic_habit_lotus),
        HabitIconSpec("drop", "Hydrate", R.drawable.ic_habit_drop),
        HabitIconSpec("moon", "Sleep", R.drawable.ic_habit_moon),
        HabitIconSpec("sun", "Morning", R.drawable.ic_habit_sun),
        HabitIconSpec("flame", "Focus", R.drawable.ic_habit_flame),
        HabitIconSpec("pen", "Journal", R.drawable.ic_habit_pen),
        HabitIconSpec("leaf", "Greens", R.drawable.ic_habit_leaf),
        HabitIconSpec("heart", "Health", R.drawable.ic_habit_heart),
        HabitIconSpec("code", "Code", R.drawable.ic_habit_code),
        HabitIconSpec("music", "Music", R.drawable.ic_habit_music),
        HabitIconSpec("pill", "Vitamins", R.drawable.ic_habit_pill),
        HabitIconSpec("walk", "Walk", R.drawable.ic_habit_walk),
        HabitIconSpec("clean", "Tidy", R.drawable.ic_habit_clean),
        HabitIconSpec("clock", "Timebox", R.drawable.ic_habit_clock),
        HabitIconSpec("coin", "Save", R.drawable.ic_habit_coin),
        HabitIconSpec("brain", "Learn", R.drawable.ic_habit_brain),
        HabitIconSpec("noscreen", "Unplug", R.drawable.ic_habit_noscreen),
        HabitIconSpec("cup", "Tea", R.drawable.ic_habit_cup),
        HabitIconSpec("bike", "Cycle", R.drawable.ic_habit_bike),
        HabitIconSpec("camera", "Create", R.drawable.ic_habit_camera),
        HabitIconSpec("compass", "Plan", R.drawable.ic_habit_compass)
    )

    private val byId: Map<String, HabitIconSpec> = all.associateBy { it.id }

    fun find(id: String): HabitIconSpec = byId[id] ?: all.first()

    @DrawableRes
    fun drawableFor(id: String): Int = find(id).drawableRes
}
