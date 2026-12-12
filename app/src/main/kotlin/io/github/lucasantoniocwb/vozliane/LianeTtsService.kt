// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

import android.content.SharedPreferences
import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice

/**
 * Servico de voz do Android: MBROLA com a base br4 e o tradutor de portugues
 * portado do LianeTTS (Serpro) e do DOSVOX.
 *
 * Declara atender QUALQUER idioma, para que o Android nunca troque de voz, e
 * CONFIRMA o idioma pedido quando o sistema pergunta qual foi carregado. Se a
 * resposta fosse sempre "portugues do Brasil", o Android concluiria que a troca
 * falhou e poderia procurar outro sintetizador.
 *
 *  - ENTREGA EM FLUXO. O audio sai em blocos, a medida que o motor calcula, em
 *    vez de esperar a elocucao inteira ficar pronta. O primeiro som nao espera a
 *    ultima amostra, e a parada e' imediata, porque ha' pontos de interrupcao
 *    entre um bloco e outro.
 *
 *  - MOTOR ESTATICO. A preparacao acontece no maximo uma vez por processo, mesmo
 *    que o sistema desligue e religue o servico. Ver MotorLiane.
 *
 *  - VELOCIDADE E TOM DO SISTEMA. Duas caixas na tela decidem, para cada um, se
 *    vale o ajuste da propria Liane ou o que o sistema manda em cada pedido.
 *
 *  - FALA ANTES DO DESBLOQUEIO. O servico e os dados de que ele precisa moram no
 *    armazenamento protegido por dispositivo.
 *
 *  - VOZES ANUNCIADAS. Os metodos baseados em voz sao implementados, de modo que
 *    a Liane aparece nas listas por idioma dos aplicativos de leitura, e
 *    setLanguage e setVoice funcionam para todo idioma. Ver Vozes.kt.
 */
class LianeTtsService : TextToSpeechService() {

    @Volatile private var stopRequested = false

    /** Idioma que o sistema mandou carregar por ultimo. */
    @Volatile private var idiomaAtual = arrayOf("por", "BRA", "")

    private lateinit var prefs: SharedPreferences
    @Volatile private var percDur = 0.64
    @Volatile private var percPitch = 1.0
    @Volatile private var volRatio = 1.0f
    @Volatile private var forcaVel = true
    @Volatile private var forcaTom = true

