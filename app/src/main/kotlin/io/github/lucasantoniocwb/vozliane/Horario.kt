// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

/**
 * Normalizacao de horarios.
 *
 * Aplicativos de mensagens costumam colar o horario no fim do texto sem separacao
 * nenhuma, produzindo coisas como "Ok.12:32". O motor Liane, diante de um ponto
 * seguido de algo que nao e' espaco, deixa de trata-lo como pontuacao e passa a
 * soletra-lo: a voz diz "ponto". E os dois pontos do horario viram "dois pontos".
 *
 * Aqui, todo horario de 00:00 a 23:59 e' reescrito como " HH e MM ", com espaco
 * antes e depois. O espaco da frente devolve ao ponto anterior a condicao de
 * pontuacao, de modo que ele volta a ser uma pausa em vez de uma palavra, e a
 * conjuncao no lugar dos dois pontos produz a leitura corrente em portugues:
 * "Ok. doze e trinta e dois".
 *
 * O reconhecimento e' deliberadamente estreito, para nao capturar numeros que
 * apenas se parecem com horario:
 *   - exatamente dois digitos, dois pontos, dois digitos;
 *   - hora de 00 a 23 e minuto de 00 a 59;
 *   - nada de digito nem de dois pontos imediatamente antes ou depois, o que
 *     descarta "112:32", "12:325" e os carimbos com segundos como "12:32:45".
 *
 * Os zeros a esquerda sao preservados: quem le' os numeros e' o motor, e "09"
 * resulta em "zero nove", como se diz.
 */
object Horario {

    private fun digito(c: Char) = c in '0'..'9'

    fun normaliza(s: String): String {
        val n = s.length
        if (n < 5) return s

        // Varredura barata: sem dois pontos nao ha' o que fazer.
        var temDoisPontos = false
        for (c in s) if (c == ':') { temDoisPontos = true; break }
        if (!temDoisPontos) return s

        var out: StringBuilder? = null
        var i = 0
        var copiado = 0
        while (i + 4 < n) {
            if (s[i + 2] == ':' &&
                digito(s[i]) && digito(s[i + 1]) && digito(s[i + 3]) && digito(s[i + 4])
            ) {
                val hora = (s[i] - '0') * 10 + (s[i + 1] - '0')
                val minuto = (s[i + 3] - '0') * 10 + (s[i + 4] - '0')
                val antesLivre = (i == 0) || (!digito(s[i - 1]) && s[i - 1] != ':')
                val depoisLivre = (i + 5 == n) || (!digito(s[i + 5]) && s[i + 5] != ':')

                if (hora <= 23 && minuto <= 59 && antesLivre && depoisLivre) {
                    val b = out ?: StringBuilder(n + 16).also { out = it }
                    b.append(s, copiado, i)
                    b.append(' ').append(s[i]).append(s[i + 1])
                        .append(" e ")
                        .append(s[i + 3]).append(s[i + 4]).append(' ')
                    i += 5
                    copiado = i
                    continue
                }
            }
            i++
        }
        val b = out ?: return s
        b.append(s, copiado, n)
        return b.toString()
    }
}
