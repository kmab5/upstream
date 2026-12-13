package com.kmab.upstream.data.prefs

import com.kmab.upstream.engine.plugin.Secrets

/**
 * Stores per-source secrets (API tokens, keyed URLs).
 * M1 uses an in-memory stub; M5 replaces this with Android Keystore AES-GCM + DataStore.
 */
interface SecretStore {
    suspend fun get(sourceId: String): Secrets
    suspend fun put(sourceId: String, secrets: Secrets)
    suspend fun delete(sourceId: String)
}

class InMemorySecretStore : SecretStore {
    private val map = linkedMapOf<String, Secrets>()

    override suspend fun get(sourceId: String): Secrets = map[sourceId] ?: Secrets()

    override suspend fun put(sourceId: String, secrets: Secrets) {
        map[sourceId] = secrets
    }

    override suspend fun delete(sourceId: String) {
        map.remove(sourceId)
    }
}
