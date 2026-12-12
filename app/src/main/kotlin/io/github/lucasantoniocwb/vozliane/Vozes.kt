// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

import android.speech.tts.Voice
import java.util.Locale

/**
 * Catalogo de vozes anunciado ao Android.
 *
 * A Liane fala portugues do Brasil, e so' isso. Para o Android, porem, ela se
 * apresenta como uma voz de TODOS os idiomas, do mesmo modo que o eSpeak: e' o
 * que impede o sistema de troca-la por outro sintetizador quando algum aplicativo
 * pede um idioma qualquer, e e' o que faz o mecanismo aparecer nas listas de voz
 * de cada idioma, inclusive na lista de portugues dos aplicativos de leitura.
 *
 * POR QUE ISTO E' NECESSARIO
 *
 * A implementacao padrao dos quatro metodos baseados em VOZ (onGetVoices,
 * onGetDefaultVoiceNameFor, onIsValidVoiceName e onLoadVoice), na classe
 * TextToSpeechService, percorre os idiomas do aparelho e, para cada um, compara o
 * que onIsLanguageAvailable devolve com um valor ESPERADO: idioma sem pais espera
 * LANG_AVAILABLE; idioma com pais e sem variante espera LANG_COUNTRY_AVAILABLE;
 * so' quem tem variante espera LANG_COUNTRY_VAR_AVAILABLE. O que nao bate e'
 * descartado. Um mecanismo que responde "sim para tudo" perderia ai' quase todos
 * os idiomas, e com eles o setLanguage: desde a API 21 ele e' implementado
 * chamando setVoice com o nome que onGetDefaultVoiceNameFor devolve.
 *
 * Por isso os quatro metodos sao proprios, e a lista de vozes e' esta.
 *
 * O NOME DE CADA VOZ e' a etiqueta BCP-47 do idioma: "pt-BR", "en-US", "es-ES".
 * E' a mesma convencao da implementacao padrao do Android, de modo que qualquer
 * aplicativo que trate o nome como etiqueta de idioma continua funcionando.
 */
object Vozes {

    /** A voz da casa. Primeira da lista e resposta de ultimo recurso. */
    const val PADRAO = "pt-BR"

    /** Segunda etiqueta garantida: portugues europeu. */
    private const val PORTUGUES_PT = "pt-PT"

    private class Tabela(
        /** Vozes anunciadas, na ordem em que aparecem. */
        val vozes: List<Voice>,
        /** De "por|BRA" ou "pt|BR" para "pt-BR". */
        val porCodigo: Map<String, String>,
        /**
         * De "eng" ou "en" para "en": a voz do idioma quando nenhum pais foi
         * pedido. Este mapa e' separado do de cima de proposito: enche-lo junto
         * com o outro faria o primeiro pais enumerado tomar a chave do idioma, e
         * quem pedisse ingles sem pais receberia "en-NU", o ingles de Niue.
         */
        val porIdioma: Map<String, String>,
        /** Mesma lista no formato de tres letras usado pelo CHECK_TTS_DATA. */
        val iso3: List<String>
    )

    private val tabela: Tabela by lazy { monta() }

    // ------------------------------------------------------------------ consulta

    /**
     * Lista anunciada em onGetVoices. E' uma copia: o que recebe pode mexer a
     * vontade sem afetar o catalogo.
     */
    fun catalogo(): List<Voice> = ArrayList(tabela.vozes)

    /** Nomes no formato de tres letras ("por-BRA"), para a resposta do CHECK_TTS_DATA. */
    fun disponiveisIso3(): ArrayList<String> = ArrayList(tabela.iso3)

    /**
     * Nome da voz correspondente ao idioma pedido. NUNCA devolve vazio: idioma
     * desconhecido recebe a etiqueta montada com os proprios codigos e, se nem
     * isso for possivel, recebe a voz padrao. E' o que garante que setLanguage
     * jamais falhe, para idioma nenhum.
     */
    fun nome(lang: String?, country: String?): String {
        val l = (lang ?: "").trim()
        if (l.isEmpty()) return PADRAO
        val c = (country ?: "").trim()
        tabela.porCodigo[chave(l, c)]?.let { return it }
        tabela.porIdioma[l.lowercase(Locale.ROOT)]?.let { return it }
        val bruto = try {
            if (c.isEmpty()) Locale(l).toLanguageTag() else Locale(l, c).toLanguageTag()
        } catch (e: Throwable) { "" }
        return if (bruto.isEmpty() || bruto == "und") PADRAO else bruto
    }

    /**
     * Verdadeiro para qualquer nome que seja uma etiqueta de idioma utilizavel.
     * A checagem e' deliberadamente generosa: um nome fora do catalogo -- vindo,
     * por exemplo, de um idioma que este aparelho conhece e o catalogo nao
     * enumerou -- continua sendo aceito e carregado.
     */
    fun valido(nome: String?): Boolean {
        val n = (nome ?: "").trim()
        if (n.isEmpty()) return false
        return try { Locale.forLanguageTag(n).language.isNotEmpty() } catch (e: Throwable) { false }
    }

