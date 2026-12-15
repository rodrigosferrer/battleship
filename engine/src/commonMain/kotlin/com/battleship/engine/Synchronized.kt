package com.battleship.engine

/** Bloqueo exclusivo sobre [lock]. En la web hay un solo hilo, así que ahí solo ejecuta [block]. */
expect inline fun <R> synchronized(lock: Any, block: () -> R): R
