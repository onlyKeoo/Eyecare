package com.java.myapplication

import com.java.myapplication.data.BottomBarStyle
import com.java.myapplication.data.resolveBottomBarStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class BottomBarStyleTest {
    @Test
    fun `unrelated settings and clean storage do not imply a legacy glass bar`() {
        assertEquals(BottomBarStyle.DEFAULT, resolveBottomBarStyle(emptyMap<String, Any>()))
        assertEquals(BottomBarStyle.DEFAULT, resolveBottomBarStyle(mapOf("work_minutes" to 30)))
    }

    @Test
    fun `the saved legacy switches reproduce fixed and both floating modes`() {
        assertEquals(BottomBarStyle.DEFAULT, legacy(floating = false, blur = false))
        assertEquals(BottomBarStyle.DEFAULT, legacy(floating = false, blur = true))
        assertEquals(BottomBarStyle.OS3, legacy(floating = true, blur = false))
        assertEquals(BottomBarStyle.OS4, legacy(floating = true, blur = true))
    }

    @Test
    fun `when only one legacy switch was stored the other keeps its old default`() {
        assertEquals(BottomBarStyle.DEFAULT, resolveBottomBarStyle(mapOf("floating_bottom_bar" to false)))
        assertEquals(BottomBarStyle.OS4, resolveBottomBarStyle(mapOf("floating_bottom_bar" to true)))
        assertEquals(BottomBarStyle.OS4, resolveBottomBarStyle(mapOf("blur_bottom_bar" to true)))
        assertEquals(BottomBarStyle.OS3, resolveBottomBarStyle(mapOf("blur_bottom_bar" to false)))
    }

    @Test
    fun `every persisted style takes precedence over legacy switches even with glass off`() {
        val choices = mapOf(
            "default" to BottomBarStyle.DEFAULT,
            "os3" to BottomBarStyle.OS3,
            "os4" to BottomBarStyle.OS4,
            "liquid_glass" to BottomBarStyle.LIQUID_GLASS,
        )
        for ((key, style) in choices) {
            assertEquals(key, style.storageKey)
            assertEquals(style, resolveBottomBarStyle(mapOf("bottom_bar_style" to key)))
            assertEquals(style, legacy(floating = false, blur = false, style = key))
            assertEquals(style, legacy(floating = true, blur = true, style = key))
        }
    }

    @Test
    fun `unknown or malformed saved choices fall back to fixed without reviving older preferences`() {
        assertEquals(BottomBarStyle.DEFAULT, legacy(floating = true, blur = true, style = "future"))
        assertEquals(
            BottomBarStyle.DEFAULT,
            resolveBottomBarStyle(mapOf("bottom_bar_style" to true, "floating_bottom_bar" to true)),
        )
    }

    private fun legacy(floating: Boolean, blur: Boolean, style: String? = null): BottomBarStyle {
        val prefs = mutableMapOf<String, Any>("floating_bottom_bar" to floating, "blur_bottom_bar" to blur)
        if (style != null) prefs["bottom_bar_style"] = style
        return resolveBottomBarStyle(prefs)
    }
}
