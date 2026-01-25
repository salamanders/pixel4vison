package info.benjaminhill.pixel4vison

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private val tts: TextToSpeech = TextToSpeech(context, this)
    private var isReady = false

    // Keep track of what we last said and when, to prevent spamming
    private val lastSpokenTimes = mutableMapOf<String, Long>()
    private val COOLDOWN_MS = 10_000L // Don't greet the same object for 10 seconds

    private val variations = listOf(
        "Hello %s",
        "Hi there %s",
        "What's up %s",
        "Good to see you %s",
        "I spy a %s",
        "Look, a %s",
        "There is a %s",
        "Behold, a %s",
        "Greetings %s",
        "A wild %s appeared",
        "Check out that %s",
        "Nice %s",
        "Is that a %s?",
        "I found a %s",
        "Notice the %s",
        "Observe the %s",
        "Welcome %s",
        "Yo %s",
        "Hey %s",
        "Salutations %s"
    )

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts.setLanguage(Locale.US)
            isReady = result != TextToSpeech.LANG_MISSING_DATA &&
                      result != TextToSpeech.LANG_NOT_SUPPORTED
        } else {
            Log.e("Speaker", "Initialization failed")
        }
    }

    fun greet(label: String) {
        if (!isReady) return

        val now = System.currentTimeMillis()
        val lastSpoken = lastSpokenTimes.getOrDefault(label, 0L)

        if (now - lastSpoken > COOLDOWN_MS) {
            val template = variations.random()
            val text = template.format(label)
            Log.d("Speaker", "Speaking: $text")

            // QUEUE_ADD allows it to finish current sentence before starting next
            // QUEUE_FLUSH would interrupt itself
            tts.speak(text, TextToSpeech.QUEUE_ADD, null, label)

            lastSpokenTimes[label] = now
        }
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
