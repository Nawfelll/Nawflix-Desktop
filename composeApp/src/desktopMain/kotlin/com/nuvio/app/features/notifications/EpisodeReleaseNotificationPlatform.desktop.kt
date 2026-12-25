package com.nuvio.app.features.notifications

import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.nawflix.Nawflix
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** A computer cannot be told in advance: the episodes are announced while the app is open. */
internal actual object EpisodeReleaseNotificationPlatform {
    private const val TOLD = "episodes_notified"
    private const val HOUR = 3_600_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watch: Job? = null

    actual suspend fun notificationsAuthorized(): Boolean = java.awt.SystemTray.isSupported()

    actual suspend fun requestAuthorization(): Boolean = java.awt.SystemTray.isSupported()

    actual suspend fun scheduleEpisodeReleaseNotifications(
        requests: List<EpisodeReleaseNotificationRequest>,
    ) {
        watch?.cancel()
        watch = scope.launch {
            while (isActive) {
                announce(requests)
                delay(HOUR)
            }
        }
    }

    private fun announce(requests: List<EpisodeReleaseNotificationRequest>) {
        val today = CurrentDateProvider.todayIsoDate()
        val weekAgo = LocalDate.parse(today).minusDays(7).toString()
        val told = Nawflix.platform.load(TOLD)?.lines().orEmpty()
        val fresh = requests.filter { it.releaseDateIso in weekAgo..today && it.requestId !in told }
        if (fresh.isEmpty()) return
        val single = fresh.singleOrNull()
        if (single != null) {
            Nawflix.platform.notify(single.notificationTitle, single.notificationBody)
        } else {
            val shows = fresh.map { it.notificationTitle }.distinct()
            Nawflix.platform.notify("${fresh.size} nouveaux épisodes", shows.take(4).joinToString(", "))
        }
        Nawflix.platform.save(TOLD, (told + fresh.map { it.requestId }).takeLast(500).joinToString("\n"))
    }

    actual suspend fun clearScheduledEpisodeReleaseNotifications() {
        watch?.cancel()
    }

    actual suspend fun showTestNotification(request: EpisodeReleaseNotificationRequest) {
        Nawflix.platform.notify(request.notificationTitle, request.notificationBody)
    }
}
