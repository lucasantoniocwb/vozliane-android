// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech

/**
 * Responde ao pedido CHECK_TTS_DATA do Android.
 *
 * Sem esta atividade, a tela de configuracao de voz do sistema nao consegue
 * confirmar que o mecanismo tem dados instalados, e alguns aplicativos o
 * consideram inutilizavel. A Liane carrega tudo dentro do proprio pacote: nao
 * ha' nada a baixar, e a resposta e' sempre "disponivel".
 *
 * A lista de idiomas informada aqui e' EXATAMENTE a mesma que o servico anuncia
 * em onGetVoices, apenas escrita no formato de tres letras que este pedido usa
 * ("por-BRA", "eng-USA"). As duas saem do mesmo catalogo, em Vozes.kt, com o
 * portugues do Brasil na frente.
 */
class CheckVoiceData : Activity() {

    override fun onCreate(estado: Bundle?) {
        super.onCreate(estado)

        val disponiveis = try {
            Vozes.disponiveisIso3()
        } catch (e: Throwable) {
            ArrayList<String>(1).apply { add("por-BRA") }
        }
        if (disponiveis.isEmpty()) disponiveis.add("por-BRA")

        val resposta = Intent()
        resposta.putStringArrayListExtra(
            TextToSpeech.Engine.EXTRA_AVAILABLE_VOICES, disponiveis
        )
        resposta.putStringArrayListExtra(
            TextToSpeech.Engine.EXTRA_UNAVAILABLE_VOICES, ArrayList()
        )
        setResult(TextToSpeech.Engine.CHECK_VOICE_DATA_PASS, resposta)
        finish()
    }
}
