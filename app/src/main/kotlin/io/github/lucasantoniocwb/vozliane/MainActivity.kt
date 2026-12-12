// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/**
 * Tela de ajustes.
 *
 * Os anuncios sao curtos de proposito: o rotulo de cada controle ja' esta'
 * associado a ele por labelFor, e repetir o rotulo dentro do valor so' faria o
 * leitor de tela falar duas vezes a mesma coisa. O controle anuncia apenas o
 * valor -- "tres acima", "neutro".
 *
 * Cada controle tem botoes de menos e mais um ao lado, e o botao de ouvir fala
 * uma frase com os ajustes atuais.
 */
class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private var voz: TextToSpeech? = null
    private var vozPronta = false

    override fun onCreate(estado: Bundle?) {
        super.onCreate(estado)
        setContentView(R.layout.activity_main)

        prefs = Prefs.get(this)
        aplicaMargensDoSistema(findViewById(R.id.coluna))

        if (!MbrolaNative.disponivel)
            findViewById<TextView>(R.id.aviso).visibility = View.VISIBLE

        val sbVel = liga(R.id.sb_speed, R.id.menos_speed, R.id.mais_speed,
            Prefs.KEY_SPEED, Prefs.speed(prefs))
        val sbTom = liga(R.id.sb_pitch, R.id.menos_pitch, R.id.mais_pitch,
            Prefs.KEY_PITCH, Prefs.pitch(prefs))
        val sbVol = liga(R.id.sb_volume, R.id.menos_volume, R.id.mais_volume,
            Prefs.KEY_VOLUME, Prefs.volume(prefs))

        val cbVel = findViewById<CheckBox>(R.id.cb_forca_velocidade)
        val cbTom = findViewById<CheckBox>(R.id.cb_forca_tom)
        cbVel.isChecked = Prefs.forcaVelocidade(prefs)
        cbTom.isChecked = Prefs.forcaTom(prefs)
        cbVel.setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(Prefs.KEY_FORCA_VEL, v).apply() }
        cbTom.setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(Prefs.KEY_FORCA_TOM, v).apply() }


        findViewById<Button>(R.id.restaurar).setOnClickListener {
            prefs.edit()
                .putInt(Prefs.KEY_SPEED, 0).putInt(Prefs.KEY_PITCH, 0).putInt(Prefs.KEY_VOLUME, 0)
                .putBoolean(Prefs.KEY_FORCA_VEL, true).putBoolean(Prefs.KEY_FORCA_TOM, true)
                .apply()
            sbVel.progress = -Prefs.MIN
            sbTom.progress = -Prefs.MIN
            sbVol.progress = -Prefs.MIN
            cbVel.isChecked = true
            cbTom.isChecked = true
            avisa(getString(R.string.restaurado))
        }

        findViewById<Button>(R.id.ouvir).setOnClickListener { fala() }

        findViewById<Button>(R.id.licencas).setOnClickListener {
            startActivity(Intent(this, LicencasActivity::class.java))
        }

        findViewById<Button>(R.id.sistema).setOnClickListener {
            try {
                startActivity(Intent("com.android.settings.TTS_SETTINGS")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Throwable) {
                avisa(getString(R.string.erro_config))
            }
        }


        voz = TextToSpeech(this, { r -> vozPronta = (r == TextToSpeech.SUCCESS) }, packageName)
    }

    override fun onDestroy() {
        try { voz?.stop(); voz?.shutdown() } catch (e: Throwable) {}
        voz = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ auxiliares

    /** Afasta o conteudo das barras do sistema, que com alvo na serie 36 cobrem a tela. */
    private fun aplicaMargensDoSistema(alvo: ViewGroup) {
        if (Build.VERSION.SDK_INT < 30) return
        val e = alvo.paddingLeft; val d = alvo.paddingRight
        val c = alvo.paddingTop;  val b = alvo.paddingBottom
        alvo.setOnApplyWindowInsetsListener { v, insets ->
            val m = insets.getInsets(
                android.view.WindowInsets.Type.systemBars() or
                    android.view.WindowInsets.Type.displayCutout()
            )
            v.setPadding(e + m.left, c + m.top, d + m.right, b + m.bottom)
            insets
        }
    }

    private fun liga(idBarra: Int, idMenos: Int, idMais: Int, chave: String, inicial: Int): SeekBar {
        val barra = findViewById<SeekBar>(idBarra)
        barra.progress = inicial - Prefs.MIN
        valor(barra, inicial)

        barra.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, p: Int, doUsuario: Boolean) {
                val v = p + Prefs.MIN
                valor(sb, v)
                prefs.edit().putInt(chave, v).apply()
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })

        findViewById<Button>(idMenos).setOnClickListener {
            if (barra.progress > 0) barra.progress--
        }
        findViewById<Button>(idMais).setOnClickListener {
            if (barra.progress < barra.max) barra.progress++
        }
        return barra
    }

    /**
     * So' o valor. Sem a descricao de estado o leitor de tela leria a posicao em
     * porcentagem, que nao diz nada; com o rotulo repetido dentro dela, leria o
     * nome do controle duas vezes.
     */
    private fun valor(barra: SeekBar, v: Int) {
        val t = when {
            v == 0 -> getString(R.string.neutro)
            v > 0 -> getString(R.string.acima, v)
            else -> getString(R.string.abaixo, -v)
        }
        if (Build.VERSION.SDK_INT >= 30) barra.stateDescription = t else barra.contentDescription = t
    }

    private fun avisa(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    /** Fala a frase de exemplo com os ajustes atuais. */
    private fun fala() {
        val t = voz
        val texto = getString(R.string.exemplo)
        if (t == null || !vozPronta) { avisa(texto); return }
        try { t.stop(); t.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "teste") }
        catch (e: Throwable) { avisa(texto) }
    }
}
