// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

/**
 * Ponte para o motor MBROLA nativo (libliane.so).
 *
 * A biblioteca acompanha o pacote para arm64-v8a, armeabi-v7a, x86_64 e x86, de
 * modo que o aplicativo instala e funciona tambem em aparelhos de 32 bits. Se
 * ainda assim a carga falhar, [disponivel] fica falso e o motor recusa a fala de
 * forma limpa, em vez de derrubar a classe inteira na primeira referencia.
 */
object MbrolaNative {

    /** Falso quando a biblioteca nativa nao pode ser carregada neste aparelho. */
    @JvmField val disponivel: Boolean = try {
        System.loadLibrary("liane"); true
    } catch (e: Throwable) { false }

    /** Carrega a base de difones a partir de um arquivo. Retorna >=0 em caso de sucesso. */
    external fun nativeInit(dbPath: String): Int

    /**
     * Carrega a base de difones mapeando em memoria uma regiao de um descritor ja' aberto.
     * Retorna >=0 em caso de sucesso.
     */
    external fun nativeInitFd(fd: Int, offset: Long, length: Long): Int

    /** Frequencia de amostragem da base (16000 Hz para br4). */
    external fun nativeFreq(): Int

    /** Descarta comandos residuais do buffer. */
    external fun nativeReset()

    /** Fecha o motor, o mapeamento e os buffers. Pode ser chamado a qualquer momento. */
    external fun nativeClose()

    /** Define o ganho de volume (1.0 = original). */
    external fun nativeSetVolume(ratio: Float)

    /** Entrega o bloco de comandos, em bytes crus. Retorna <0 em erro. */
    external fun nativeWrite(pho: ByteArray, len: Int): Int

    /**
     * Puxa o proximo bloco de audio para [destino]. Devolve o numero de bytes
     * depositados, zero no fim da fala, negativo em erro. E' esta chamada que faz
     * o motor calcular, e por isso o primeiro bloco sai sem esperar o resto.
     */
    external fun nativeRead(destino: ByteArray, maxBytes: Int): Int
}
