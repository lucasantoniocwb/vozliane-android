// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

/**
 * Camada de normalizacao de texto.
 *
 * Entra DEPOIS do dicionario de simbolos, do silenciador e do horario, e ANTES
 * do pre-processador original. Ela nao mexe nas tres camadas anteriores nem no
 * tradutor fonetico: apenas reescreve o texto em palavras que o tradutor ja' sabe
 * ler.
 *
 * O motivo de existir e' simples: o pre-processador original e' de 2007 e nao
 * conhece data, dinheiro, porcentagem, CEP, CPF, CNPJ, telefone nem endereco de
 * internet. Ele le' esses casos digito a digito ou com pontuacao no meio.
 *
 * Regra de ouro: na duvida, nao mexer. Toda transformacao exige que o padrao
 * inteiro case; um casamento parcial deixa o texto como estava.
 *
 * Trabalha em CP1252, como todo o front-end.
 */
object Normalizacao {

    private val MESES = arrayOf(
        "janeiro", "fevereiro", "mar\u00e7o", "abril", "maio", "junho",
        "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"
    )

    private val UNIDADES = listOf(
        "km/h" to "quil\u00f4metros por hora",
        "m/s" to "metros por segundo",
        "kwh" to "quilowatt hora",
        "km\u00b2" to "quil\u00f4metros quadrados",
        "m\u00b2" to "metros quadrados",
        "cm\u00b2" to "cent\u00edmetros quadrados",
        "m\u00b3" to "metros c\u00fabicos",
        "km" to "quil\u00f4metros",
        "kg" to "quilos",
        "mg" to "miligramas",
        "ml" to "mililitros",
        "cm" to "cent\u00edmetros",
        "mm" to "mil\u00edmetros",
        "gb" to "gigabytes",
        "mb" to "megabytes",
        "kb" to "quilobytes",
        "tb" to "terabytes",
        "hz" to "hertz",
        "\u00bac" to "graus"
    )

    /** Data: 05/09/2026, 5/9/26, 05-09-2026. */
    private val DATA = Regex("""\b(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})\b""")

    /** Dinheiro: R$ 1.499,90 / R$1499 / R$ 12,5 */
    private val DINHEIRO = Regex("""R\$\s?(\d{1,3}(?:\.\d{3})*|\d+)(?:,(\d{1,2}))?""")

    /** Porcentagem: 45%, 3,75% */
    private val PORCENTO = Regex("""(\d+(?:[.,]\d+)?)\s?%""")

    /** CEP: 80000-000 */
    private val CEP = Regex("""\b(\d{5})-(\d{3})\b""")

    /** CPF: 123.456.789-00 */
    private val CPF = Regex("""\b(\d{3})\.(\d{3})\.(\d{3})-(\d{2})\b""")

    /** CNPJ: 12.345.678/0001-99 */
    private val CNPJ = Regex("""\b(\d{2})\.(\d{3})\.(\d{3})/(\d{4})-(\d{2})\b""")

    /** Telefone: (41) 99999-1234 ou 99999-1234 */
    private val TELEFONE = Regex("""(?:\((\d{2})\)\s?)?(\d{4,5})-(\d{4})\b""")

    /** Endereco de internet e correio eletronico. */
    private val ENDERECO = Regex(
        """\b(?:https?://|www\.)[^\s]+|\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"""
    )

    /** Unidade colada ou separada de um numero. */
    private val COM_UNIDADE = Regex("""(\d)\s?([A-Za-z\u00b2\u00b3\u00ba/]{1,4})\b""")

    /** Pontuacao repetida: "!!!" e "???" nao precisam de tres pausas. */
    private val REPETIDA = Regex("""([!?.,;:])\1{1,}""")

