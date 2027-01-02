package com.universalrp.rpastrology.engine

/**
 * Android adapter for the small context surface used by engine/kp.
 *
 * The shared sources deliberately refer to [RpContext], not to an Android
 * type. On Android this alias keeps every existing call site source-compatible;
 * the desktop module supplies a JVM implementation of the same small surface.
 */
typealias RpContext = android.content.Context
