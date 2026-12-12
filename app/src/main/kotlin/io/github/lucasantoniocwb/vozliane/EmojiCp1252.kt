// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

/**
 * Pre-estagio: converte texto Unicode em texto CP1252 que o motor Liane entende.
 *
 * Regras fixas (identicas as descritas no cabecalho de emojis.dic):
 *   1. O seletor U+FE0F e' removido antes do casamento.
 *   2. Casamento sempre pelo MAIOR numero de codigos (sequencias antes de isolados).
 *   3. Tipo E (por extenso) e' falado com um espaco antes e um depois.
 *   4. NAO ha contagem de repeticoes: cada ocorrencia e' emitida como esta escrita.
 *   5. Tipo D transcreve direto para CP1252; caracteres ja' nativos sao mantidos;
 *      qualquer coisa fora do CP1252 e sem entrada no dicionario e' descartada.
 *      Tipo D com substituicao vazia emudece o caractere.
 *
 * Notas de implementacao (desempenho):
 *   - O espaco de separacao do tipo E e' embutido no valor durante a carga, de modo
 *     que a conversao nunca concatena em tempo de execucao.
 *   - Guarda-se, por ponto de codigo inicial, o maior comprimento de chave possivel.
 *     Assim uma posicao que nao pode iniciar chave alguma custa uma busca binaria,
 *     e nao uma varredura de todos os comprimentos.
 *   - Nenhuma chave do dicionario e' formada apenas por codigos ate 0xFF. Logo, uma
 *     linha inteiramente contida nesse intervalo jamais casa e dispensa o dicionario.
 *     Essa propriedade e' verificada na carga e so' entao o atalho e' habilitado.
 */
object EmojiCp1252 {

    /** chave (pontos de codigo sem FE0F) -> substituicao ja' pronta para emissao. */
    private var mapa: HashMap<String, String> = HashMap()

    /** pontos de codigo que podem iniciar uma chave, em ordem crescente. */
    private var iniciais = IntArray(0)

    /** maior comprimento de chave (em pontos de codigo) para cada inicial. */
    private var maiorPorInicial = IntArray(0)

    /** verdadeiro quando nenhuma chave cabe inteiramente em CP1252. */
    private var atalhoLatin1 = true

    @Volatile private var carregado = false

    fun isLoaded() = carregado

    fun load(text: String) {
        val m = HashMap<String, String>(8192)
        val compMax = HashMap<Int, Int>(4096)
        var soLatin1 = true

        for (raw in text.lineSequence()) {
            if (raw.isEmpty() || raw[0] == '#') continue
            val cols = raw.split('\t')
            if (cols.size < 3) continue
            val codes = cols[0].trim().split(' ')
            val sb = StringBuilder()
            var ok = true
            var n = 0
            var acimaDeFF = false
            for (h in codes) {
                if (h.isEmpty()) continue
                val cp = try { h.toInt(16) } catch (e: NumberFormatException) { ok = false; break }
                if (cp == 0xFE0F) continue
                if (cp > 0xFF) acimaDeFF = true
                sb.appendCodePoint(cp)
                n++
            }
            if (!ok || n == 0) continue
            val chave = sb.toString()
            val tipo = cols[1].trim().firstOrNull() ?: continue
            val sub = cols[2]
            // O espaco de isolamento do tipo E ja' entra no valor guardado.
            m[chave] = if (tipo == 'E') " $sub " else sub
            if (!acimaDeFF) soLatin1 = false

            val ini = chave.codePointAt(0)
            val ant = compMax[ini]
            if (ant == null || n > ant) compMax[ini] = n
        }

        val chaves = compMax.keys.toIntArray()
        chaves.sort()
        val comps = IntArray(chaves.size)
        for (i in chaves.indices) comps[i] = compMax[chaves[i]]!!

        mapa = m
        iniciais = chaves
        maiorPorInicial = comps
        atalhoLatin1 = soLatin1
        carregado = true
    }

