package com.battleship.online

/**
 * Nombre que se usa en una partida en línea: el de Ajustes y, si está vacío, el de la cuenta de
 * Google; si la cuenta tampoco tiene nombre, [fallback].
 */
fun onlineName(settingsName: String, accountName: String?, fallback: String): String =
    settingsName.trim().ifEmpty { accountName?.trim().orEmpty() }.ifEmpty { fallback }
