package com.subtracks.ui

/** Bridges the ArkTS host back gesture to the Compose route state. */
object BackNavigation {
    var handler: (() -> Boolean)? = null
}
