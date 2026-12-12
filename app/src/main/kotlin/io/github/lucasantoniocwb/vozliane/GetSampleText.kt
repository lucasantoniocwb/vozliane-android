// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech

/**
 * Responde ao pedido GET_SAMPLE_TEXT do Android: e' o texto que o botao "ouvir um
 * exemplo", nas configuracoes de voz do sistema, manda falar. Sem esta atividade
 * o botao fica mudo ou usa um texto generico em outro idioma.
 */
class GetSampleText : Activity() {

    override fun onCreate(estado: Bundle?) {
        super.onCreate(estado)
        val resposta = Intent()
        resposta.putExtra(TextToSpeech.Engine.EXTRA_SAMPLE_TEXT, getString(R.string.exemplo))
        setResult(TextToSpeech.LANG_AVAILABLE, resposta)
        finish()
    }
}
