package com.kmab.upstream.data.repo

import com.kmab.upstream.data.db.ReminderDao
import com.kmab.upstream.data.db.toEntity
import com.kmab.upstream.data.db.toModel
import com.kmab.upstream.engine.model.Reminder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReminderRepository(private val dao: ReminderDao) {
    fun observeAll(): Flow<List<Reminder>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    suspend fun getAll(): List<Reminder> = dao.getAll().map { it.toModel() }

    suspend fun get(id: String): Reminder? = dao.getById(id)?.toModel()

    suspend fun upsert(reminder: Reminder) {
        dao.upsert(reminder.toEntity())
    }

    suspend fun upsertAll(reminders: List<Reminder>) {
        dao.upsertAll(reminders.map { it.toEntity() })
    }

    suspend fun delete(id: String) {
        dao.deleteById(id)
    }
}
