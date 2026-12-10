package fr.librexperia.launcher.data

/** Modules du centre de contrôle, avec leur taille en cases d'une grille de 4 colonnes. */
enum class CcModule(val label: String, val w: Int, val h: Int) {
    Connectivity("Connexions", 2, 2),
    Media("Lecture en cours", 2, 2),
    Toggles("Rotation, silencieux et Concentration", 2, 2),
    Brightness("Luminosité", 1, 2),
    Volume("Volume", 1, 2),
    Flashlight("Lampe", 1, 1),
    Camera("Appareil photo", 1, 1),
    Timer("Minuteur", 1, 1),
    Calculator("Calculatrice", 1, 1),
    Alarm("Alarme", 1, 1),
    BatterySaver("Économie d'énergie", 1, 1),
    Display("Affichage", 1, 1),
    Accessibility("Accessibilité", 1, 1),
}

data class CcPlacement(val module: CcModule, val col: Int, val row: Int)

/** Disposition iOS : premier emplacement libre, ligne par ligne, dans l'ordre choisi. */
object ControlCenterLayout {
    const val COLUMNS = 4

    val DEFAULT: List<CcModule> = listOf(
        CcModule.Connectivity, CcModule.Media, CcModule.Toggles, CcModule.Brightness, CcModule.Volume,
        CcModule.Flashlight, CcModule.Camera, CcModule.Timer, CcModule.Calculator,
    )

    fun pack(modules: List<CcModule>): List<CcPlacement> {
        val taken = ArrayList<BooleanArray>()
        fun free(c: Int, r: Int) = r >= taken.size || !taken[r][c]
        val out = ArrayList<CcPlacement>(modules.size)
        for (m in modules) {
            var row = 0
            search@ while (true) {
                for (col in 0..COLUMNS - m.w) {
                    if ((0 until m.h).all { dy -> (0 until m.w).all { dx -> free(col + dx, row + dy) } }) {
                        while (taken.size < row + m.h) taken.add(BooleanArray(COLUMNS))
                        for (dy in 0 until m.h) for (dx in 0 until m.w) taken[row + dy][col + dx] = true
                        out.add(CcPlacement(m, col, row))
                        break@search
                    }
                }
                row++
            }
        }
        return out
    }

    fun rows(placements: List<CcPlacement>): Int = placements.maxOfOrNull { it.row + it.module.h } ?: 0

    /** Module qui occupe la case, ou null. */
    fun at(placements: List<CcPlacement>, col: Int, row: Int): CcModule? = placements.firstOrNull {
        col in it.col until it.col + it.module.w && row in it.row until it.row + it.module.h
    }?.module

    /** Déplace [module] à la place de [target] dans l'ordre. */
    fun move(order: List<CcModule>, module: CcModule, target: CcModule): List<CcModule> {
        if (module == target || module !in order || target !in order) return order
        val list = order.toMutableList()
        val to = list.indexOf(target)
        list.remove(module)
        list.add(to, module)
        return list
    }

    fun encode(order: List<CcModule>): String = order.joinToString(",") { it.name }

    /** Valeur stockée (ou importée) : noms inconnus et doublons ignorés. */
    fun decode(s: String?): List<CcModule> {
        if (s == null) return DEFAULT
        if (s.isBlank()) return emptyList()
        return s.split(',').mapNotNull { n -> CcModule.entries.firstOrNull { it.name == n.trim() } }.distinct()
    }
}
