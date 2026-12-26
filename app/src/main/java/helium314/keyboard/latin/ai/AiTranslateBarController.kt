package helium314.keyboard.latin.ai

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.view.isVisible
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.dpToPx
import helium314.keyboard.latin.utils.prefs

object AiTranslateBarController {

    private const val PREF_SOURCE_LANG = "ai_translate_source_lang"
    private const val PREF_TARGET_LANG = "ai_translate_target_lang"

    private val sourceLanguages = listOf(
        "Otomatik Algıla", "Türkçe", "İngilizce", "Almanca",
        "Rusça", "Fransızca", "İspanyolca", "Arapça", "Japonca"
    )
    private val targetLanguages = sourceLanguages.drop(1)

    private var barView: View? = null
    private var tvInput: TextView? = null
    private var btnSource: TextView? = null
    private var btnTarget: TextView? = null
    private var btnSend: TextView? = null

    private val buffer = StringBuilder()

    val isVisible: Boolean
        get() = barView?.isVisible == true

    fun toggle(latinIME: LatinIME, rootView: View?) {
        val bar = rootView?.findViewById<View>(R.id.ai_translate_bar) ?: return
        barView = bar

        if (bar.isVisible) {
            close()
            return
        }

        tvInput = bar.findViewById(R.id.tv_translate_input)
        btnSource = bar.findViewById(R.id.btn_source_lang)
        btnTarget = bar.findViewById(R.id.btn_target_lang)
        btnSend = bar.findViewById(R.id.btn_translate_send)
        val btnClose = bar.findViewById<TextView>(R.id.btn_translate_close)
        val btnSwap = bar.findViewById<TextView>(R.id.btn_swap_lang)

        // Kayıtlı son dilleri yükle
        val prefs = latinIME.prefs()
        btnSource?.text = prefs.getString(PREF_SOURCE_LANG, "Türkçe")
        btnTarget?.text = prefs.getString(PREF_TARGET_LANG, "İngilizce")

        // Material You ve aktif klavye temasını uygula
        applyDynamicColors(latinIME, bar, btnClose, btnSwap)

        // Eğer kullanıcı metin seçmişse direkt kutuya al
        buffer.clear()
        val selected = latinIME.currentInputConnection?.getSelectedText(0)?.toString()
        if (!selected.isNullOrBlank()) {
            buffer.append(selected)
        }
        tvInput?.text = buffer.toString()

        btnClose.setOnClickListener { close() }

        btnSource?.setOnClickListener { view ->
            showLanguageMenu(latinIME, view, sourceLanguages) { chosen ->
                btnSource?.text = chosen
                prefs.edit { putString(PREF_SOURCE_LANG, chosen) }
            }
        }

        btnTarget?.setOnClickListener { view ->
            showLanguageMenu(latinIME, view, targetLanguages) { chosen ->
                btnTarget?.text = chosen
                prefs.edit { putString(PREF_TARGET_LANG, chosen) }
            }
        }

        btnSwap.setOnClickListener {
            val currentSource = btnSource?.text?.toString() ?: "Türkçe"
            val currentTarget = btnTarget?.text?.toString() ?: "İngilizce"
            if (currentSource == "Otomatik Algıla") {
                Toast.makeText(latinIME, "Önce kaynak dili seç", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            btnSource?.text = currentTarget
            btnTarget?.text = currentSource
            prefs.edit {
                putString(PREF_SOURCE_LANG, currentTarget)
                putString(PREF_TARGET_LANG, currentSource)
            }
        }

        btnSend?.setOnClickListener { triggerTranslation(latinIME) }

        bar.isVisible = true
    }

    fun close() {
        buffer.clear()
        tvInput?.text = ""
        barView?.isVisible = false
    }

    fun onCodeInput(latinIME: LatinIME, primaryCode: Int): Boolean {
        if (!isVisible) return false
        when {
            primaryCode == KeyCode.DELETE -> {
                if (buffer.isNotEmpty()) {
                    buffer.deleteCharAt(buffer.length - 1)
                    tvInput?.text = buffer.toString()
                }
                return true
            }
            primaryCode == '\n'.code -> {
                triggerTranslation(latinIME)
                return true
            }
            primaryCode > 0 -> {
                buffer.append(primaryCode.toChar())
                tvInput?.text = buffer.toString()
                return true
            }
            else -> return false
        }
    }

    fun onTextInput(text: String?): Boolean {
        if (!isVisible || text.isNullOrEmpty()) return false
        buffer.append(text)
        tvInput?.text = buffer.toString()
        return true
    }

    private fun triggerTranslation(latinIME: LatinIME) {
        val text = buffer.toString().trim()
        if (text.isEmpty()) {
            Toast.makeText(latinIME, "Çevrilecek metin yazın", Toast.LENGTH_SHORT).show()
            return
        }

        val source = btnSource?.text?.toString() ?: "Türkçe"
        val target = btnTarget?.text?.toString() ?: "İngilizce"
        btnSend?.text = "…"
        btnSend?.isEnabled = false

        GeminiTranslator.translate(
            context = latinIME,
            text = text,
            sourceLang = source,
            targetLang = target,
            onSuccess = { translated ->
                btnSend?.text = "✓"
                btnSend?.isEnabled = true
                latinIME.currentInputConnection?.commitText(translated, 1)
                buffer.clear()
                tvInput?.text = ""
            },
            onError = { error ->
                btnSend?.text = "✓"
                btnSend?.isEnabled = true
                Toast.makeText(latinIME, error, Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun showLanguageMenu(
        context: Context,
        anchor: View,
        languages: List<String>,
        onSelected: (String) -> Unit
    ) {
        val menu = PopupMenu(context, anchor)
        languages.forEach { lang -> menu.menu.add(lang) }
        menu.setOnMenuItemClickListener { item ->
            onSelected(item.title.toString())
            true
        }
        menu.show()
    }

    private fun applyDynamicColors(
        context: Context,
        bar: View,
        btnClose: TextView,
        btnSwap: TextView
    ) {
        val colors = Settings.getValues().mColors
        val stripBg = colors.get(ColorType.STRIP_BACKGROUND)
        val pillBg = colors.get(ColorType.FUNCTIONAL_KEY_BACKGROUND)
        val inputBg = colors.get(ColorType.KEY_BACKGROUND)
        val textColor = colors.get(ColorType.KEY_TEXT)
        val accentColor = colors.get(ColorType.TOOL_BAR_KEY_ENABLED_BACKGROUND)

        bar.setBackgroundColor(stripBg)
        btnClose.setTextColor(textColor)
        btnSwap.setTextColor(textColor)
        tvInput?.setTextColor(textColor)
        tvInput?.setHintTextColor((textColor and 0x00FFFFFF) or 0x80000000.toInt())
        btnSend?.setTextColor(accentColor)

        val pillRadius = 18.dpToPx(context.resources).toFloat()
        listOf(btnSource, btnTarget).forEach { btn ->
            btn?.setTextColor(textColor)
            btn?.background = GradientDrawable().apply {
                setColor(pillBg)
                cornerRadius = pillRadius
            }
        }

        val inputContainer = tvInput?.parent as? View
        inputContainer?.background = GradientDrawable().apply {
            setColor(inputBg)
            setStroke(1.dpToPx(context.resources), accentColor)
            cornerRadius = 21.dpToPx(context.resources).toFloat()
        }
    }
}
