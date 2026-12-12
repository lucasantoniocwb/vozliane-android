// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

/**
 * Emudecimento de trechos que nunca devem ser falados.
 *
 * Atua sobre o texto ja' convertido para CP1252, imediatamente antes do
 * pre-processamento linguistico. A posicao e' deliberada: o dicionario de
 * emojis converte o til de largura completa (U+FF5E) no til comum, de modo
 * que filtrar antes da conversao deixaria essa variante escapar.
 *
 * O que e' emudecido:
 *   - o sinal ~ (til, 0x7E), em qualquer contexto;
 *   - a palavra "maybe", inteira e sem distincao de maiusculas.
 *
 * Cada trecho e' trocado por um unico espaco, e nao removido sem deixar nada.
 * O espaco e' rigorosamente mudo no motor, mas impede que a remocao cole duas
 * palavras vizinhas e altere a pronuncia do que restou: "a~b" continua sendo
 * duas unidades, e nao a palavra inexistente "ab".
 */
object Silenciador {

    private const val PALAVRA = "maybe"
    private const val TIL = '~'

    /** Fronteira de palavra em CP1252: letra ou digito interrompe o casamento. */
    private fun ehLetraOuDigito(c: Char): Boolean =
        (c in '0'..'9') || (c in 'A'..'Z') || (c in 'a'..'z') ||
        (c.code in 0xC0..0xFF && c.code != 0xD7 && c.code != 0xF7)

    fun aplica(s: String): String {
        if (s.isEmpty()) return s

        // Varredura barata: se nao ha til nem inicio possivel de "maybe", nada a fazer.
        var precisa = false
        for (c in s) {
            if (c == TIL || c == 'm' || c == 'M') { precisa = true; break }
        }
        if (!precisa) return s

        val n = s.length
        val out = StringBuilder(n)
        var i = 0
        while (i < n) {
            val c = s[i]
            if (c == TIL) {
                out.append(' ')
                i++
                continue
            }
            if ((c == 'm' || c == 'M') && i + PALAVRA.length <= n &&
                s.regionMatches(i, PALAVRA, 0, PALAVRA.length, ignoreCase = true) &&
                (i == 0 || !ehLetraOuDigito(s[i - 1])) &&
                (i + PALAVRA.length == n || !ehLetraOuDigito(s[i + PALAVRA.length]))
            ) {
                out.append(' ')
                i += PALAVRA.length
                continue
            }
            out.append(c)
            i++
        }
        return out.toString()
    }
}
