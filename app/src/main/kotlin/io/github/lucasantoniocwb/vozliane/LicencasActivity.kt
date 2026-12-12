// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.nio.charset.Charset

/**
 * Mostra, por inteiro, os textos de licenca que acompanham o aplicativo. Cada
 * texto tem um titulo marcado como cabecalho, para que o leitor de tela possa
 * saltar de um para o outro.
 */
class LicencasActivity : Activity() {

    override fun onCreate(estado: Bundle?) {
        super.onCreate(estado)
        setTitle(R.string.licencas)

        val d = resources.displayMetrics.density
        val margem = (16 * d).toInt()

        val coluna = LinearLayout(this)
        coluna.orientation = LinearLayout.VERTICAL
        coluna.setPadding(margem, margem, margem, margem)

        texto(coluna, R.string.licenca_app, "COPYING.txt", Charsets.UTF_8)
        texto(coluna, R.string.licenca_br4, "br4-license.txt", Charsets.ISO_8859_1)
        texto(coluna, R.string.licenca_terceiros, "LICENCAS-TERCEIROS.txt", Charsets.UTF_8)

        val rolagem = ScrollView(this)
        rolagem.addView(coluna)
        setContentView(rolagem)

        if (Build.VERSION.SDK_INT >= 30) {
            coluna.setOnApplyWindowInsetsListener { v, insets ->
                val m = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars() or
                        android.view.WindowInsets.Type.displayCutout()
                )
                v.setPadding(margem + m.left, margem + m.top, margem + m.right, margem + m.bottom)
                insets
            }
        }
    }

    private fun texto(coluna: LinearLayout, titulo: Int, ativo: String, cs: Charset) {
        val t = TextView(this)
        t.setText(titulo)
        t.textSize = 18f
        t.setPadding(0, (24 * resources.displayMetrics.density).toInt(), 0, 0)
        if (Build.VERSION.SDK_INT >= 28) t.isAccessibilityHeading = true
        coluna.addView(t)

        val corpo = TextView(this)
        corpo.text = try {
            assets.open(ativo).use { String(it.readBytes(), cs) }
        } catch (e: Throwable) { ativo }
        coluna.addView(corpo)
    }
}
