/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.theme.custom

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatActivity
import me.zhanghai.android.files.R
import me.zhanghai.android.files.compat.recreateCompat
import me.zhanghai.android.files.compat.setThemeCompat
import me.zhanghai.android.files.compat.themeResIdCompat
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.theme.night.NightModeHelper
import me.zhanghai.android.files.util.SimpleActivityLifecycleCallbacks
import me.zhanghai.android.files.util.valueCompat

object CustomThemeHelper {
    private val activityBaseThemes = mutableMapOf<Activity, Int>()
    private val activityBackgroundColors = mutableMapOf<Activity, String>()

    fun initialize(application: Application) {
        application.registerActivityLifecycleCallbacks(object : SimpleActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                check(activityBaseThemes.containsKey(activity)) {
                    "Activity must extend AppActivity: $activity"
                }
            }

            override fun onActivityDestroyed(activity: Activity) {
                activityBaseThemes.remove(activity)
                activityBackgroundColors.remove(activity)
            }
        })
    }

    fun apply(activity: Activity) {
        val baseThemeRes = activity.themeResIdCompat
        activityBaseThemes[activity] = baseThemeRes
        val customThemeRes = getCustomThemeRes(baseThemeRes, activity)
        activity.setThemeCompat(customThemeRes)
        activityBackgroundColors[activity] = Settings.BACKGROUND_COLOR.valueCompat
        applyPinchyTheme(baseThemeRes, activity)
    }

    // Pinchy: the rounded font everywhere and the selected full-screen background.
    private fun applyPinchyTheme(@StyleRes baseThemeRes: Int, activity: Activity) {
        activity.theme.applyStyle(R.style.ThemeOverlay_Pinchy, true)
        val themeName = activity.resources.getResourceEntryName(baseThemeRes)
        // Dialog screens stay see-through, and picture and video viewers stay black.
        val isFullScreen = "Translucent" !in themeName && "Immersive" !in themeName
        val color = Settings.BACKGROUND_COLOR.valueCompat
        if (isFullScreen && !Settings.BLACK_NIGHT_MODE.valueCompat && color == "system") {
            // Do not inherit the gradient or its fixed text/app-bar colors in system mode.
            activity.theme.applyStyle(R.style.ThemeOverlay_Pinchy_Background_System, true)
        } else if (isFullScreen && !Settings.BLACK_NIGHT_MODE.valueCompat && color != "theme") {
            activity.theme.applyStyle(R.style.ThemeOverlay_Pinchy_Background, true)
            val solidOverlay = when (color) {
                "gray" -> R.style.ThemeOverlay_Pinchy_Background_Gray
                "blue" -> R.style.ThemeOverlay_Pinchy_Background_Blue
                "mauve" -> R.style.ThemeOverlay_Pinchy_Background_Mauve
                "green" -> R.style.ThemeOverlay_Pinchy_Background_Green
                "sand" -> R.style.ThemeOverlay_Pinchy_Background_Sand
                else -> 0
            }
            if (solidOverlay != 0) activity.theme.applyStyle(solidOverlay, true)
        }
    }

    // Recreate each existing window only on an actual change, including both file panes.
    fun syncBackgroundColor() {
        val color = Settings.BACKGROUND_COLOR.valueCompat
        for ((activity, oldColor) in activityBackgroundColors.toMap()) {
            if (oldColor == color || activity.isFinishing || activity.isDestroyed) continue
            activityBackgroundColors[activity] = color
            if (activity is OnThemeChangedListener) {
                activity.onThemeChanged(activity.themeResIdCompat)
            } else {
                activity.recreateCompat()
            }
        }
    }

    fun sync() {
        for ((activity, baseThemeRes) in activityBaseThemes) {
            val currentThemeRes = activity.themeResIdCompat
            val customThemeRes = getCustomThemeRes(baseThemeRes, activity)
            if (currentThemeRes != customThemeRes) {
                // Ignore ".Black" theme changes when not in night mode.
                if (!NightModeHelper.isInNightMode(activity as AppCompatActivity)
                    && isBlackThemeChange(currentThemeRes, customThemeRes, activity)) {
                    continue
                }
                if (activity is OnThemeChangedListener) {
                    (activity as OnThemeChangedListener).onThemeChanged(customThemeRes)
                } else {
                    activity.recreateCompat()
                }
            }
        }
    }

    private fun getCustomThemeRes(@StyleRes baseThemeRes: Int, context: Context): Int {
        val resources = context.resources
        val baseThemeName = resources.getResourceName(baseThemeRes)
        val customThemeName = if (Settings.MATERIAL_DESIGN_3.valueCompat) {
            val defaultThemeName = resources.getResourceEntryName(R.style.Theme_MaterialFiles)
            val material3ThemeName =
                resources.getResourceEntryName(R.style.Theme_MaterialFiles_Material3)
            baseThemeName.replace(defaultThemeName, material3ThemeName)
        } else {
            val themeColorName =
                resources.getResourceEntryName(Settings.THEME_COLOR.valueCompat.resourceId)
            "$baseThemeName.$themeColorName"
        } + if (Settings.BLACK_NIGHT_MODE.valueCompat) ".Black" else ""
        return resources.getIdentifier(customThemeName, null, null)
    }

    private fun isBlackThemeChange(
        @StyleRes themeRes1: Int,
        @StyleRes themeRes2: Int,
        context: Context
    ): Boolean {
        val resources = context.resources
        val themeName1 = resources.getResourceName(themeRes1)
        val themeName2 = resources.getResourceName(themeRes2)
        return themeName1 == "$themeName2.Black" || themeName2 == "$themeName1.Black"
    }

    interface OnThemeChangedListener {
        fun onThemeChanged(@StyleRes theme: Int)
    }
}
