package com.marian1x.agesofsiege.engine

import com.marian1x.agesofsiege.core.BossKind

/** The figure of a great beast, made by tools/blender/figures.py. */
val BossKind.model: String
    get() = when (this) {
        BossKind.TROLL -> "beast_troll"
        BossKind.COLOSSUS -> "beast_colossus"
        BossKind.DRAGON -> "beast_dragon"
    }

/** How big it stands on the battlefield, where others have their Keep. */
val BossKind.size: Float
    get() = when (this) {
        BossKind.TROLL -> 3.3f
        BossKind.COLOSSUS -> 3.9f
        BossKind.DRAGON -> 3.7f
    }
