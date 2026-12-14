package com.example.game

import kotlin.math.ceil
import kotlin.math.floor

enum class CellType(val code: Int, val solid: Boolean, val halfHeight: Boolean = false) {
    ROAD(0, false),
    SKYSCRAPER(1, true),
    NEON_STORE(2, true),
    METRO_BANK(3, true),
    BARRICADE(4, true, halfHeight = true),
    FLARE_POST(5, true, halfHeight = true),
    SIDEWALK(6, false)
}

object CityMap {
    const val SIZE = 28

    // 28x28 Downtown City Center: wide North-South & East-West avenues for driving & firefights
    private val rawGrid = arrayOf(
        "1111111111110000111111111111",
        "1000000000000000000000000001",
        "1022200333000000002220033301",
        "1022200333000000002220033301",
        "1022200333000500002220033301",
        "1000000000000000000000000001",
        "1011100220000000000110022201",
        "1011100220040000400110022201",
        "1011100000000000000000000001",
        "1000000000000000000000000001",
        "1000040000000000000000400001",
        "1033000000000000000000003301",
        "0033000500000000000050003300",
        "0000000000000000000000000000",
        "0000000000000000000000000000",
        "0022000000000000000000002200",
        "1022000500000000000050002201",
        "1000000000000000000000000001",
        "1000040000000000000000400001",
        "1011100000000000000000000001",
        "1011100330040000400330011101",
        "1011100330000000000330011101",
        "1000000000000500000000000001",
        "1022200111000000001110022201",
        "1022200111000000001110022201",
        "1000000000000000000000000001",
        "1000000000000000000000000001",
        "1111111111110000111111111111"
    )

    private val grid: Array<IntArray> = Array(SIZE) { z ->
        IntArray(SIZE) { x ->
            val ch = rawGrid[z][x]
            if (x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1) 1 else (ch - '0')
        }
    }

    val spawnPoints = listOf(
        2.5f to 2.5f,
        25.5f to 2.5f,
        2.5f to 25.5f,
        25.5f to 25.5f,
        14.0f to 2.5f,
        14.0f to 25.5f,
        2.5f to 14.0f,
        25.5f to 14.0f
    )

    fun cellAt(gx: Int, gz: Int): CellType {
        if (gx < 0 || gz < 0 || gx >= SIZE || gz >= SIZE) return CellType.SKYSCRAPER
        val code = grid[gz][gx]
        return when (code) {
            1 -> CellType.SKYSCRAPER
            2 -> CellType.NEON_STORE
            3 -> CellType.METRO_BANK
            4 -> CellType.BARRICADE
            5 -> CellType.FLARE_POST
            else -> CellType.ROAD
        }
    }

    fun isSolid(gx: Int, gz: Int): Boolean = cellAt(gx, gz).solid

    fun isBlockedCircle(x: Float, z: Float, radius: Float): Boolean {
        val minX = floor((x - radius).toDouble()).toInt()
        val maxX = floor((x + radius).toDouble()).toInt()
        val minZ = floor((z - radius).toDouble()).toInt()
        val maxZ = floor((z + radius).toDouble()).toInt()
        for (gz in minZ..maxZ) {
            for (gx in minX..maxX) {
                if (isSolid(gx, gz)) {
                    val closestX = x.coerceIn(gx.toFloat(), (gx + 1).toFloat())
                    val closestZ = z.coerceIn(gz.toFloat(), (gz + 1).toFloat())
                    val dx = x - closestX
                    val dz = z - closestZ
                    if (dx * dx + dz * dz < radius * radius) return true
                }
            }
        }
        return false
    }

    fun moveWithCollision(x: Float, z: Float, dx: Float, dz: Float, radius: Float): Pair<Float, Float> {
        var nx = x
        var nz = z
        if (!isBlockedCircle(x + dx, z, radius)) {
            nx = x + dx
        }
        if (!isBlockedCircle(nx, z + dz, radius)) {
            nz = z + dz
        }
        return nx to nz
    }

    fun isMainAvenue(gx: Int, gz: Int): Boolean {
        return gx in 11..16 || gz in 11..16
    }

    fun storefrontLabel(gx: Int, gz: Int): String {
        val hash = (gx * 31 + gz * 17) and 3
        return when (hash) {
            0 -> "CITY BAR"
            1 -> "PHARMACY"
            2 -> "ARMORY"
            else -> "METRO 24H"
        }
    }
}
