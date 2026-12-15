package com.battleship.game

class MemoryStorage(val values: MutableMap<String, String> = mutableMapOf()) : Storage {
    val syncWrites = mutableListOf<Set<String>>()

    override fun readAll(): Map<String, String> = values.toMap()

    override fun write(values: Map<String, String?>, sync: Boolean) {
        if (sync) syncWrites += values.keys
        for ((key, value) in values) if (value == null) this.values.remove(key) else this.values[key] = value
    }
}