    private val ouvinte = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> releAjustes() }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs.get(this)
        releAjustes()
        prefs.registerOnSharedPreferenceChangeListener(ouvinte)
        // Preparacao fora da linha principal: nada de ler recursos no onCreate.
        Thread({ try { MotorLiane.prepara(this) } catch (e: Throwable) {} }, "liane-init").apply {
            priority = Thread.NORM_PRIORITY
            isDaemon = true
        }.start()
    }

    override fun onDestroy() {
        try { prefs.unregisterOnSharedPreferenceChangeListener(ouvinte) } catch (e: Throwable) {}
        super.onDestroy()
    }

    private fun releAjustes() {
        percDur = Prefs.percDur(Prefs.speed(prefs))
        percPitch = Prefs.percPitch(Prefs.pitch(prefs))
        volRatio = Prefs.ganho(prefs)
        forcaVel = Prefs.forcaVelocidade(prefs)
        forcaTom = Prefs.forcaTom(prefs)
    }

    // -------------------------------------------------------------- idioma e estado

    /**
     * Todo idioma e' atendido, e a resposta vem no GRAU EM QUE FOI PERGUNTADA, e
     * nao sempre no grau maximo.
     *
     * O Android compara o que este metodo devolve com um valor esperado,
     * calculado a partir do proprio pedido: idioma sozinho espera LANG_AVAILABLE;
     * idioma com pais espera LANG_COUNTRY_AVAILABLE; so' quem traz variante
     * espera LANG_COUNTRY_VAR_AVAILABLE. Responder sempre o grau maximo faria todo
     * idioma sem variante ser DESCARTADO -- o portugues do Brasil entre eles --,
     * e a Liane sumiria das listas por idioma dos aplicativos de leitura.
     */
    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int {
        if (lang.isNullOrEmpty()) return TextToSpeech.LANG_NOT_SUPPORTED
        return when {
            !variant.isNullOrEmpty() -> TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
            !country.isNullOrEmpty() -> TextToSpeech.LANG_COUNTRY_AVAILABLE
            else -> TextToSpeech.LANG_AVAILABLE
        }
    }

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int {
        // Guarda o que foi pedido, para que onGetLanguage confirme o mesmo.
        idiomaAtual = arrayOf(lang ?: "por", country ?: "", variant ?: "")
        return onIsLanguageAvailable(lang, country, variant)
    }

    override fun onGetLanguage(): Array<String> = idiomaAtual

    // --------------------------------------------------------------------- vozes
    //
    // Sem os quatro metodos abaixo o Android usaria a implementacao padrao, que
    // so' sabe deduzir vozes a partir de onIsLanguageAvailable.

    /** Uma voz por idioma conhecido do aparelho, com o portugues do Brasil na frente. */
    override fun onGetVoices(): List<Voice> = Vozes.catalogo()

    /**
     * Voz padrao de um idioma. Nunca devolve nulo -- e e' disso que depende o
     * setLanguage, que desde a API 21 e' implementado chamando setVoice com o
     * nome que este metodo entrega. Nulo aqui significaria "idioma nao
     * suportado" la'.
     */
    override fun onGetDefaultVoiceNameFor(lang: String?, country: String?, variant: String?): String =
        Vozes.nome(lang, country)

    /** Qualquer etiqueta de idioma utilizavel e' um nome de voz valido. */
    override fun onIsValidVoiceName(voiceName: String?): Int =
        if (Vozes.valido(voiceName)) TextToSpeech.SUCCESS else TextToSpeech.ERROR

    /**
     * Carregar uma voz e' carregar o idioma correspondente: a fala e' a mesma,
     * sempre a da Liane. Guarda-se o idioma para que onGetLanguage confirme o
     * que foi pedido, como ja' se fazia com onLoadLanguage.
     */
    override fun onLoadVoice(voiceName: String?): Int {
        if (!Vozes.valido(voiceName)) return TextToSpeech.ERROR
        idiomaAtual = Vozes.triplo(voiceName)
        return TextToSpeech.SUCCESS
    }

    override fun onStop() { stopRequested = true }

    // ------------------------------------------------------------------- sintese

    override fun onSynthesizeText(request: SynthesisRequest, callback: SynthesisCallback) {
        stopRequested = false

        if (!MotorLiane.prepara(this)) { callback.error(); return }

        val text = request.charSequenceText?.toString() ?: ""

        // Caixa marcada: manda o ajuste da Liane. Desmarcada: manda o sistema.
        val pd = if (forcaVel) percDur else Prefs.percDurDoSistema(request.speechRate)
        val pp = if (forcaTom) percPitch else Prefs.percPitchDoSistema(request.pitch)
        val vol = volRatio

        if (callback.start(MotorLiane.freq, AudioFormat.ENCODING_PCM_16BIT, 1) != TextToSpeech.SUCCESS) {
            callback.error()
            return
        }
        val maxBuf = if (callback.maxBufferSize > 0) callback.maxBufferSize else 4096

        val abortar = { stopRequested }
        val consumidor = MotorLiane.Consumidor { dados, desloc, tam ->
            var off = desloc
            var resta = tam
            var ok = true
            while (resta > 0) {
                if (stopRequested) break
                val len = if (maxBuf < resta) maxBuf else resta
                if (callback.audioAvailable(dados, off, len) != TextToSpeech.SUCCESS) { ok = false; break }
                off += len
                resta -= len
            }
            ok
        }

        var i = 0
        val n = text.length
        while (i <= n) {
            if (stopRequested) break
            var fim = text.indexOf('\n', i)
            if (fim < 0) fim = n
            val linha = text.substring(i, fim)
            i = fim + 1
            if (!emiteLinha(linha, pd, pp, vol, abortar, consumidor)) break
        }
        callback.done()
    }

    /**
     * Processa uma linha e entrega o audio. Devolve falso se o consumidor recusou
     * mais dados, caso em que a sintese e' abandonada.
     */
    private fun emiteLinha(
        linha: String, pd: Double, pp: Double, vol: Float,
        abortar: () -> Boolean, consumidor: MotorLiane.Consumidor
    ): Boolean {
        if (linha.isEmpty()) return true

        // Camadas, nesta ordem: simbolos, silenciador, horario e normalizacao.
        // So' depois o texto entra no tradutor original.
        var cp = Horario.normaliza(Silenciador.aplica(EmojiCp1252.convert(linha)))
        cp = Normalizacao.aplica(cp)
        if (cp.isEmpty()) return true

        val marcado = Prosodia.preProsodia(Preproc.preProcessa(cp))
        // A curva de prosodia e' sempre calculada sobre a linha inteira: o corte em
        // trechos vem depois e nao interfere no contexto usado pelas regras.
        val curva = Prosodia.calculaCurvaProsodia(marcado, true)
        if (curva.isEmpty()) return true

        val cortes = calculaCortes(curva)
        var ini = 0
        for (c in cortes.indices) {
            if (abortar()) return true
            val fim = cortes[c]
            if (fim <= ini) continue
            val ultimo = (c == cortes.size - 1)
            val fonemas = Portug.compilaFonemas(curva.subList(ini, fim), ultimo)
            ini = fim
            val cmd = Prosodia.aplicaProsodia(fonemas, pd, pp)
            if (cmd.isEmpty()) continue
            if (!MotorLiane.fala(cmd, vol, abortar, consumidor)) return false
        }
        return true
    }

    /**
     * Pontos de corte da linha, sempre logo apos um marcador de pausa de fim de frase.
     * Linhas curtas nao sao cortadas: o unico corte e' o fim da propria linha.
     */
    private fun calculaCortes(curva: List<String>): IntArray {
        val total = curva.size
        if (total <= LIMIAR_CORTE) return intArrayOf(total)
        val lista = ArrayList<Int>(8)
        var desde = 0
        for (k in 0 until total) {
            if (Prosodia.ehPausa(curva[k]) && (k + 1 - desde) >= MINIMO_TRECHO) {
                lista.add(k + 1); desde = k + 1
            }
        }
        if (lista.isEmpty() || lista[lista.size - 1] != total) lista.add(total)
        val r = IntArray(lista.size)
        for (k in r.indices) r[k] = lista[k]
        return r
    }

    private companion object {
        /** Abaixo deste tamanho a linha e' sintetizada de uma vez so'. */
        const val LIMIAR_CORTE = 80
        /** Menor numero de elementos por trecho, para nao fatiar em excesso. */
        const val MINIMO_TRECHO = 40
    }
}
