# Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
# SPDX-License-Identifier: AGPL-3.0-or-later

# O motor nativo e' resolvido pelo nome do simbolo
# (Java_io_github_lucasantoniocwb_vozliane_MbrolaNative_...), de modo que a classe e
# os metodos nativos nao podem ser renomeados.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keep class io.github.lucasantoniocwb.vozliane.MbrolaNative { *; }

# As anotacoes de nulabilidade da JetBrains acompanham a biblioteca padrao do
# Kotlin e nao existem em tempo de execucao no Android.
-dontwarn org.jetbrains.annotations.**