    // ------------------------------------------------------- forma pre-compilada
    //
    // POR QUE ISTO EXISTE
    //
    // O emojis.dic tem 265 KB de texto e e' analisado a cada vez que o processo do
    // servico de voz nasce -- o que acontece muito, porque o Android mata e refaz
    // esses processos o tempo todo. Medido, custa de 43 a 250 ms: sozinho, mais que
    // todas as tabelas linguisticas somadas, e bem na frente da primeira fala.
    //
    // O custo nao esta' nos dados, esta' na analise: separar linha, separar coluna,
    // converter hexadecimal, montar cadeia caractere a caractere e, o pior, um
    // HashMap<Int,Int> que embrulha cada chave e cada valor num objeto.
    //
    // A forma pre-compilada guarda o RESULTADO dessa analise. E' gerada na montagem
    // pelo ferramentas/CompilaEmojis.kt, a partir do mesmo emojis.dic, que continua
    // sendo a fonte da verdade e continua na arvore de fontes. A montagem confere,
    // entrada por entrada, que carregar o compilado da' exatamente o mesmo que
    // analisar o texto -- se divergir em um byte, a montagem falha.
    //
    // Formato, tudo little-endian:
    //
    //   4 bytes   "VMB1"
    //   1 byte    atalhoLatin1
    //   int32     numero de entradas
    //   por entrada: int16 bytes da chave, a chave em UTF-8,
    //                int16 bytes do valor, o valor em UTF-8
    //   int32     numero de iniciais
    //   por inicial: int32 ponto de codigo, int16 maior comprimento

    private const val MAGICO = 0x31424D56   // "VMB1"

    /** Serializa o estado ja' carregado. Usado apenas pela ferramenta de montagem. */
    fun compila(): ByteArray {
        val fora = java.io.ByteArrayOutputStream(1 shl 18)
        fun i8(v: Int) = fora.write(v and 0xff)
        fun i16(v: Int) { i8(v); i8(v shr 8) }
        fun i32(v: Int) { i16(v); i16(v shr 16) }
        fun texto(s: String) { val b = s.toByteArray(Charsets.UTF_8); i16(b.size); fora.write(b) }

        i32(MAGICO)
        i8(if (atalhoLatin1) 1 else 0)
        i32(mapa.size)
        for ((k, v) in mapa) { texto(k); texto(v) }
        i32(iniciais.size)
        for (i in iniciais.indices) { i32(iniciais[i]); i16(maiorPorInicial[i]) }
        return fora.toByteArray()
    }

    /** Carrega a forma pre-compilada. Devolve falso se o formato nao for reconhecido. */
    fun carregaCompilado(b: ByteArray): Boolean {
        try {
            var p = 0
            fun i8(): Int = b[p++].toInt() and 0xff
            fun i16(): Int = i8() or (i8() shl 8)
            fun i32(): Int = i16() or (i16() shl 16)
            fun texto(): String { val n = i16(); val s = String(b, p, n, Charsets.UTF_8); p += n; return s }

            if (i32() != MAGICO) return false
            val soLatin1 = i8() != 0
            val n = i32()
            if (n <= 0 || n > 1 shl 20) return false
            val m = HashMap<String, String>(n * 2)
            for (i in 0 until n) { val k = texto(); m[k] = texto() }
            val ni = i32()
            if (ni <= 0 || ni > 1 shl 20) return false
            val ini = IntArray(ni)
            val comp = IntArray(ni)
            for (i in 0 until ni) { ini[i] = i32(); comp[i] = i16() }

            mapa = m
            iniciais = ini
            maiorPorInicial = comp
            atalhoLatin1 = soLatin1
            carregado = true
            return true
        } catch (e: Throwable) { return false }
    }

