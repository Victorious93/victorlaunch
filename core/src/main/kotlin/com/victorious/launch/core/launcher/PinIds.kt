package com.victorious.launch.core.launcher

/**
 * What a home or dock pin stores to find its app again. A personal app is its package name, as
 * before, so existing layouts keep working. A work-profile (Island) app adds the profile's user
 * serial, because the same package can exist in both profiles and a package name alone was
 * looked up only among personal apps, so Island pins never showed.
 */
object PinIds {
    private const val WORK = "@work"

    fun of(packageName: String, isWorkProfile: Boolean, userSerial: Long): String =
        if (isWorkProfile) "$packageName$WORK$userSerial" else packageName

    fun packageOf(pinId: String): String = pinId.substringBefore(WORK)

    fun isWork(pinId: String): Boolean = WORK in pinId
}
