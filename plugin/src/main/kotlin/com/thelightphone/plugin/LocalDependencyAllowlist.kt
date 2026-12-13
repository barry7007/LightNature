package com.thelightphone.plugin

/**
 * Dependencies LightNature allows on top of upstream's [LightSdkPlugin.ALLOWED_DEPENDENCIES].
 *
 * Kept in its own file so upstream's list stays untouched and SDK updates never conflict.
 * Entries are prefixes, matched against "group:name" the same way as upstream's set.
 */
object LocalDependencyAllowlist {

    val EXTRA_DEPENDENCIES: Set<String> = setOf(
        // LiteRT (formerly TensorFlow Lite): runs the BirdNET model on the phone. The model
        // itself is a .tflite data file downloaded at first use.
        "com.google.ai.edge.litert",
    )
}
