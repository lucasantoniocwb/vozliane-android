// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

import android.content.Context
import android.content.SharedPreferences

/**
 * Contrato de preferencias compartilhado entre a tela de configuracao e o motor.
 * Cada controle vai de -10 a +10 (como no DOSVOX original); 0 e' o som neutro da Liane.
 * Os numeros nao sao exibidos: a escala e' interna.
 *
 * As faixas exploram a amplitude maxima util do MBROLA para esta voz:
 *  - Velocidade: de ~4x mais lenta a ~4x mais rapida.
 *  - Tom: de bem grave a bem agudo (mais de duas oitavas de variacao total).
 *  - Volume: de bem baixo (audivel) a bem alto; nunca chega a zero.
 *
 * As preferencias moram no armazenamento PROTEGIDO POR DISPOSITIVO, e nao no
 * protegido por credencial. E' o que permite ao motor ler os ajustes -- e falar --
 * antes do desbloqueio da tela, depois de reiniciar o aparelho.
 */
object Prefs {
    const val NAME = "liane_prefs"
    const val KEY_SPEED = "speed"
    const val KEY_PITCH = "pitch"
    const val KEY_VOLUME = "volume"
    const val KEY_FORCA_VEL = "forca_velocidade"
    const val KEY_FORCA_TOM = "forca_tom"

    const val MIN = -10
    const val MAX = 10

    /**
     * Ganho no ajuste zero. A gravacao da Liane tem nivel medio de 4868 e pico de
     * 24698 (medidos sobre 172 segundos de fala); com este ganho ela sai alguns
     * decibeis abaixo do fundo de escala.
     */
    private const val VOL_NEUTRO = 0.46f

    /**
     * Maior ganho que a gravacao aguenta sem estourar, mantendo o pico abaixo de
     * 26000, cerca de 2 dB abaixo do fundo de escala. Essa folga impede que o
     * caminho de audio do telefone -- volume do sistema, realce, codec de
     * Bluetooth -- estoure em cima do que ja' sai no limite. Passado o teto, o
     * ganho do MBROLA, embutido na janela de Hanning, so' acrescentaria distorcao.
     */
    private const val VOL_TETO = 0.93f

    /** Contexto do armazenamento protegido por dispositivo. */
    fun armazenamento(ctx: Context): Context =
        try { ctx.createDeviceProtectedStorageContext() } catch (e: Throwable) { ctx }

    fun get(ctx: Context): SharedPreferences =
        armazenamento(ctx).getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun speed(p: SharedPreferences) = clamp(p.getInt(KEY_SPEED, 0))
    fun pitch(p: SharedPreferences) = clamp(p.getInt(KEY_PITCH, 0))
    fun volume(p: SharedPreferences) = clamp(p.getInt(KEY_VOLUME, 0))

    /** Marcada: usa a velocidade da propria Liane. Desmarcada: obedece ao sistema. */
    fun forcaVelocidade(p: SharedPreferences) = p.getBoolean(KEY_FORCA_VEL, true)

    /** Marcada: usa o tom da propria Liane. Desmarcada: obedece ao sistema. */
    fun forcaTom(p: SharedPreferences) = p.getBoolean(KEY_FORCA_TOM, true)

    private fun clamp(v: Int) = if (v < MIN) MIN else if (v > MAX) MAX else v

    // ---- mapeamento dos controles (-10..10) para os parametros do motor ----

    /**
     * Duracao relativa. 0 -> 0,64 (padrao Liane).
     * +10 -> 0,16 (cerca de 4x mais rapido); -10 -> 2,56 (cerca de 4x mais lento).
     */
    fun percDur(speed: Int): Double = 0.64 * Math.pow(4.0, -speed / 10.0)

    /**
     * Tom. 0 -> 1,0. +10 -> ~2,3 (bem agudo); -10 -> ~0,43 (bem grave).
     */
    fun percPitch(pitch: Int): Double = Math.pow(2.3, pitch / 10.0)

    /**
     * Ganho de volume para um ajuste de -10 a +10.
     *
     * Em zero, o neutro. Descendo, vai ate' um quarto do neutro -- baixo, mas nunca
     * mudo. Subindo, vai ate' o teto da gravacao. A interpolacao e' geometrica dos
     * dois lados, para que cada passo do ajuste valha a mesma proporcao.
     */
    fun ganho(ajuste: Int): Float {
        val v = clamp(ajuste)
        if (v == 0) return VOL_NEUTRO
        if (v < 0) return (VOL_NEUTRO * Math.pow(0.25, -v / 10.0)).toFloat()
        val alcance = (VOL_TETO / VOL_NEUTRO).toDouble()
        return (VOL_NEUTRO * Math.pow(alcance, v / 10.0)).toFloat()
    }

    fun ganho(p: SharedPreferences): Float = ganho(volume(p))

    // ---- mapeamento dos ajustes do SISTEMA, quando as caixas estao desmarcadas ----

    /**
     * O Android informa a velocidade em porcentagem, com 100 no neutro. Duracao e
     * velocidade sao inversas: o dobro da velocidade e' metade da duracao. O valor
     * e' limitado para nao produzir fala impossivel de acompanhar nem divisao por
     * zero quando algum aplicativo manda um numero absurdo.
     */
    fun percDurDoSistema(taxa: Int): Double {
        val t = if (taxa < 10) 10 else if (taxa > 1000) 1000 else taxa
        return 0.64 * (100.0 / t)
    }

    /** O Android informa o tom em porcentagem, com 100 no neutro. */
    fun percPitchDoSistema(tom: Int): Double {
        val t = if (tom < 10) 10 else if (tom > 400) 400 else tom
        return t / 100.0
    }
}