    /** Igualdade estrutural, usada pela conferencia da montagem. */
    fun mesmoConteudo(outro: HashMap<String, String>, ini: IntArray, comp: IntArray, atalho: Boolean): Boolean =
        mapa == outro && iniciais.contentEquals(ini) && maiorPorInicial.contentEquals(comp) && atalhoLatin1 == atalho

    /** Copia do estado interno, para conferencia. */
    fun estado(): Array<Any> = arrayOf(HashMap(mapa), iniciais.copyOf(), maiorPorInicial.copyOf(), atalhoLatin1)

    /**
     * Caracteres que o motor Liane fala nativamente (CP1252 imprimivel + controles uteis).
     *
     * O hifen opcional (U+00AD) fica de fora de proposito. Ele pertence ao CP1252 e
     * seria transcrito pelo motor como a palavra "hifen", mas nao produz glifo algum
     * na tela: serve so' para indicar onde uma palavra poderia ser quebrada, e aparece
     * em profusao em texto vindo de paginas da web e de documentos paginados. Como
     * ocorre no meio de uma palavra, e' descartado sem deixar espaco, para que
     * "exem<U+00AD>plo" continue sendo a palavra "exemplo".
     */
    private fun ehNativo(cp: Int): Boolean =
        (cp in 0x20..0x7E) || (cp in 0xA0..0xFF && cp != 0x00AD) || cp == 0x09 || cp == 0x0A || cp == 0x0D

    /** Indice da inicial em [iniciais], ou -1. Busca binaria, sem alocacao. */
    private fun posInicial(cp: Int): Int {
        var lo = 0
        var hi = iniciais.size - 1
        while (lo <= hi) {
            val meio = (lo + hi) ushr 1
            val v = iniciais[meio]
            if (v == cp) return meio
            if (v < cp) lo = meio + 1 else hi = meio - 1
        }
        return -1
    }

    fun convert(input: String): String {
        if (input.isEmpty()) return input
        if (!carregado) return somenteNativos(input)

        // Atalho: linha inteiramente dentro de 0..0xFF nunca casa com o dicionario.
        if (atalhoLatin1) {
            var todosBaixos = true
            for (c in input) if (c.code > 0xFF) { todosBaixos = false; break }
            if (todosBaixos) return somenteNativos(input)
        }

        // Pontos de codigo com o seletor de variacao removido.
        val cps = IntArray(input.length)
        var n = 0
        var i = 0
        while (i < input.length) {
            val cp = input.codePointAt(i)
            if (cp != 0xFE0F) cps[n++] = cp
            i += Character.charCount(cp)
        }

        val out = StringBuilder(input.length + 16)
        val cand = StringBuilder(16)
        var p = 0
        while (p < n) {
            val cp = cps[p]
            var casou = false
            val idx = posInicial(cp)
            if (idx >= 0) {
                var L = maiorPorInicial[idx]
                if (L > n - p) L = n - p
                while (L >= 1) {
                    cand.setLength(0)
                    for (k in 0 until L) cand.appendCodePoint(cps[p + k])
                    val sub = mapa[cand.toString()]
                    if (sub != null) { out.append(sub); p += L; casou = true; break }
                    L--
                }
            }
            if (!casou) {
                if (ehNativo(cp)) out.append(cp.toChar())
                p++            // fora do CP1252 e fora do dicionario: descartado
            }
        }
        return out.toString()
    }

    /** Mantem apenas o que o motor fala nativamente. */
    private fun somenteNativos(input: String): String {
        // Caminho rapido: nada a remover.
        var precisa = false
        var i = 0
        while (i < input.length) {
            val c = input[i].code
            if (!ehNativo(c)) { precisa = true; break }
            i++
        }
        if (!precisa) return input

        val out = StringBuilder(input.length)
        i = 0
        while (i < input.length) {
            val cp = input.codePointAt(i)
            if (ehNativo(cp)) out.append(cp.toChar())
            i += Character.charCount(cp)
        }
        return out.toString()
    }
}
