package com.kertasgrafit.model

import androidx.compose.ui.graphics.Color

enum class BookType(val id: String) {
    SPIRAL("spiral"),
    LEATHER("leather"),
    SKETCHBOOK("sketchbook"),
    POCKET("pocket");

    companion object {
        fun fromId(id: String): BookType = entries.firstOrNull { it.id == id } ?: LEATHER
    }
}

enum class PaperType(val id: String, val label: String) {
    LINED("lined", "Bergaris"),
    GRID("grid", "Kotak-kotak"),
    DOT("dot", "Titik-titik"),
    BLANK("blank", "Polos");

    companion object {
        fun fromId(id: String): PaperType = entries.firstOrNull { it.id == id } ?: LINED
    }
}

enum class PaperTone(val id: String, val label: String) {
    CREAM("cream", "Krem Vintage"),
    WHITE("white", "Putih Bersih");

    companion object {
        fun fromId(id: String): PaperTone = entries.firstOrNull { it.id == id } ?: CREAM
    }
}

enum class PencilGrade(
    val id: String,
    val opacity: Float,
    val widthMultiplier: Float,
    val grainDensity: Float
) {
    G_2H("2H", 0.34f, 0.75f, 0.65f),
    HB("HB", 0.56f, 1.0f, 0.8f),
    G_2B("2B", 0.76f, 1.24f, 0.92f),
    G_4B("4B", 0.92f, 1.5f, 1.0f);

    companion object {
        fun fromId(id: String): PencilGrade = entries.firstOrNull { it.id == id } ?: HB
    }
}

enum class ToolType(val id: String) {
    PENCIL("pencil"),
    ERASER("eraser"),
    CAMERA("camera")
}

enum class PageMode(val id: String) {
    DOUBLE("double"),
    SINGLE("single")
}

enum class TimeOfDay(val id: String) {
    DAY("day"),
    NIGHT("night")
}

data class BookSpec(
    val type: BookType,
    val label: String,
    val pageW: Float,
    val pageH: Float,
    val coverMarginX: Float,
    val coverMarginY: Float,
    val coverThickness: Float,
    val totalStackThickness: Float,
    val canvasW: Int,
    val canvasH: Int,
    val coverColorHex: Int,
    val spineColorHex: Int,
    val accentColorHex: Int,
    val defaultPaper: PaperType,
    val defaultTone: PaperTone
)

data class PencilSwatch(
    val hex: String,
    val argb: Int,
    val color: Color,
    val label: String
)

val PENCIL_SWATCHES = listOf(
    PencilSwatch("#262422", 0xFF262422.toInt(), Color(0xFF262422), "Grafit Klasik"),
    PencilSwatch("#1D4ED8", 0xFF1D4ED8.toInt(), Color(0xFF1D4ED8), "Biru Tinta"),
    PencilSwatch("#B91C1C", 0xFFB91C1C.toInt(), Color(0xFFB91C1C), "Merah Marun"),
    PencilSwatch("#15803D", 0xFF15803D.toInt(), Color(0xFF15803D), "Hijau Pinus"),
    PencilSwatch("#7C2D12", 0xFF7C2D12.toInt(), Color(0xFF7C2D12), "Cokelat Sepia"),
    PencilSwatch("#6D28D9", 0xFF6D28D9.toInt(), Color(0xFF6D28D9), "Ungu Plum")
)

data class CornerNavPositions(
    val prevX: Float = -100f,
    val prevY: Float = -100f,
    val nextX: Float = -100f,
    val nextY: Float = -100f,
    val valid: Boolean = false
)

data class AppUiState(
    val bookType: BookType = BookType.LEATHER,
    val paperType: PaperType = PaperType.LINED,
    val paperTone: PaperTone = PaperTone.CREAM,
    val pageMode: PageMode = PageMode.DOUBLE,
    val spreadIndex: Int = 0,
    val singlePageIndex: Int = 0,
    val totalSpreads: Int = 8,
    val isOpen: Boolean = true,
    val isFlipping: Boolean = false,
    val tool: ToolType = ToolType.PENCIL,
    val showHandPencil: Boolean = true,
    val pencilGrade: PencilGrade = PencilGrade.HB,
    val pencilColorHex: String = "#262422",
    val pencilColorArgb: Int = 0xFF262422.toInt(),
    val brushSize: Float = 4.5f,
    val muted: Boolean = false,
    val zenMode: Boolean = false,
    val windowOpen: Boolean = false,
    val ambientEnabled: Boolean = false,
    val deskLampOn: Boolean = false,
    val timeOfDay: TimeOfDay = TimeOfDay.DAY,
    val showToolPopover: Boolean = false,
    val showCamPopover: Boolean = false,
    val showBookPicker: Boolean = false,
    val toastMessage: String? = null,
    val toastId: Long = 0L,
    val cornerNav: CornerNavPositions = CornerNavPositions()
) {
    val totalPages: Int get() = totalSpreads * 2

    val pageCounterText: String
        get() = if (pageMode == PageMode.SINGLE) {
            "Hal. ${singlePageIndex + 1} / $totalPages"
        } else {
            val left = spreadIndex * 2 + 1
            val right = spreadIndex * 2 + 2
            "Hal. $left\u2013$right / $totalPages"
        }

    val canFlipPrev: Boolean
        get() = isOpen && !isFlipping && if (pageMode == PageMode.SINGLE) singlePageIndex > 0 else spreadIndex > 0

    val canFlipNext: Boolean
        get() = isOpen && !isFlipping && if (pageMode == PageMode.SINGLE) singlePageIndex < totalPages - 1 else spreadIndex < totalSpreads - 1
}
