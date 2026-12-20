package com.lunavista.app

enum class SceneKind(val label: String) {
    BEACH("Beach"), LAKE("Lake"), DESERT("Desert"), FOREST("Forest"), CITY("City"),
    GARDEN("Garden"), MEADOW("Meadow"), ARCTIC("Arctic"),
    SAKURA("Sakura"), SHRINE("Shrine"), BAMBOO("Bamboo"), COAST("Coast");
    val hasWater get() = this == BEACH || this == LAKE || this == CITY || this == GARDEN ||
        this == SHRINE || this == COAST
    val landmarkLabel get() = when (this) {
        GARDEN -> "Pagoda and bridge"
        MEADOW -> "Windmills and fences"
        ARCTIC -> "Cabin"
        SAKURA -> "Lanterns and fences"
        SHRINE -> "Torii and lanterns"
        BAMBOO -> "Stone lanterns"
        COAST -> "Lighthouse and beacon"
        else -> null
    }
}

enum class TreeStyle(val label: String) {
    PALM("Palms"), SPRUCE("Spruce"), BROADLEAF("Broadleaf"),
    CACTUS("Cacti"), BLOSSOM("Cherry blossom"), FROST("Snowy firs"),
    MAPLE("Maples"), BAMBOO("Bamboo"), CLASSIC("Triangles"), NONE("Off")
}

enum class PeakStyle(val label: String) {
    ISLANDS("Islands"), ALPINE("Alpine"), ROLLING("Rolling hills"),
    MESAS("Mesas"), FUJI("Mount Fuji"), CLASSIC("Angular"), NONE("Off")
}

enum class StarStyle(val label: String) {
    GLINT("Sparkles"), DUST("Stardust"), DIAMOND("Diamonds"), CLASSIC("Pinpoints"), NONE("Off")
}

enum class CloudStyle(val label: String) {
    BILLOW("Billows"), WISP("Wisps"), CUTOUT("Cut paper"), CLASSIC("Feathered"), NONE("Off")
}

enum class SkyStyle(val label: String) {
    HALO("Halo"), SOFT("Soft glow"), STRIPES("Retro stripes"), NONE("Off")
}

enum class SkyPalette(val label: String) {
    BLUE("Coastal"), SOFT("Pastel"), AMBER("Amber"), SPRING("Spring"), CLASSIC("Original")
}

enum class WaterStyle(val label: String) {
    SWELL("Waves"), SILK("Glass"), INK("Brush strokes")
}

enum class DetailStyle(val label: String) {
    MEADOW("Wildflowers"), ROCK("Rocks"), SHELLS("Shells");

    fun available(scene: SceneKind) = this != SHELLS || scene == SceneKind.BEACH || scene == SceneKind.GARDEN
}

enum class AccentStyle(val label: String) {
    SAILBOAT("Sailboat"), BALLOON("Balloon"), BIRDS("Birds"),
    FIREFLIES("Fireflies"), PETALS("Petals"), WHITE_PETALS("White petals"), BUTTERFLIES("Butterflies"),
    METEORS("Shooting stars"), AURORA("Aurora"),
    TORO_NAGASHI("Tōrō nagashi"), SKY_LANTERNS("Sky lanterns");

    fun available(scene: SceneKind) = when (this) {
        SAILBOAT, TORO_NAGASHI -> scene.hasWater
        else -> true
    }
}

data class Art(
    val trees: TreeStyle,
    val peaks: PeakStyle,
    val stars: StarStyle,
    val clouds: CloudStyle,
    val sky: SkyStyle,
    val water: WaterStyle,
    val details: Set<DetailStyle>,
    val accents: Set<AccentStyle> = emptySet(),
    val palette: SkyPalette = SkyPalette.BLUE,
    val landmarks: Boolean = true
) {
    // Assign one detail per anchor so mixing types preserves density and avoids overlap.
    fun detailAt(index: Int, beach: Boolean = false): DetailStyle? {
        val count = if (beach && DetailStyle.SHELLS in details) details.size - 1 else details.size
        if (count == 0) return null
        var slot = index % count
        val choices = DetailStyle.entries
        for (i in choices.indices) {
            val kind = choices[i]
            if (beach && kind == DetailStyle.SHELLS) continue
            if (kind in details && slot-- == 0) return kind
        }
        return null
    }
}

enum class Look(val label: String) {
    SIGNATURE("Signature"), SOFT("Soft"), GRAPHIC("Graphic");

    fun art(scene: SceneKind): Art = catalog.getValue(scene).getValue(this)

