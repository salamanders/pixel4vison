package info.benjaminhill.pixel4vison

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

/**
 * Handles Text-To-Speech output.
 * Manages initialization, queuing, and cooldowns to prevent spamming.
 */
class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private val tts: TextToSpeech = TextToSpeech(context, this)
    private var isReady = false

    // Keep track of what we last said and when, to prevent spamming
    private val lastSpokenTimes = mutableMapOf<String, Long>()

    private val generator = GreetingGenerator()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts.setLanguage(Locale.US)
            isReady = result != TextToSpeech.LANG_MISSING_DATA &&
                      result != TextToSpeech.LANG_NOT_SUPPORTED
        } else {
            Log.e("Speaker", "Initialization failed")
        }
    }

    /**
     * Queues a greeting for the detected object if cooldown has passed.
     *
     * @param label The label of the object to greet.
     */
    fun greet(label: String) {
        if (!isReady) return

        val now = System.currentTimeMillis()
        val lastSpoken = lastSpokenTimes.getOrDefault(label, 0L)

        if (now - lastSpoken > VisionConfig.SPEAKER_COOLDOWN_MS) {
            val text = generator.getGreeting(label)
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

/**
 * Generates varied and context-aware greetings.
 * Supports "living" vs "general" objects and template substitution.
 */
class GreetingGenerator {
    private val adjectives = listOf(
        "nice", "good", "excellent", "interesting", "splendid",
        "magnificent", "remarkable", "lovely", "wonderful", "fantastic",
        "cool", "superb", "brilliant", "outstanding", "marvelous"
    )

    private val livingLabels = setOf(
        "person", "cat", "dog", "bird", "sheep", "cow", "elephant",
        "bear", "zebra", "giraffe", "horse", "child", "baby", "boy", "girl"
    )

    private val generalTemplates = listOf(
        "Hello {label}",
        "Hi there {label}",
        "What's up {label}",
        "Good to see you {label}",
        "I spy a {label}",
        "Look, a {label}",
        "There is a {label}",
        "Behold, a {label}",
        "Greetings {label}",
        "A wild {label} appeared",
        "Check out that {label}",
        "Nice {label}",
        "Is that a {label}?",
        "I found a {label}",
        "Notice the {label}",
        "Observe the {label}",
        "Welcome {label}",
        "Yo {label}",
        "Hey {label}",
        "Salutations {label}",
        "Target acquired: {label}", // Sci-fi
        "Scanning... identified {label}", // Sci-fi
        "Visual contact: {label}", // Sci-fi
        "Sensors indicate a {label}", // Sci-fi
        "Object detected: {label}", // Sci-fi
        "Analysis complete: {label}", // Sci-fi
        "I have spotted a {label}", // Formal
        "It appears to be a {label}", // Formal
        "My vision processing suggests a {label}", // Formal
        "Please observe the {label}", // Formal
        "Ahoy matey, I spy a {label}!", // Pirate
        "Shiver me timbers, a {label}!" // Pirate
    )

    private val livingTemplates = listOf(
        "What a {adj} {label}",
        "That is a {adj} {label}",
        "I see a {adj} {label}",
        "Hello {adj} {label}",
        "Look at that {adj} {label}",
        "{adj} {label} detected",
        "Greetings, {adj} {label}",
        "Nice outfit, {label}",
        "I like your style, {label}",
        "Looking good, {label}",
        "You look {adj}, {label}",
        "What a {adj} looking {label}",
        "The {label} looks {adj} today",
        "A {adj} specimen of a {label}",
        "Note the {adj} {label}",
        "Remarkable {label}",
        "Fantastic {label}",
        "Who's a {adj} {label}?",
        "Such a {adj} {label}",
        "I am pleased to see a {adj} {label}"
    )

    /**
     * Generates a greeting string for the given label.
     *
     * @param label The object label (e.g., "person", "chair").
     * @return A formatted greeting string.
     */
    fun getGreeting(label: String): String {
        val isLiving = livingLabels.contains(label.lowercase())

        // If living, we can use both general and living templates
        // We'll give living templates a higher weight or just mix them
        val templates = if (isLiving) {
             livingTemplates + generalTemplates
        } else {
            generalTemplates
        }

        val template = templates.random()
        return formatTemplate(template, label)
    }

    private fun formatTemplate(template: String, label: String): String {
        var result = template.replace("{label}", label)

        // Replace {adj} if present
        if (result.contains("{adj}")) {
            result = result.replace("{adj}", adjectives.random())
        }

        return result
    }
}
