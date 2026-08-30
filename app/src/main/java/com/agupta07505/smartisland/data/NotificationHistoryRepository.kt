/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Default implementation of [INotificationHistoryRepository] using native SQLite storage.
 */
@Singleton
class NotificationHistoryRepository @Inject constructor(
    @ApplicationContext context: Context
) : INotificationHistoryRepository {

    private val dbHelper = NotificationHistoryDbHelper(context.applicationContext)
    private val exceptionHandler = CoroutineExceptionHandler { _, error ->
        android.util.Log.e(TAG, "Unhandled notification-history coroutine failure", error)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val dbMutex = Mutex()
    private val _history = MutableStateFlow<List<NotificationHistoryEntry>>(emptyList())
    override val history: StateFlow<List<NotificationHistoryEntry>> = _history.asStateFlow()
    private val _hasMore = MutableStateFlow(true)
    override val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()
    private var lastCleanupAtMillis = 0L

    init {
        scope.launch {
            reload()
        }
    }

    override suspend fun reload() = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            loadPageLocked(PAGE_SIZE)
        }
    }

    override suspend fun loadMore(): Boolean = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            if (!_hasMore.value) return@withLock false
            val current = _history.value
            val page = dbHelper.getAllEntries(PAGE_SIZE + 1, current.size)
            val knownIds = current.asSequence().mapTo(HashSet(current.size)) { it.id }
            val added = page.take(PAGE_SIZE).filter { candidate -> knownIds.add(candidate.id) }
            _history.value = current + added
            _hasMore.value = page.size > PAGE_SIZE
            added.isNotEmpty()
        }
    }

    override suspend fun saveEntry(entry: NotificationHistoryEntry) = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            val id = dbHelper.insertEntry(entry)
            if (id >= 0) {
                val withoutReplacedMedia = if (entry.mode == "Music") {
                    _history.value.filterNot { it.mode == "Music" && it.packageName == entry.packageName }
                } else {
                    _history.value
                }
                _history.value = (listOf(entry.copy(id = id)) + withoutReplacedMedia).take(MAX_HISTORY)
            }
        }
    }

    override suspend fun markAsOpened(notificationKey: String) = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            dbHelper.markAsOpened(notificationKey)
            _history.value = _history.value.map { entry ->
                if (entry.notificationKey == notificationKey) entry.copy(wasOpened = true) else entry
            }
        }
    }

    override suspend fun deleteEntry(id: Long) = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            if (dbHelper.deleteById(id) > 0) {
                _history.value = _history.value.filterNot { it.id == id }
            }
        }
    }

    override suspend fun clearAll() = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            dbHelper.deleteAll()
            _history.value = emptyList()
            _hasMore.value = false
            lastCleanupAtMillis = 0L
        }
    }

    override suspend fun search(query: String): List<NotificationHistoryEntry> = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            if (query.isBlank()) {
                _history.value
            } else {
                dbHelper.searchEntries(query.trim())
            }
        }
    }

    override suspend fun cleanupOldEntries(retentionHours: Int) = withContext(Dispatchers.IO) {
        if (retentionHours <= 0) return@withContext // <= 0 means keep indefinitely
        dbMutex.withLock {
            val now = System.currentTimeMillis()
            if (now - lastCleanupAtMillis < CLEANUP_MIN_INTERVAL_MILLIS) return@withLock
            lastCleanupAtMillis = now
            val cutoff = now - (retentionHours.toLong() * 3600L * 1000L)
            val deleted = dbHelper.deleteOlderThan(cutoff)
            if (deleted > 0) {
                loadPageLocked(_history.value.size.coerceAtLeast(PAGE_SIZE))
            }
        }
    }

    private fun loadPageLocked(limit: Int) {
        val page = dbHelper.getAllEntries(limit + 1)
        _history.value = page.take(limit)
        _hasMore.value = page.size > limit
    }

    private companion object {
        const val TAG = "NotificationHistoryRepo"
        const val PAGE_SIZE = 40
        const val MAX_HISTORY = 1000
        const val CLEANUP_MIN_INTERVAL_MILLIS = 30 * 60 * 1000L
    }
}
