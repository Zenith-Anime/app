package com.ineedmypills.zenith.feature.player.player

import com.ineedmypills.zenith.feature.player.player.mpv.MpvOptions

/** mpv options to set before `mpv_initialize` for a freshly created engine. */
internal fun MpvZenithPlayer.initialOptions(): List<Pair<String, String>> = MpvOptions.initial(mpvPlayerSettings, platform)

internal fun MpvZenithPlayer.setThermalThrottled(throttled: Boolean) {
    enhancer.updateThermalThrottling(engine, throttled, eventCoordinator.isFileLoaded)
}

internal fun MpvZenithPlayer.startAmbientSampling() {
    ambientSampler.start()
}

internal fun MpvZenithPlayer.setMpvProperty(
    name: String,
    value: String,
): Boolean = engine?.setProperty(name, value)?.isRight() ?: false

internal fun MpvZenithPlayer.executeMpvCommand(vararg args: String): Boolean =
    engine?.command(*args)?.isRight() ?: false
