@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import com.battleship.Feedback
import com.battleship.Settings
import com.battleship.res.Res
import com.battleship.theme.FeedbackEvent
import kotlin.js.Promise
import kotlinx.coroutines.await

/** Los sonidos con Web Audio, de a uno como en Android, y la vibración donde el navegador la tiene. */
class WebFeedback(private val settings: Settings) : Feedback {
    private val player: SoundPlayer? = soundPlayer()

    /** Baja un sonido si falta. Falla si no llega. */
    suspend fun load(sound: String) {
        player?.load(sound, Res.getUri(sound))?.await<JsAny?>()
    }

    override val canVibrate = hasVibration()

    override fun play(event: FeedbackEvent) {
        val options = settings.current
        if (options.sound) player?.play(options.theme.theme.sound(event))
        if (canVibrate && options.vibration) {
            val pattern = options.theme.theme.vibration(event)
            // Android empieza el patrón por una espera; el navegador, por una vibración.
            if (pattern.any { it > 0 }) vibrate("0," + pattern.joinToString(","))
        }
    }

    override fun applySettings() {
        if (!settings.current.sound) player?.stop()
        if (canVibrate && !settings.current.vibration) vibrate("0")
    }

    override fun stop() {
        player?.stop()
        if (canVibrate) vibrate("0")
    }
}

private external interface SoundPlayer : JsAny {
    fun load(name: String, url: String): Promise<JsAny?>
    fun play(name: String)
    fun stop()
}

/**
 * El navegador deja sonar recién después del primer toque, clic o tecla: ahí se despierta el audio, y
 * otra vez si el sistema lo suspende (una llamada en iPhone).
 */
private fun soundPlayer(): SoundPlayer? = js(
    """(function () {
        var Context = window.AudioContext || window.webkitAudioContext;
        if (!Context) return null;
        var context = new Context();
        var sounds = {};
        var source = null;
        function wake() {
            if (context.state !== "running") context.resume().catch(function () {});
        }
        ["pointerdown", "pointerup", "touchend", "keydown"].forEach(function (type) {
            window.addEventListener(type, wake, true);
        });
        function stop() {
            if (source) source.stop();
            source = null;
        }
        return {
            load: function (name, url) {
                if (sounds[name]) return Promise.resolve();
                return fetch(url)
                    .then(function (response) {
                        if (!response.ok) throw new Error(response.status);
                        return response.arrayBuffer();
                    })
                    .then(function (bytes) { return context.decodeAudioData(bytes); })
                    .then(function (sound) { sounds[name] = sound; })
                    .catch(function (error) {
                        console.warn("No se pudo cargar " + name + ": " + error);
                        throw error;
                    });
            },
            play: function (name) {
                if (!sounds[name]) return;
                stop();
                source = context.createBufferSource();
                source.buffer = sounds[name];
                source.connect(context.destination);
                source.start();
            },
            stop: stop
        };
    })()"""
)

/** Los navegadores de computadora también tienen `vibrate`, sin nada que vibre: hace falta un dedo. */
private fun hasVibration(): Boolean =
    js("typeof navigator.vibrate === 'function' && window.matchMedia('(any-pointer: coarse)').matches")

private fun vibrate(pattern: String): Unit = js("{ navigator.vibrate(pattern.split(',').map(Number)); }")
