package com.universalrp.vocalremover

import android.content.Context

import com.universalrp.vocalremover.processing.OutputStemMode

object AppPreferences {
    private const val PREFS = "vocal_remover_preferences"
    private const val KEEP_SCREEN_AWAKE = "keep_screen_awake"
    private const val OUTPUT_STEM_MODE = "output_stem_mode"

    fun keepScreenAwake(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEEP_SCREEN_AWAKE, false)

    fun setKeepScreenAwake(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEEP_SCREEN_AWAKE, enabled).apply()
    }

    fun outputStemMode(context: Context): OutputStemMode =
        OutputStemMode.fromStorage(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(OUTPUT_STEM_MODE, null),
        )

    fun setOutputStemMode(context: Context, mode: OutputStemMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(OUTPUT_STEM_MODE, mode.name).apply()
    }
}
