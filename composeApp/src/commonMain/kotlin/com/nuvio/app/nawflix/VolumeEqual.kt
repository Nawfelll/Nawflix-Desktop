package com.nuvio.app.nawflix

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Every film and episode at the same loudness. On until turned off. */
object VolumeEqual {
    private const val KEY = "volume_equal"

    var enabled: Boolean
        get() = Nawflix.platform.load(KEY) != "off"
        set(value) = Nawflix.platform.save(KEY, if (value) "on" else "off")
}

@Composable
fun VolumeEqualSetting() {
    var on by remember { mutableStateOf(VolumeEqual.enabled) }
    NawflixButton(
        if (on) "Même volume pour tous les films : oui" else "Même volume pour tous les films : non",
        {
            on = !on
            VolumeEqual.enabled = on
        },
    )
}
