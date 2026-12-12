// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

import android.content.Context
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Motor de voz: tabelas linguisticas, base de difones e sintese.
 *
 * E' um objeto ESTATICO, e nao um campo do servico. O Android desliga e religa o
 * servico de voz dentro do mesmo processo; aqui a preparacao acontece no maximo
 * uma vez por processo, e o MBROLA nunca e' inicializado duas vezes sem fechar.
 *
 * ------------------------------------------------- A BASE E' LIDA DO PACOTE
 *
 * A base de difones br4 viaja SEM COMPRESSAO dentro do pacote e e' mapeada direto
 * de la'. O AssetManager entrega o descritor do proprio pacote com deslocamento e
 * tamanho, e o nativeInitFd sabe lidar com deslocamento que nao cai em multiplo de
 * pagina: ele mapeia a partir do multiplo anterior e soma a diferenca ao ponteiro.
 * Nao ha copia nem espera na primeira fala.
 *
 * Fica a extracao como reserva, para o caso de o ativo vir comprimido -- se isso
 * acontecer o openFd falha, e e' melhor uma voz lenta que voz nenhuma.
 *
 * ----------------------------------------------------------- BLOCOS CRESCENTES
 *
 * O audio e' puxado em blocos. O primeiro e' pequeno de proposito: nada sai do
 * motor antes de o bloco ficar pronto, entao um bloco grande no comeco atrasa o
 * primeiro som na mesma medida. Depois que a fala comecou, quem manda na latencia
 * e' o que ja' esta' tocando, e blocos grandes passam a valer mais -- cada bloco
 * custa uma travessia JNI, uma chamada de volta e uma escrita no AudioTrack, e numa
 * leitura de horas isso vira bateria.
 *
 * Por isso o tamanho comeca em 512 bytes, dobra a cada bloco ate' 8192, e REINICIA
 * a cada elocucao. As frases curtas de leitor de tela acabam antes de chegar ao
 * bloco grande; a leitura de um livro chega la' em cerca de um segundo e fica.
 */
object MotorLiane {

    /** Base de difones, nome do ativo. */
    private const val BASE = "br4"

    /** Tamanho exato da base, conferido ao abrir. */
    private const val TAMANHO_BASE = 5117251L

    /** Primeiro bloco: 256 amostras, cerca de 16 ms de audio. */
    private const val BLOCO_MIN = 512

    /** Teto do bloco: 4096 amostras, cerca de 256 ms. */
    private const val BLOCO_MAX = 8192

    private const val ARQUIVO_DIC_USUARIO = "emojis-usuario.dic"
    private const val PREFIXO_EMOJIS = "emojis-"
    private const val SUFIXO_EMOJIS = ".bin"

    @Volatile var pronto = false; private set
    @Volatile var freq = 16000; private set
    /** Verdadeiro quando nao ha' o que tentar de novo (biblioteca nativa ausente). */
    @Volatile var semSuporte = false; private set

    private val trava = Object()

    private val bloco = ByteArray(BLOCO_MAX)
    private var pho = ByteArray(4096)

    // ------------------------------------------------------------- preparacao

    /** Prepara o motor. Depois de pronto, a segunda chamada retorna de imediato. */
    fun prepara(ctx: Context): Boolean {
        if (pronto) return true
        if (semSuporte) return false
        synchronized(trava) {
            if (pronto) return true
            if (semSuporte) return false
            if (!MbrolaNative.disponivel) { semSuporte = true; return false }
            return try {
                val app = ctx.applicationContext
                carregaTabelas(app)
                if (!abre(app)) return false
                val f = MbrolaNative.nativeFreq()
                freq = if (f > 0) f else 16000
                pronto = true
                true
            } catch (e: Throwable) { false }
        }
    }

