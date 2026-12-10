package com.example.kpkn.domain.biomechanics.kinematics

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** Punto 3D en metros (landmarks «world» de MediaPipe). */
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)

    fun dot(other: Vec3): Double = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3): Vec3 = Vec3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x,
    )

    fun norm(): Double = sqrt(x * x + y * y + z * z)
}

/** Ángulos 2D sobre puntos ya en unidades FH (con el aspecto corregido) y 3D en espacio «world». */
object Angles {
    /** Longitud por debajo de la cual un segmento se considera degenerado (dos puntos casi idénticos). */
    private const val MIN_SEGMENT_FH = 1e-9

    /**
     * Ángulo incluido en B: θ(A,B,C) = atan2(|BA×BC|, BA·BC), en grados, de 0 a 180.
     * NaN si A o C coinciden con B (no hay ángulo que medir).
     */
    fun included(a: Vec2, b: Vec2, c: Vec2): Double {
        val ba = a - b
        val bc = c - b
        if (ba.norm() < MIN_SEGMENT_FH || bc.norm() < MIN_SEGMENT_FH) return Double.NaN
        return Math.toDegrees(atan2(abs(ba.cross(bc)), ba.dot(bc)))
    }

    /**
     * Ángulo incluido 3D en B: θ(A,B,C) = atan2(|BA×BC|, BA·BC), en grados, de 0 a 180.
     * Invariante al ángulo azimutal de la cámara; devuelve NaN si algún segmento es degenerado.
     */
    fun included3d(a: Vec3, b: Vec3, c: Vec3): Double {
        val ba = a - b
        val bc = c - b
        if (ba.norm() < MIN_SEGMENT_FH || bc.norm() < MIN_SEGMENT_FH) return Double.NaN
        return Math.toDegrees(atan2(ba.cross(bc).norm(), ba.dot(bc)))
    }

    /**
     * Inclinación del tronco: τ = atan2(f·(X_S − X_H), Y_H − Y_S), en grados. 0 = vertical, + = hacia delante
     * (en el sentido [facing] del atleta, +1 o −1), 90 = tumbado con la cabeza hacia delante.
     * Y crece hacia abajo, así que con el atleta de pie Y_H − Y_S > 0.
     */
    fun trunkLean(shoulder: Vec2, hip: Vec2, facing: Int): Double {
        val f = if (facing >= 0) 1.0 else -1.0
        return Math.toDegrees(atan2(f * (shoulder.x - hip.x), hip.y - shoulder.y))
    }
}
