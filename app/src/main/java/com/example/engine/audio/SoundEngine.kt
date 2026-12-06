package com.example.engine.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class SoundEngine {
    private val sampleRate = 22050
    private var audioTrack: AudioTrack? = null
    @Volatile private var running = false
    private var thread: Thread? = null

    @Volatile var rpm = 850f
    @Volatile var speedKmh = 0f
    @Volatile var throttle = 0f
    @Volatile var braking = 0f
    @Volatile var driftIntensity = 0f
    @Volatile var rainIntensity = 0f
    @Volatile var hornActive = false
    @Volatile var engineRunning = true
    @Volatile var isElectric = false
    @Volatile var isTruck = false
    @Volatile var basePitchHz = 76f
    @Volatile var masterVolume = 0.85f
    @Volatile var sfxVolume = 0.90f
    @Volatile var musicVolume = 0.55f

    @Volatile private var collisionBurst = 0f
    @Volatile private var gearShiftBlip = 0f
    @Volatile private var starterBurst = 0f

    fun triggerCollision(impulse: Float) {
        collisionBurst = (impulse / 18f).coerceIn(0.25f, 1f)
    }

    fun triggerGearShift() {
        gearShiftBlip = 1f
    }

    fun triggerStarter() {
        starterBurst = 1f
    }

    fun start() {
        if (running) return
        running = true
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        track.play()

        thread = Thread({
            val chunk = ShortArray(512)
            var engPhase = 0.0
            var hornPhase = 0.0
            var screechPhase = 0.0
            var padPhase = 0.0
            var lpNoise = 0f
            val rng = Random(42)

            while (running) {
                val volMaster = masterVolume
                val volSfx = sfxVolume * volMaster
                val volMusic = musicVolume * volMaster

                val curRpm = rpm
                val curSpeed = speedKmh
                val curDrift = driftIntensity
                val curRain = rainIntensity
                val curBrake = braking
                val curHorn = hornActive
                val engOn = engineRunning

                var col = collisionBurst
                var shift = gearShiftBlip
                var startB = starterBurst
                collisionBurst = (col - 0.04f).coerceAtLeast(0f)
                gearShiftBlip = (shift - 0.08f).coerceAtLeast(0f)
                starterBurst = (startB - 0.03f).coerceAtLeast(0f)

                val freq = if (isElectric) {
                    basePitchHz + (curSpeed * 2.2f)
                } else {
                    basePitchHz * (0.65f + (curRpm / 1600f))
                }
                val engStep = 2.0 * PI * freq / sampleRate
                val screechStep = 2.0 * PI * (920.0 + curDrift * 280.0) / sampleRate
                val hornStep = 2.0 * PI * (if (isTruck) 320.0 else 440.0) / sampleRate
                val padStep = 2.0 * PI * 110.0 / sampleRate

                for (i in chunk.indices) {
                    val white = rng.nextFloat() * 2f - 1f
                    lpNoise = lpNoise * 0.86f + white * 0.14f

                    var sample = 0f

                    // Engine harmonics
                    if (engOn) {
                        engPhase += engStep
                        if (engPhase > 2.0 * PI) engPhase -= 2.0 * PI
                        val engWave = if (isElectric) {
                            (sin(engPhase) * 0.35 + sin(engPhase * 2.0) * 0.18).toFloat()
                        } else {
                            val h1 = sin(engPhase)
                            val h2 = sin(engPhase * 2.0) * 0.55
                            val h3 = sin(engPhase * 3.0) * 0.32
                            val rumble = sin(engPhase * 0.5) * 0.35
                            ((h1 + h2 + h3 + rumble) * (0.28 + throttle * 0.24) * (1f - shift * 0.45f)).toFloat()
                        }
                        sample += engWave * 0.42f * volSfx
                    }

                    // Starter crank
                    if (startB > 0.02f) {
                        sample += (sin(engPhase * 1.4).toFloat() * 0.3f * startB) * volSfx
                    }

                    // Tire Screech on drift + Brake pad squeal
                    if (curDrift > 0.08f || (curBrake > 0.4f && curSpeed > 25f)) {
                        screechPhase += screechStep
                        if (screechPhase > 2.0 * PI) screechPhase -= 2.0 * PI
                        val amt = (curDrift * 0.7f + curBrake * 0.22f).coerceAtMost(0.7f)
                        sample += ((sin(screechPhase).toFloat() * 0.6f + white * 0.4f) * amt * 0.25f) * volSfx
                    }

                    // Wind + Rain noise
                    val windAmt = ((curSpeed - 40f) / 220f).coerceIn(0f, 0.35f)
                    val rainAmt = curRain * 0.22f
                    sample += lpNoise * (windAmt + rainAmt) * volSfx

                    // Collision impact burst
                    if (col > 0.02f) {
                        sample += (white * 0.65f + lpNoise * 0.35f) * col * 0.65f * volSfx
                    }

                    // Horn (two-tone automotive / Pakistani truck air horn)
                    if (curHorn) {
                        hornPhase += hornStep
                        if (hornPhase > 2.0 * PI) hornPhase -= 2.0 * PI
                        val hornTone = sin(hornPhase) * 0.5 + sin(hornPhase * 1.26) * 0.5
                        sample += hornTone.toFloat() * 0.35f * volSfx
                    }

                    // Subtle Ambient Synth Cruise Music
                    if (volMusic > 0.02f) {
                        padPhase += padStep
                        if (padPhase > 2.0 * PI) padPhase -= 2.0 * PI
                        val pad = (sin(padPhase) * 0.5 + sin(padPhase * 1.5) * 0.3 + sin(padPhase * 2.0) * 0.2).toFloat()
                        sample += pad * 0.08f * volMusic
                    }

                    val clamped = (sample * 32767f).coerceIn(-32000f, 32000f)
                    chunk[i] = clamped.toInt().toShort()
                }
                track.write(chunk, 0, chunk.size)
            }
        }, "ApexAudioThread")
        thread?.start()
    }

    fun stop() {
        running = false
        try {
            thread?.join(250)
        } catch (_: Exception) {}
        thread = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null
    }
}