    /**
     * Tabelas do tradutor de portugues, das abreviaturas, da prosodia e dos simbolos.
     *
     * O dicionario de simbolos, em texto, custa de 43 a 250 ms para ser analisado:
     * sozinho, mais que todas as tabelas linguisticas somadas, e bem na frente da
     * primeira fala. Por isso, depois da primeira analise, o resultado e' guardado em
     * forma binaria no armazenamento protegido por dispositivo, e os proximos
     * nascimentos do processo o carregam pronto. O emojis.dic continua sendo a fonte
     * da verdade: o binario leva no nome a data de instalacao do pacote, e uma
     * atualizacao do aplicativo o faz ser refeito.
     */
    private fun carregaTabelas(ctx: Context) {
        val ativos = ctx.assets
        fun bytes(n: String): ByteArray = ativos.open(n).use { it.readBytes() }

        Portug.inicTradutor(linhasLatin1(bytes("portug.nrl")), linhasLatin1(bytes("portug.exc")))
        Preproc.inicAbrev(linhasLatin1(bytes("portug.abr")))
        Prosodia.inicProsodia(linhasLatin1(bytes("portug.pro")))
        Prosodia.inicListaDifones(linhasLatin1(bytes("portug.dfn")))

        val dir = Prefs.armazenamento(ctx).filesDir
        val extra = File(dir, ARQUIVO_DIC_USUARIO)
        if (extra.isFile) {
            // O dicionario do usuario, quando existe, e' acrescentado por cima.
            val base = String(bytes("emojis.dic"), Charsets.UTF_8)
            try {
                EmojiCp1252.load(base + "\n" + extra.readText(Charsets.UTF_8))
                return
            } catch (e: Throwable) {}
            EmojiCp1252.load(base)
            return
        }

        val guardado = File(dir, PREFIXO_EMOJIS + versaoDoPacote(ctx) + SUFIXO_EMOJIS)
        var ok = false
        if (guardado.isFile) {
            try { ok = EmojiCp1252.carregaCompilado(guardado.readBytes()) } catch (e: Throwable) {}
        }
        if (ok) return

        EmojiCp1252.load(String(bytes("emojis.dic"), Charsets.UTF_8))
        try {
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith(PREFIXO_EMOJIS) && f.name.endsWith(SUFIXO_EMOJIS)) f.delete()
            }
            val temp = File(dir, guardado.name + ".parcial")
            temp.writeBytes(EmojiCp1252.compila())
            if (!temp.renameTo(guardado)) temp.delete()
        } catch (e: Throwable) {}
    }

    /** Data de instalacao ou atualizacao do pacote, que muda a cada nova versao. */
    @Suppress("DEPRECATION")
    private fun versaoDoPacote(ctx: Context): Long =
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime } catch (e: Throwable) { 0L }

    /**
     * Mapeia a voz direto de dentro do pacote. Se o ativo estiver comprimido, o
     * openFd falha e caimos na extracao, que funciona sempre.
     */
    private fun abre(ctx: Context): Boolean {
        try {
            ctx.assets.openFd(BASE).use { afd ->
                if (afd.length == TAMANHO_BASE &&
                    MbrolaNative.nativeInitFd(afd.parcelFileDescriptor.fd, afd.startOffset, afd.length) >= 0
                ) return true
            }
        } catch (e: Throwable) {
            // ativo comprimido ou indisponivel: segue para a reserva
        }
        return abrePorCopia(ctx)
    }

    /** Reserva: extrai a voz para o armazenamento interno e mapeia de la'. */
    private fun abrePorCopia(ctx: Context): Boolean {
        val armazem = Prefs.armazenamento(ctx)
        val destino = File(armazem.filesDir, BASE)
        try {
            if (!destino.isFile || destino.length() != TAMANHO_BASE) {
                val temp = File(armazem.filesDir, "$BASE.parcial")
                ctx.assets.open(BASE).use { e -> temp.outputStream().use { s -> e.copyTo(s, 1 shl 16) } }
                if (temp.length() != TAMANHO_BASE) { temp.delete(); return false }
                if (destino.exists()) destino.delete()
                if (!temp.renameTo(destino)) { temp.delete(); return false }
            }
            ParcelFileDescriptor.open(destino, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                if (MbrolaNative.nativeInitFd(pfd.fd, 0L, destino.length()) >= 0) return true
            }
            return MbrolaNative.nativeInit(destino.path) >= 0
        } catch (e: Throwable) { return false }
    }

    // ---------------------------------------------------------------- sintese

    /** Recebe cada bloco de audio. Devolver falso interrompe a fala. */
    fun interface Consumidor { fun bloco(dados: ByteArray, deslocamento: Int, tamanho: Int): Boolean }

    /**
     * Sintetiza um bloco de comandos e entrega o audio em pedacos crescentes.
     *
     * Devolve falso quando o consumidor recusou mais dados. O acesso ao motor e'
     * serializado: o MBROLA e' de canal unico, e o contrato do servico de voz do
     * Android ja' garante uma fala por vez.
     */
    fun fala(
        cmd: List<String>, volume: Float,
        abortar: () -> Boolean, consumidor: Consumidor
    ): Boolean {
        if (!pronto || cmd.isEmpty()) return true

        synchronized(trava) {
            if (!pronto) return true

            val len = montaPho(cmd)
            MbrolaNative.nativeSetVolume(volume)
            if (MbrolaNative.nativeWrite(pho, len) < 0) { MbrolaNative.nativeReset(); return true }

            var ok = true
            var pedido = BLOCO_MIN
            while (true) {
                if (abortar()) break
                val n = MbrolaNative.nativeRead(bloco, pedido)
                if (n <= 0) break
                if (!consumidor.bloco(bloco, 0, n)) { ok = false; break }
                if (pedido < BLOCO_MAX) { pedido *= 2; if (pedido > BLOCO_MAX) pedido = BLOCO_MAX }
            }

            MbrolaNative.nativeReset()
            return ok
        }
    }

    /**
     * Monta o bloco .pho, uma linha por comando, ja' em bytes. Os bytes sao
     * ISO-8859-1, isto e', o proprio valor de cada caractere: e' a pagina de codigo
     * em que o front-end trabalha, entao nao ha conversao alguma.
     */
    private fun montaPho(cmd: List<String>): Int {
        var prec = 0
        for (s in cmd) prec += s.length + 1
        if (prec > pho.size) pho = ByteArray(prec + (prec shr 1))
        var p = 0
        val destino = pho
        for (s in cmd) {
            val n = s.length
            for (k in 0 until n) destino[p + k] = s[k].code.toByte()
            p += n
            destino[p++] = 10
        }
        return p
    }
}