    companion object {
        // Keep the landscape recognizable across looks. The variant layers use
        // the same choices as the editor, including the scene's own vegetation.
        private val catalog = SceneKind.entries.associateWith { scene ->
            val signature = signature(scene)
            val soft = signature.copy(stars = StarStyle.DUST, clouds = CloudStyle.WISP,
                sky = SkyStyle.SOFT, water = WaterStyle.SILK, palette = SkyPalette.SOFT)
            val graphic = signature.copy(stars = StarStyle.DIAMOND, clouds = CloudStyle.CUTOUT,
                sky = SkyStyle.STRIPES, water = if (scene.hasWater) WaterStyle.INK else signature.water,
                palette = SkyPalette.AMBER)
            mapOf(
                SIGNATURE to signature,
                SOFT to when (scene) {
                    SceneKind.LAKE, SceneKind.FOREST -> soft.copy(trees = TreeStyle.BROADLEAF,
                        peaks = PeakStyle.ROLLING, accents = setOf(AccentStyle.FIREFLIES))
                    SceneKind.DESERT -> soft.copy(peaks = PeakStyle.NONE, accents = setOf(AccentStyle.METEORS))
                    SceneKind.CITY -> soft.copy(accents = setOf(AccentStyle.BIRDS))
                    SceneKind.MEADOW -> soft.copy(accents = setOf(AccentStyle.BUTTERFLIES, AccentStyle.FIREFLIES))
                    SceneKind.GARDEN, SceneKind.SAKURA -> soft.copy(accents =
                        setOf(AccentStyle.WHITE_PETALS, AccentStyle.FIREFLIES))
                    SceneKind.SHRINE -> soft.copy(trees = TreeStyle.BLOSSOM, accents = setOf(AccentStyle.PETALS))
                    SceneKind.BAMBOO -> soft.copy(accents = setOf(AccentStyle.FIREFLIES, AccentStyle.WHITE_PETALS))
                    SceneKind.COAST, SceneKind.BEACH -> soft.copy(accents = setOf(AccentStyle.SAILBOAT))
                    SceneKind.ARCTIC -> soft.copy(accents = setOf(AccentStyle.AURORA))
                },
                GRAPHIC to when (scene) {
                    SceneKind.LAKE, SceneKind.FOREST -> graphic.copy(trees = TreeStyle.CLASSIC,
                        peaks = PeakStyle.CLASSIC, details = setOf(DetailStyle.ROCK))
                    SceneKind.BEACH, SceneKind.COAST -> graphic.copy(accents = setOf(AccentStyle.BIRDS))
                    SceneKind.DESERT -> graphic.copy(accents = setOf(AccentStyle.METEORS))
                    SceneKind.CITY -> graphic.copy(peaks = PeakStyle.NONE)
                    SceneKind.MEADOW -> graphic.copy(accents = setOf(AccentStyle.BALLOON, AccentStyle.BIRDS))
                    SceneKind.GARDEN -> graphic.copy(trees = TreeStyle.MAPLE, peaks = PeakStyle.FUJI,
                        accents = setOf(AccentStyle.BIRDS))
                    SceneKind.SAKURA -> graphic.copy(accents = setOf(AccentStyle.WHITE_PETALS))
                    SceneKind.SHRINE -> graphic.copy(peaks = PeakStyle.NONE)
                    SceneKind.BAMBOO -> graphic.copy(accents = setOf(AccentStyle.BUTTERFLIES))
                    SceneKind.ARCTIC -> graphic.copy(palette = SkyPalette.BLUE, peaks = PeakStyle.CLASSIC)
                }
            )
        }

        private fun signature(scene: SceneKind): Art {
            fun landscape(trees: TreeStyle, peaks: PeakStyle, vararg accents: AccentStyle,
                          detail: DetailStyle? = DetailStyle.MEADOW,
                          clouds: CloudStyle = CloudStyle.BILLOW,
                          water: WaterStyle = WaterStyle.SILK,
                          palette: SkyPalette = SkyPalette.BLUE) =
                Art(trees, peaks, StarStyle.GLINT, clouds, SkyStyle.HALO, water,
                    setOfNotNull(detail), accents.toSet(), palette)
            return when (scene) {
                SceneKind.BEACH -> landscape(TreeStyle.PALM, PeakStyle.ISLANDS, AccentStyle.SAILBOAT,
                    detail = DetailStyle.SHELLS, water = WaterStyle.SWELL)
                SceneKind.LAKE -> landscape(TreeStyle.SPRUCE, PeakStyle.ALPINE, AccentStyle.BIRDS)
                SceneKind.DESERT -> landscape(TreeStyle.CACTUS, PeakStyle.MESAS, AccentStyle.BALLOON,
                    detail = DetailStyle.ROCK)
                SceneKind.FOREST -> landscape(TreeStyle.SPRUCE, PeakStyle.ROLLING, AccentStyle.FIREFLIES,
                    clouds = CloudStyle.WISP)
                SceneKind.CITY -> landscape(TreeStyle.BROADLEAF, PeakStyle.ROLLING, detail = null)
                SceneKind.GARDEN -> landscape(TreeStyle.BLOSSOM, PeakStyle.ROLLING,
                    AccentStyle.PETALS, AccentStyle.FIREFLIES)
                SceneKind.MEADOW -> landscape(TreeStyle.BROADLEAF, PeakStyle.ROLLING,
                    AccentStyle.BIRDS, AccentStyle.BUTTERFLIES)
                SceneKind.ARCTIC -> landscape(TreeStyle.FROST, PeakStyle.ALPINE,
                    AccentStyle.AURORA, AccentStyle.METEORS, detail = DetailStyle.ROCK)
                SceneKind.SAKURA -> landscape(TreeStyle.BLOSSOM, PeakStyle.FUJI, AccentStyle.PETALS,
                    AccentStyle.WHITE_PETALS, clouds = CloudStyle.WISP, palette = SkyPalette.SPRING)
                SceneKind.SHRINE -> landscape(TreeStyle.MAPLE, PeakStyle.ISLANDS, AccentStyle.BIRDS,
                    detail = DetailStyle.ROCK)
                SceneKind.BAMBOO -> landscape(TreeStyle.BAMBOO, PeakStyle.ROLLING, AccentStyle.FIREFLIES,
                    detail = DetailStyle.ROCK, palette = SkyPalette.SPRING)
                SceneKind.COAST -> landscape(TreeStyle.SPRUCE, PeakStyle.ISLANDS, AccentStyle.BIRDS,
                    detail = DetailStyle.ROCK, water = WaterStyle.SWELL)
            }
        }
    }
}
