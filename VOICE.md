Add talking!  Greet the things you see.

HAve a BIG list of like 20 different variations, "hello X, hi there X, what's up X, good to see you X" etc.


```kt
class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private val tts: TextToSpeech = TextToSpeech(context, this)
    private var isReady = false
    
    // Keep track of what we last said and when, to prevent spamming
    private val lastSpokenTimes = mutableMapOf<String, Long>()
    private val COOLDOWN_MS = 10_000L // Don't greet the same object for 10 seconds

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts.setLanguage(Locale.US)
            isReady = result != TextToSpeech.LANG_MISSING_DATA && 
                      result != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    fun greet(label: String) {
        if (!isReady) return

        val now = System.currentTimeMillis()
        val lastSpoken = lastSpokenTimes.getOrDefault(label, 0L)

        if (now - lastSpoken > COOLDOWN_MS) {
            val text = "Hello $label"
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
```