    /**
     * Converte o nome da voz na tripla (idioma, pais, variante) de tres letras
     * que onGetLanguage precisa devolver.
     */
    fun triplo(nome: String?): Array<String> {
        val loc = try { Locale.forLanguageTag((nome ?: "").trim()) } catch (e: Throwable) { null }
        if (loc == null || loc.language.isEmpty()) return arrayOf("por", "BRA", "")
        val i3 = try { loc.isO3Language ?: loc.language } catch (e: Throwable) { loc.language }
        val c3 = try { loc.isO3Country ?: "" } catch (e: Throwable) { "" }
        return arrayOf(i3, c3, loc.variant ?: "")
    }

    // ------------------------------------------------------------------ montagem

    private fun chave(lang: String, country: String): String =
        lang.lowercase(Locale.ROOT) + "|" + country.uppercase(Locale.ROOT)

    private fun monta(): Tabela {
        val etiquetas = LinkedHashSet<String>(1024)
        val mapa = HashMap<String, String>(4096)
        val porIdioma = HashMap<String, String>(1024)
        val iso3 = LinkedHashSet<String>(1024)

        // O portugues vai na frente, sempre, mesmo que a lista do aparelho nao o
        // traga: e' a voz que de fato existe.
        registra(Locale("pt", "BR"), etiquetas, mapa, porIdioma, iso3)
        registra(Locale("pt", "PT"), etiquetas, mapa, porIdioma, iso3)
        registra(Locale("pt"), etiquetas, mapa, porIdioma, iso3)

        // Portugues sem pais e' a Liane, e nao o portugues europeu nem a etiqueta
        // solta "pt": quem pede portugues quer esta voz.
        porIdioma["pt"] = PADRAO
        porIdioma["por"] = PADRAO

        val lista = try { Locale.getAvailableLocales() } catch (e: Throwable) { emptyArray<Locale>() }
        for (l in lista) {
            try {
                if (l.language.isEmpty()) continue
                // Variantes, escritas e extensoes nao viram voz propria: a voz do
                // idioma (com pais, quando houver) ja' atende, e o catalogo fica
                // do tamanho que o sistema consegue transportar com folga.
                if (l.variant.isNotEmpty()) continue
                if (l.extensionKeys.isNotEmpty()) continue
                val simples = if (l.country.isEmpty()) Locale(l.language)
                              else Locale(l.language, l.country)
                registra(simples, etiquetas, mapa, porIdioma, iso3)
            } catch (e: Throwable) {
                // um idioma problematico nao pode derrubar o catalogo inteiro
            }
        }

        val vozes = ArrayList<Voice>(etiquetas.size)
        for (t in etiquetas) {
            try {
                val loc = Locale.forLanguageTag(t)
                if (loc.language.isEmpty()) continue
                vozes.add(
                    Voice(
                        t, loc,
                        Voice.QUALITY_NORMAL,
                        // Sintese local, sem rede e sem espera: a latencia e' a
                        // menor da escala, e e' verdade.
                        Voice.LATENCY_VERY_LOW,
                        false,
                        HashSet<String>()
                    )
                )
            } catch (e: Throwable) {
            }
        }

        // Se por algum motivo nada tiver sido montado, ao menos a Liane existe.
        if (vozes.isEmpty()) {
            vozes.add(
                Voice(PADRAO, Locale("pt", "BR"), Voice.QUALITY_NORMAL,
                    Voice.LATENCY_VERY_LOW, false, HashSet<String>())
            )
            iso3.add("por-BRA")
        }

        return Tabela(vozes, mapa, porIdioma, ArrayList(iso3))
    }

    /**
     * Registra um idioma no catalogo: a etiqueta BCP-47, o nome de tres letras e
     * todas as combinacoes de codigo (duas e tres letras, com e sem pais) pelas
     * quais o Android pode pedi-lo depois.
     */
    private fun registra(
        loc: Locale,
        etiquetas: LinkedHashSet<String>,
        mapa: HashMap<String, String>,
        porIdioma: HashMap<String, String>,
        iso3: LinkedHashSet<String>
    ) {
        val etiqueta = loc.toLanguageTag()
        if (etiqueta.isEmpty() || etiqueta == "und") return
        etiquetas.add(etiqueta)

        val i2 = loc.language
        val c2 = loc.country
        val i3 = try { loc.isO3Language ?: "" } catch (e: Throwable) { "" }
        val c3 = try { loc.isO3Country ?: "" } catch (e: Throwable) { "" }

        if (i3.isNotEmpty()) iso3.add(if (c3.isEmpty()) i3 else "$i3-$c3")

        val idiomas = if (i3.isEmpty() || i3 == i2) listOf(i2) else listOf(i2, i3)
        val paises = LinkedHashSet<String>(2)
        if (c2.isNotEmpty()) paises.add(c2)
        if (c3.isNotEmpty()) paises.add(c3)

        for (a in idiomas) {
            if (a.isEmpty()) continue
            val chaveIdioma = a.lowercase(Locale.ROOT)
            // Idioma sem pais so' e' respondido por um idioma que TAMBEM veio sem
            // pais. Sem esta reserva, o primeiro pais enumerado tomava a chave: o
            // ingles sem pais virava o ingles de Niue.
            if (c2.isEmpty() && !porIdioma.containsKey(chaveIdioma))
                porIdioma[chaveIdioma] = etiqueta
            for (b in paises) {
                val k = chave(a, b)
                // O primeiro a registrar uma chave fica com ela: e' por isso que o
                // portugues do Brasil e' registrado antes de tudo.
                if (!mapa.containsKey(k)) mapa[k] = etiqueta
            }
        }
    }
}
