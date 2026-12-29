package com.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Bundle
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var heard: TextView
    private lateinit var tts: TextToSpeech
    private var recognizer: SpeechRecognizer? = null
    private var urduVoice = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val button = Button(this).apply {
            text = "Jarvis"
            textSize = 36f
            isAllCaps = false
            setOnClickListener { startListening() }
        }
        heard = TextView(this).apply {
            text = "Button dabayen aur bolen"
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(40, 60, 40, 0)
        }
        val size = (220 * resources.displayMetrics.density).toInt()
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(button, LinearLayout.LayoutParams(size, size))
            addView(heard)
        })

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                urduVoice = tts.setLanguage(Locale("ur", "PK")) >= TextToSpeech.LANG_AVAILABLE
                if (!urduVoice) tts.setLanguage(Locale.US)
            }
        }
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            heard.text = "Is phone mein speech service nahi mili. Google app update karen."
            return
        }
        tts.stop()
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(listener)
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("en-US"))
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        heard.text = "Sun raha hun..."
        recognizer?.startListening(intent)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startListening()
        else heard.text = "Mic ki ijazat zaroori hai"
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (list.isNullOrEmpty()) return
            heard.text = list[0]
            if (list.none { runCommand(it.lowercase()) }) {
                say("سمجھ نہیں آیا", "samajh nahi aaya")
            }
        }

        override fun onError(error: Int) {
            heard.text = "Awaz samajh nahi aayi, dobara dabayen (error $error)"
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun runCommand(text: String): Boolean {
        fun has(vararg keys: String) = keys.any { text.contains(it) }
        val words = text.split(" ")

        when {
            has("youtube", "you tube", "یوٹیوب", "یو ٹیوب") ->
                openApp("com.google.android.youtube")
            has("whatsapp", "whats app", "what's app", "واٹس", "وٹس") ->
                openApp("com.whatsapp", "com.whatsapp.w4b")
            has("camera", "کیمرہ", "کیمرا") -> openCamera()
            has("torch", "ٹارچ") -> when {
                has("band", "off", "بند", "آف") -> torch(false)
                words.any { it in listOf("on", "آن", "اون") } || has("jala", "chalu", "جلا", "چالو") -> torch(true)
                else -> return false
            }
            has("battery", "بیٹری") -> {
                val manager = getSystemService(BATTERY_SERVICE) as BatteryManager
                val level = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                say("بیٹری $level فیصد ہے", "battery $level percent hai")
            }
            has("time", "ٹائم", "وقت") -> {
                val time = SimpleDateFormat("h:mm", Locale.US).format(Date())
                say("ٹائم $time ہے", "time $time hai")
            }
            else -> return false
        }
        return true
    }

    private fun openApp(vararg packages: String) {
        val intent = packages.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (intent == null) {
            say("یہ ایپ نہیں ملی", "yeh app nahi mili")
        } else {
            say("کھول رہا ہوں", "khol raha hun")
            startActivity(intent)
        }
    }

    private fun openCamera() {
        try {
            startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            say("کیمرہ کھول رہا ہوں", "camera khol raha hun")
        } catch (e: Exception) {
            say("کیمرہ نہیں کھلا", "camera nahi khula")
        }
    }

    private fun torch(on: Boolean) {
        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            val id = manager.cameraIdList.first {
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            manager.setTorchMode(id, on)
            if (on) say("ٹارچ آن کر دی", "torch on kar di")
            else say("ٹارچ بند کر دی", "torch band kar di")
        } catch (e: Exception) {
            say("ٹارچ نہیں چلی", "torch nahi chali")
        }
    }

    private fun say(urdu: String, roman: String) {
        val reply = if (urduVoice) "جی سر، $urdu" else "Ji Sir, $roman"
        tts.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