    fun aplica(texto: String): String {
        if (texto.isEmpty()) return texto

        var s = texto

        // A ordem importa: os padroes mais especificos primeiro, para que um
        // pedaco de CPF nao seja confundido com um CEP, por exemplo.
        s = CNPJ.replace(s) { m ->
            " c\u00ed\u00ea ene p\u00ea jota " + digitos(m.groupValues[1] + m.groupValues[2] +
                m.groupValues[3] + m.groupValues[4] + m.groupValues[5]) + " "
        }
        s = CPF.replace(s) { m ->
            " c\u00ea p\u00ea \u00e9fe " + digitos(m.groupValues[1] + m.groupValues[2] +
                m.groupValues[3] + m.groupValues[4]) + " "
        }
        s = CEP.replace(s) { m -> " " + digitos(m.groupValues[1] + m.groupValues[2]) + " " }
        s = ENDERECO.replace(s) { m -> " " + soletraEndereco(m.value) + " " }
        s = DINHEIRO.replace(s) { m -> dinheiro(m.groupValues[1], m.groupValues[2]) }
        s = DATA.replace(s) { m -> data(m.groupValues[1], m.groupValues[2], m.groupValues[3]) ?: m.value }
        s = TELEFONE.replace(s) { m -> telefone(m.groupValues[1], m.groupValues[2], m.groupValues[3]) }
        s = PORCENTO.replace(s) { m -> " " + m.groupValues[1] + " por cento " }
        s = COM_UNIDADE.replace(s) { m -> unidade(m.groupValues[1], m.groupValues[2]) ?: m.value }
        s = REPETIDA.replace(s) { m -> m.groupValues[1] }

        return s
    }

    // ------------------------------------------------------------------ auxiliares

    private fun digitos(d: String): String {
        val sb = StringBuilder(d.length * 2)
        for (c in d) { sb.append(c); sb.append(' ') }
        return sb.toString().trim()
    }

    private fun data(dia: String, mes: String, ano: String): String? {
        val d = dia.toIntOrNull() ?: return null
        val m = mes.toIntOrNull() ?: return null
        if (d < 1 || d > 31 || m < 1 || m > 12) return null
        val a = ano.toIntOrNull() ?: return null
        val anoCheio = if (ano.length <= 2) (if (a < 50) 2000 + a else 1900 + a) else a
        val diaTexto = if (d == 1) "primeiro" else d.toString()
        return " dia $diaTexto de ${MESES[m - 1]} de $anoCheio "
    }

    private fun dinheiro(inteiro: String, centavos: String): String {
        val i = inteiro.replace(".", "")
        val sb = StringBuilder(" ")
        sb.append(i)
        sb.append(if (i == "1") " real" else " reais")
        if (centavos.isNotEmpty()) {
            val c = if (centavos.length == 1) centavos + "0" else centavos
            val n = c.toIntOrNull() ?: 0
            if (n > 0) { sb.append(" e "); sb.append(n); sb.append(if (n == 1) " centavo" else " centavos") }
        }
        sb.append(' ')
        return sb.toString()
    }

    private fun telefone(ddd: String, a: String, b: String): String {
        val sb = StringBuilder(" ")
        if (ddd.isNotEmpty()) { sb.append(digitos(ddd)); sb.append(", ") }
        sb.append(digitos(a)); sb.append(", "); sb.append(digitos(b)); sb.append(' ')
        return sb.toString()
    }

    private fun unidade(digito: String, sufixo: String): String? {
        val chave = sufixo.lowercase()
        for ((u, nome) in UNIDADES) if (chave == u) return "$digito $nome "
        return null
    }

    /**
     * Endereco de internet: cada ponto vira "ponto", a barra vira "barra" e o
     * arroba vira "arroba". As letras soltas ficam para o soletrador original.
     */
    private fun soletraEndereco(e: String): String {
        val sb = StringBuilder(e.length * 2)
        for (c in e) {
            when (c) {
                '.' -> sb.append(" ponto ")
                '/' -> sb.append(" barra ")
                '@' -> sb.append(" arroba ")
                ':' -> sb.append(" ")
                '-' -> sb.append(" tra\u00e7o ")
                '_' -> sb.append(" sublinhado ")
                '?' -> sb.append(" interroga\u00e7\u00e3o ")
                '=' -> sb.append(" igual ")
                '&' -> sb.append(" e comercial ")
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }
}
