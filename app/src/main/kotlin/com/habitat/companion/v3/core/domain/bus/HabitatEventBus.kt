package com.habitat.companion.v3.core.domain.bus

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filterIsInstance

/**
 * Process-scoped typed event bus spine. Pure Kotlin — zero Android dependencies.
 */
interface HabitatEventBus {
    val events: SharedFlow<HabitatEvent>

    /** Non-suspending emission honoring the configured buffer overflow policy. */
    fun tryEmit(event: HabitatEvent): Boolean

    /** Suspending emission for coroutine callers. */
    suspend fun emit(event: HabitatEvent)
}

/**
 * Filter the shared stream cleanly to a single [HabitatEvent] subtype.
 */
inline fun <reified T : HabitatEvent> HabitatEventBus.ofType(): Flow<T> =
    events.filterIsInstance<T>()

/**
 * Default non-replaying bus backed by [MutableSharedFlow].
 * `replay = 0` prevents stale events from firing on late screen subscriptions or tests.
 */
class DefaultHabitatEventBus(
    extraBufferCapacity: Int = DEFAULT_EXTRA_BUFFER_CAPACITY
) : HabitatEventBus {
    private val mutableEvents = MutableSharedFlow<HabitatEvent>(
        replay = 0,
        extraBufferCapacity = extraBufferCapacity,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override val events: SharedFlow<HabitatEvent> = mutableEvents.asSharedFlow()

    override fun tryEmit(event: HabitatEvent): Boolean = mutableEvents.tryEmit(event)

    override suspend fun emit(event: HabitatEvent) {
        mutableEvents.emit(event)
    }

    companion object {
        const val DEFAULT_EXTRA_BUFFER_CAPACITY = 64
    }
}
